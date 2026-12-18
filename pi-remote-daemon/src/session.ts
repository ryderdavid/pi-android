import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process'
import { randomUUID, createHash } from 'node:crypto'
import { resolve } from 'node:path'
import * as pty from 'node-pty'
import { WebSocket } from 'ws'
import { z } from 'zod'
import { knowledgeRequest } from './knowledge-policy.ts'
import { chatExtensions } from './chat-switch.ts'
import type { Config } from './config.ts'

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

export class Session {
  id = 'sess_' + randomUUID()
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
  openChat=false
  constructor(config:Config, workspace:string, cwd:string, onEnd:()=>void, openChat=false) {
    this.openChat=openChat
    this.replay = new Replay(config.ringBufferSize)
    this.cwd = cwd
    this.workspace = workspace
    const bundle = resolve(import.meta.dirname,'../../app/src/main/assets/guest/sdk-host/host.bundle.mjs')
    const extra:string[]=[]
    const sessionDir=config.sessionRoot?resolve(config.sessionRoot,createHash('sha256').update(cwd).digest('hex'))
      :workspace==='knowledge'?resolve(config.agentDir,'knowledge-sessions'):undefined
    if(sessionDir)extra.push('--session-dir',sessionDir)
    if(workspace==='knowledge'){
      this.id='sess_knowledge_'+randomUUID()
      this.sessionDir=sessionDir
      extra.push(...chatExtensions(config,openChat))
    }
    const child = this.child = spawn(process.execPath,[bundle,...extra,'--cwd',cwd,'--pi-dir',config.piDir,
      '--agent-dir',config.agentDir],{cwd,env:{...sessionEnv(),PI_CODING_AGENT_DIR:config.agentDir,PI_PACKAGE_DIR:config.piDir,PI_CHAT_WEB:config.chatWebSearch,PI_CHAT_OPEN:openChat?'1':'',PI_CHAT_CONFIRM:JSON.stringify(config.chatConfirmTools)}})
    child.stderr.resume() // SDK diagnostics can contain private prompts and configuration.
    child.stdin.on('error',()=>this.stop())
    child.on('error',()=>this.stop())
    child.once('close',()=>{ this.stop(); onEnd() })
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
        if (frame.t === 'evt' && frame.name === 'host.ready') this.ready = line
        if (frame.t === 'res' && String(frame.id).startsWith('daemon:')) {
          const request = this.pending.get(frame.id)
          this.pending.delete(frame.id)
          if (frame.ok) request?.resolve({headSeq:this.replay.head,ready:this.ready,state:frame.data,history:frame.data.messages ?? []})
          else request?.reject(new Error('Snapshot unavailable'))
          continue
        }
        this.emit('pi_frame',line)
      }
    })
  }
  emit(kind:string, payload:string, tab?:string) {
    const line = this.replay.push({sessionId:this.id,kind,payload,tab})
    if (this.socket?.readyState === WebSocket.OPEN) {
      if (this.socket.bufferedAmount > 16*1024*1024) this.socket.close(1013,'Reconnect with cursor')
      else this.socket.send(line)
    }
  }
  snapshot() {
    return new Promise<object>((resolve,reject)=>{
      const id = 'daemon:'+randomUUID()
      const timer = setTimeout(()=>{this.pending.delete(id);reject(new Error('Snapshot timeout'))},15000)
      this.pending.set(id,{resolve:r=>{clearTimeout(timer);resolve(r)},reject:e=>{clearTimeout(timer);reject(e)}})
      this.child.stdin.write(JSON.stringify({id,cmd:'session.snapshot',args:{messages:true}})+'\n')
    })
  }
  attach(socket:WebSocket, cursor:number) {
    const missed = this.replay.after(cursor)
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
          if(this.workspace==='knowledge') {
            try { this.child.stdin.write(knowledgeRequest(frame,this.sessionDir,this.openChat)+'\n') }
            catch { this.emit('pi_frame',JSON.stringify({t:'res',id:frame.id,ok:false,
              error:{code:'DENIED',message:this.openChat?'Unavailable in Chat':'Unavailable in read-only Chat'}})) }
          } else this.child.stdin.write(msg.payload+'\n')
          return
        }
        if(this.workspace==='knowledge') throw Error('No Knowledge PTY')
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
    socket.send(JSON.stringify({kind:'caught_up',headSeq:this.replay.head}))
  }
  stop() {
    if (this.closed) return
    this.closed=true
    this.socket?.close(4004,'Host ended')
    for(const entry of this.pending.values()) entry.reject(new Error('Host ended'))
    this.pending.clear()
    for(const shell of this.terminals.values()) shell.kill()
    this.child.stdin.end()
    if (this.child.exitCode===null && !this.child.killed) this.child.kill()
  }
}
