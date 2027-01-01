import {lentBy,researchArgs} from './research.ts'
import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process'
import { LiveTests } from './live-tests.ts'
import { randomUUID, createHash } from 'node:crypto'
import { existsSync, readFileSync } from 'node:fs'
import { open, rm } from 'node:fs/promises'
import { join, resolve } from 'node:path'
import * as pty from 'node-pty'
import { WebSocket } from 'ws'
import { z } from 'zod'
import type { Config } from './config.ts'
import { AttentionTracker, type FinishedKind } from './attention.ts'
import type { IdeaMetricsTracker } from './idea-metrics.ts'
import { attachmentsRoot } from './attachments.ts'
import { ASSISTANT, readAssistant } from './assistant.ts'
import { CREW } from './crew-roster.ts'
import { registry } from './handoff.ts'
import { piInstall } from './pi-install.ts'

/** The Scratch workspace (the former Chat). Its id stays `knowledge`, so older clients and session files keep working. */
export const SCRATCH='knowledge'
const ideaExtension=resolve(import.meta.dirname,'idea-extension.mjs')

/**
 * A session folder of its own, or undefined for Pi's standard storage: one folder per project under
 * `<agentDir>/sessions`, Scratch included (openspec standard-session-storage D1, D3).
 */
export function sessionDirFor(config:Config, cwd:string) {
  return config.sessionRoot?resolve(config.sessionRoot,createHash('sha256').update(cwd).digest('hex')):undefined
}

/** The root of Pi's standard storage. Older project chats may still lie directly in it. */
export const defaultSessionDir=(agentDir:string)=>resolve(agentDir,'sessions')
/** Where Scratch chats were kept before standard storage. */
export const legacyScratchDir=(agentDir:string)=>resolve(agentDir,'knowledge-sessions')

/** Other session folders on this Mac that `session.list` (scope: all) and rename/delete should also see. */
export function extraSessionDirsFor(config:Config):string[] {
  return config.sessionRoot?[]:[legacyScratchDir(config.agentDir)]
}

/**
 * Rewrites a client frame for a Scratch host. Scratch is an ordinary session; the only changes are that its
 * folder is trusted, so the folder's own `.pi/settings.json` (the Scratch persona) applies with no prompt, and
 * that an open naming no conversation continues the latest one, as Chat always did.
 */
export function scratchFrame(payload:string) {
  const frame=JSON.parse(payload)
  if(frame.cmd!=='session.open')return payload
  const args=frame.args&&typeof frame.args==='object'&&!Array.isArray(frame.args)?frame.args:{}
  return JSON.stringify({...frame,args:{session:{continue:true},...args,trust:true}})
}

export const clientFrame = z.discriminatedUnion('kind', [
  z.object({kind:z.literal('pi_frame'), payload:z.string().regex(/^[^\r\n]+$/)}),
  z.object({kind:z.literal('ping')}),
  ...(['pty_open','pty_close'] as const).map(kind => z.object({kind:z.literal(kind), tab:z.uuid()})),
  z.object({kind:z.literal('pty_input'), tab:z.uuid(), payload:z.string().max(65536)}),
  z.object({kind:z.literal('pty_resize'), tab:z.uuid(), cols:z.int().min(1).max(512), rows:z.int().min(1).max(512)})
])
export class Replay {
  head = 0
  bytes = 0
  limit: number
  maxBytes: number
  entries: {seq:number, line:string, size:number}[] = []
  constructor(limit = 2000, maxBytes = 10*1024*1024) {
    this.limit = limit
    this.maxBytes = maxBytes
  }
  push(fields:object) {
    const seq = ++this.head
    const line = JSON.stringify({...fields, seq, ts:Date.now()})
    const size = Buffer.byteLength(line)
    this.entries.push({seq,line,size})
    this.bytes += size
    while (this.entries.length > this.limit || this.bytes > this.maxBytes)
      this.bytes -= this.entries.shift()!.size
    return line
  }
  after(cursor:number) {
    if (cursor > this.head || cursor < this.head - this.entries.length) return null
    return this.entries.slice(cursor - this.head + this.entries.length).map(e=>e.line)
  }
}

/**
 * The environment for anything a session starts: the SDK host and terminals. The LaunchAgent runs
 * the daemon with NODE_ENV=production, which nothing in the daemon or Pi relies on. In a session it
 * makes npm omit and remove devDependencies and switches build tools to production mode, so it stays
 * with the daemon.
 */
export function sessionEnv(env:NodeJS.ProcessEnv=process.env):NodeJS.ProcessEnv {
  const copy={...env}
  delete copy.NODE_ENV
  return copy
}

/** The file with the rules of a session that the assistant opened, or nothing. It belongs to the worktree, so it holds each time. */
function codingRules(config:Config,workspace:string){
  const file=workspace.startsWith('worktree:')?registry(config,workspace):''
  if(!file||!existsSync(file))return ''
  try { return JSON.parse(readFileSync(file,'utf8')).coding?file:'' } catch { return file }
}

export class Session {
  id = 'sess_' + randomUUID()
  /** This process. A moved session keeps its ID but counts its frames from 1 again. */
  readonly host = randomUUID()
  replay: Replay
  workspace: string
  cwd: string
  child: ChildProcessWithoutNullStreams
  terminals = new Map<string,pty.IPty>()
  socket?: WebSocket
  pending = new Map<string,{resolve:(value:object)=>void, reject:(err:Error)=>void}>()
  closed = false
  ready?: string
  sessionDir?: string
  readonly agentDir: string
  /** The conversation file the host has open, from its `session.bound` events. */
  sessionFile?: string
  /** When a host was last told to open some conversation and has not yet said which: no chat file may move then. */
  opening=0
  /** True from `agent_start` until `agent_end` / `agent_settled`. The daemon spawned the host, so it saw every turn. */
  running=false
  /** The side chat is answering (openspec btw-side-chat D13). It is not a turn, but ending the host would end it. */
  side=false
  /** Last frame in either direction, for the idle check before a handover. */
  lastActivity=Date.now()
  /** While a handover is in progress, client frames wait here instead of reaching the host. */
  frozen?: string[]
  ideaOn: boolean
  /** Test events of the Gradle runs this session starts. */
  readonly tests: LiveTests
  private readonly metrics?: IdeaMetricsTracker
  /** The chat's name, when it has one. */
  sessionName: string|null=null
  /** Questions waiting in this process, and how its turns end. */
  readonly attention: AttentionTracker
  /** Told about this chat's attention. Set by the server. */
  /** The assistant's chat is watched by its keeper: every frame, and what the phone may do (assistant.ts). */
  keeper: {client(frame:any):object|null,hostFrame(frame:any):void}|undefined
  /** Answers what the daemon's own extension asks of the daemon (studio-call.ts). Null: it is not for this session. */
  onStudio: ((name:string,args:unknown,signal:AbortSignal)=>Promise<object>)|undefined
  private readonly studio=new Map<string,AbortController>()
  /** A conversation is open in the host. Set by the server. */
  onBound: ((file:string)=>void)|undefined
  /** The owner has written in this chat himself. */
  onOwner: ((message?:unknown)=>void)|undefined
  onAttention: {changed():void,started():void,finished(kind:FinishedKind,text:string):void,held():void}|undefined
  constructor(config:Config&{/** The owner's own folder, where the assistant and his crew have one of their own. */ownersDir?:string}, workspace:string, cwd:string, onEnd:()=>void, metrics?:IdeaMetricsTracker,
    /** Other folders whose chats the phone's list shows. */ listed=extraSessionDirsFor(config), env:Record<string,string>={}) {
    this.ideaOn = workspace === SCRATCH
    this.metrics = metrics
    this.tests = new LiveTests(config.agentDir)
    this.attention = new AttentionTracker({changed:()=>this.onAttention?.changed(),started:()=>this.onAttention?.started(),
      finished:(kind,text)=>this.onAttention?.finished(kind,text),held:()=>this.onAttention?.held()},config.attentionSettleMs,workspace===ASSISTANT)
    this.replay = new Replay(config.ringBufferSize)
    this.cwd = cwd
    this.agentDir = config.agentDir
    this.workspace = workspace
    const bundle = resolve(import.meta.dirname,'../../app/src/main/assets/guest/sdk-host/host.bundle.mjs')
    const extra:string[]=['--extension',ideaExtension]
    const sessionDir=this.sessionDir=sessionDirFor(config,cwd)
    if(sessionDir)extra.push('--session-dir',sessionDir)
    let own=null
    if(workspace===SCRATCH&&config.agentFiles)try { own=readAssistant(config.agentFiles) } catch {}
    const lent=lentBy(own?.agentDir??null)
    const crew=workspace.startsWith(CREW), assistant=workspace===ASSISTANT||crew
    for(const dir of listed)extra.push('--extra-session-dir',dir)
    if(workspace===SCRATCH){ this.id='sess_knowledge_'+randomUUID(); extra.push(...researchArgs(),...lent.args) }
    const piDir=piInstall(config).dir
    const child = this.child = spawn(process.execPath,[bundle,...extra,'--studio-workspace','--cwd',cwd,'--pi-dir',piDir,
      '--agent-dir',config.agentDir],{cwd,env:{...sessionEnv(),PI_CODING_AGENT_DIR:config.agentDir,PI_GRAPHICS_LIBRARY:join(config.ownersDir??config.agentDir,'research-library'),PI_PACKAGE_DIR:piDir,
        PI_CHAT_WEB:config.chatWebSearch,PI_STUDIO_IDEA_CLASSIFIER:assistant?'off':config.ideaClassifier,PI_CHAT_CONFIRM:JSON.stringify(config.chatConfirmTools),
        PI_STUDIO_SCRATCH:workspace===SCRATCH?'1':'',...(workspace===SCRATCH&&config.researchPainting?{PI_RESEARCH_PAINTING:JSON.stringify(config.researchPainting)}:{}),PI_STUDIO_ASSISTANT:assistant?'1':'',PI_STUDIO_CREW:crew?'1':'',...(assistant?{PI_COMPUTER_ATTACHMENTS:attachmentsRoot(config)}:{}),...(workspace===SCRATCH?lent.env:{}),...env,PI_STUDIO_CODE_ROOT:config.codeRoot,
        PI_LIVE_TESTS:this.tests.file,PI_STUDIO_CODING:codingRules(config,workspace)}})
    child.stderr.resume() // SDK diagnostics can contain private prompts and configuration.
    child.stdin.on('error',()=>this.stop())
    child.on('error',()=>this.stop())
    child.once('close',()=>{ this.stop(); this.tests.dispose(); onEnd() })
    let partial = ''
    child.stdout.setEncoding('utf8')
    child.stdout.on('data',(chunk:string)=>{
      const lines = (partial+chunk).split('\n')
      partial = lines.pop()!
      if (partial.length > 64*1024*1024) return this.stop()
      for (const line of lines) {
        if (!line) continue
        let frame
        try { frame = JSON.parse(line) } catch { return this.stop() }
        // The work of another copy of this chat, shown here (openspec follow-other-copy D4). Not a turn of this session.
        if (frame.t === 'evt' && frame.name === 'agent' && frame.data?.followed) { this.emit('pi_frame',line); continue }
        this.lastActivity = Date.now()
        if (frame.t === 'req' && frame.method === 'studio.call') { this.answerStudio(frame); continue }
        if (frame.t === 'evt' && frame.name === 'ui.cancel' && this.studio.has(frame.data?.id)) { this.studio.get(frame.data.id)!.abort(); continue }
        if (frame.t === 'evt' || (frame.t === 'res' && frame.ok)) this.track(frame)
        this.attention.host(frame,line)
        this.keeper?.hostFrame(frame)
        if (frame.t === 'evt' && frame.name === 'host.ready') this.ready = line
        if (frame.t === 'res' && String(frame.id).startsWith('daemon:')) {
          const request = this.pending.get(frame.id)
          this.pending.delete(frame.id)
          if (frame.ok) request?.resolve(frame.data ?? {})
          else request?.reject(new Error(String(frame.error?.message ?? 'Host refused')))
          continue
        }
        this.emit('pi_frame',line)
      }
    })
  }
  private answerStudio({id,params}:{id:string,params?:any}) {
    const ending=new AbortController()
    this.studio.set(id,ending)
    void (this.onStudio?.(String(params?.name),params?.args,ending.signal)??Promise.resolve({error:'Not available in this chat.'}))
      .catch(e=>({error:String(e?.message??e).slice(0,300)}))
      .then(value=>{ this.studio.delete(id); if(!this.closed&&!ending.signal.aborted)return this.request('ui.respond',{id,value}) }).catch(()=>{})
  }
  emit(kind:string, payload:string, tab?:string) {
    const line = this.replay.push({sessionId:this.id,kind,payload,tab})
    if (this.socket?.readyState === WebSocket.OPEN) {
      if (this.socket.bufferedAmount > 16*1024*1024) this.socket.close(1013,'Reconnect with cursor')
      else this.socket.send(line)
    }
  }
  /** Observe host frames once, before replay. Never count snapshot history or streaming deltas. */
  track({t,name,data}:{t?:string,name?:string,data?:any}) {
    if (name === 'session.bound' && typeof data?.sessionFile === 'string') this.sessionFile = data.sessionFile
    if (name === 'session.bound') this.opening = 0
    if (name === 'session.bound' && this.sessionFile) this.onBound?.(this.sessionFile)
    let idea
    if (name === 'ui.status' && data?.key === 'idea') idea = data.text
    else if (t === 'res' || name === 'state' || name === 'state.snapshot' || name === 'session.bound' || name === 'session.state') {
      // `state` events and mutation replies nest the snapshot; session.snapshot replies return it directly.
      idea = data?.state?.extensionStatuses?.idea ?? data?.extensionStatuses?.idea
      const named = (data?.state ?? data)?.sessionName
      if (named !== undefined) this.sessionName = named || null
    }
    if (idea === 'on' || idea === 'off') this.ideaOn = idea === 'on'
    if (name === 'side') this.side = data?.running === true
    if (name === 'agent') {
      if (data?.type === 'agent_start') this.running = true
      else if (data?.type === 'agent_end' || data?.type === 'agent_settled') this.running = false
      else if (data?.type === 'message_end' && data.message?.role === 'assistant') {
        const content = data.message.content
        const text = Array.isArray(content) ? content.filter(b=>b?.type === 'text' && typeof b.text === 'string')
          .map(b=>b.text).join('\n') : typeof content === 'string' ? content : ''
        this.metrics?.recordAssistantText(this.ideaOn, text)
      }
    }
  }
  /** Idle enough to hand over: no turn, no side answer, no terminal, and nothing moving for [quietMs]. */
  idle(quietMs:number, now=Date.now()) {
    return !this.closed && !this.running && !this.side && this.terminals.size===0 && now-this.lastActivity>=quietMs
  }
  /** One host command issued by the daemon itself (`daemon:` IDs never reach a client). */
  request(cmd:string, args:object, timeoutMs=15000) {
    return new Promise<any>((resolve,reject)=>{
      const id = 'daemon:'+randomUUID()
      const timer = setTimeout(()=>{this.pending.delete(id);reject(new Error(cmd+' timeout'))},timeoutMs)
      this.pending.set(id,{resolve:r=>{clearTimeout(timer);resolve(r)},reject:e=>{clearTimeout(timer);reject(e)}})
      this.child.stdin.write(JSON.stringify({id,cmd,args})+'\n')
    })
  }
  /** Without [messages] the reply is only what a client needs to attach; it reads the messages in pages. */
  async snapshot(messages=true) {
    const state = await this.request('session.snapshot',{messages})
    if(!messages)return {host:this.host,headSeq:this.replay.head,ready:this.ready,state}
    return {host:this.host,headSeq:this.replay.head,ready:this.ready,state,history:state.messages ?? []}
  }
  /**
   * This chat as a file for the phone (openspec export-import-mac-chats D1). It has no name any more when it is
   * returned, so nothing stays behind whatever happens to the reader. The host only writes inside the project or the
   * sessions folder; no list of chats shows a hidden file that does not end in `.jsonl`.
   */
  async exportFile(format:'html'|'jsonl', themeName?:string) {
    const outputPath = join(this.sessionDir??defaultSessionDir(this.agentDir),'.export-'+randomUUID())
    try {
      await this.request('session.export',{outputPath,format,...(themeName?{themeName}:{})},120000)
      return await open(outputPath,'r')
    } finally { await rm(outputPath,{force:true}) }
  }
  /** Begins a conversation in this host, for the daemon itself. */
  async openNew(timeoutMs=30000) {
    const deadline = Date.now()+timeoutMs
    while (!this.ready) {
      if (this.closed || Date.now()>deadline) throw new Error('Host did not start')
      await new Promise(r=>setTimeout(r,50))
    }
    this.opening = Date.now()
    await this.request('session.open',{session:{},...(this.workspace===SCRATCH?{trust:true}:{})},Math.max(1000,deadline-Date.now()))
  }
  /** Opens [file] in this host, as the client's own `session.open` would. Waits for `host.ready` first. */
  async openFile(file:string, timeoutMs=30000) {
    const deadline = Date.now()+timeoutMs
    while (!this.ready) {
      if (this.closed || Date.now()>deadline) throw new Error('Host did not start')
      await new Promise(r=>setTimeout(r,50))
    }
    this.opening = Date.now()
    await this.request('session.open',{session:{file},...(this.workspace===SCRATCH?{trust:true}:{})},Math.max(1000,deadline-Date.now()))
  }
  /** Writes one client frame to the host, or queues it while frozen, unless it must go [now]. */
  deliver(payload:string,now=false) {
    if (this.frozen&&!now) { this.frozen.push(payload); return }
    if (/"cmd"\s*:\s*"session\.(open|switch|new|fork|forkFrom|clone|import\w*)"/.test(payload)) this.opening = Date.now()
    this.child.stdin.write(payload+'\n')
  }
  /** Ends this session after a handover: clients reconnect to the same ID, now on the newer daemon. */
  moved() {
    this.socket?.close(4009,'Moved')
    this.socket=undefined
    this.stop()
  }
  /** [host] names the process [cursor] was counted in, when the client knows it. */
  attach(socket:WebSocket, cursor:number, host?:string) {
    const missed = host && host!==this.host ? null : this.replay.after(cursor)
    if (!missed) {
      socket.send(JSON.stringify({kind:'resync_required'}))
      socket.close(4009,'Snapshot required')
      return
    }
    this.socket?.close(4001,'Replaced')
    this.socket = socket
    socket.on('close',()=>{if(this.socket===socket)this.socket=undefined})
    socket.on('error',()=>socket.terminate())
    socket.on('message',(data,binary)=>{
      if (this.socket!==socket || binary || socket.readyState!==WebSocket.OPEN) return
      try {
        const msg = clientFrame.parse(JSON.parse(data.toString()))
        if (msg.kind==='ping') return socket.send('{"kind":"pong"}')
        if (msg.kind==='pi_frame') {
          const frame = JSON.parse(msg.payload)
          if (typeof frame.cmd!=='string'||typeof frame.id!=='string'||frame.id.startsWith('daemon:'))
            throw Error()
          if (this.child.stdin.writableLength > 8*1024*1024) return socket.close(1013,'Host busy')
          this.lastActivity = Date.now()
          this.attention.client(frame)
          // Only the dedicated owner route may forward the settings function.
          if (frame.cmd === 'a2ui.call' && frame.args?.name === 'ownerProfile') throw Error()
          if (frame.cmd === 'chat.send') this.onOwner?.(frame.args?.images?.length || frame.args?.behavior === 'followUp' ? undefined : frame.args?.message)
          if (this.keeper) {
            const refused = this.keeper.client(frame)
            if (refused) return this.emit('pi_frame',JSON.stringify(refused))
            return this.deliver(JSON.stringify(frame))
          }
          if (frame.cmd === 'a2ui.error') this.metrics?.recordA2uiError(this.ideaOn)
          this.deliver(this.workspace===SCRATCH?scratchFrame(msg.payload):msg.payload)
          return
        }
        if(this.frozen && msg.kind==='pty_open') throw Error('Moving')
        const tab = msg.tab
        const term = this.terminals.get(tab)
        if (msg.kind==='pty_open') {
          if (term) return
          if (this.terminals.size>=8) throw Error()
          const shell = pty.spawn('/bin/zsh',['-f'],{cwd:this.cwd,name:'xterm-256color',cols:80,rows:24,env:{...sessionEnv(),TERM:'xterm-256color'}})
          this.terminals.set(tab,shell)
          shell.onData(chunk=>this.emit('pty_output',chunk,tab))
          shell.onExit(({exitCode})=>{this.terminals.delete(tab);this.emit('pty_exit',String(exitCode),tab)})
        } else if (msg.kind==='pty_close') term?.kill()
        else if (msg.kind==='pty_input') term?.write(msg.payload)
        else if (msg.kind==='pty_resize') term?.resize(msg.cols,msg.rows)
      } catch { socket.close(1008,'Invalid command') }
    })
    for (const line of missed) socket.send(line)
    socket.send(JSON.stringify({kind:'caught_up',host:this.host,headSeq:this.replay.head}))
    // A client that starts from a snapshot has not seen a question asked before it. The app knows a
    // question by its ID, so one it already shows is not shown twice (openspec chat-attention D10).
    for (const line of this.attention.waiting()) this.emit('pi_frame',line)
  }
  stop() {
    if (this.closed) return
    this.closed=true
    for(const ending of this.studio.values())ending.abort()
    this.attention.dispose()
    this.onAttention?.changed()
    // The assistant comes back under the same ID; any other chat is over.
    if(this.keeper)this.socket?.close(4009,'Restarting'); else this.socket?.close(4004,'Host ended')
    for(const entry of this.pending.values()) entry.reject(new Error('Host ended'))
    this.pending.clear()
    for(const shell of this.terminals.values()) shell.kill()
    this.child.stdin.end()
    if (this.child.exitCode===null && !this.child.killed) this.child.kill()
  }
}
