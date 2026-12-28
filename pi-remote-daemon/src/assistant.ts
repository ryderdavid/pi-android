// The owner's assistant: one Pi chat that this daemon keeps open (openspec run-assistant-on-pi D1 to D4).
//
// It has its own agent directory, starts with the daemon, is never ended to make room, and is started again when
// it dies. Nothing reaches it before the packages it needs have reported themselves: without them its tools would
// be missing, and the owner's `!` would run on the Mac.
import { execFileSync } from 'node:child_process'
import { closeSync, existsSync, fsyncSync, mkdirSync, openSync, readFileSync, renameSync, rmSync, writeSync } from 'node:fs'
import { readFile, readdir, stat } from 'node:fs/promises'
import { dirname, isAbsolute, join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { z } from 'zod'
import { readPrivate } from './agent-config.ts'
import { asSent } from './attachments.ts'
import type { Session } from './session.ts'
import { readHeader } from './session-storage.ts'

export const ASSISTANT='assistant'
/** Entries that pi-assistant writes (the package is separate, so the name is all they share). */
export const GAVE_UP='assistant.gave_up'

const absolute=z.string().max(1024).refine(isAbsolute)
const settings=z.object({
  /** Its own packages, tools, instructions and sign-in. Never the owner's `~/.pi/agent`. */
  agentDir:absolute,
  /** The folder Pi starts in on the Mac. Its tools do not work here but in its own computer. */
  desk:absolute,
  /** What the phone calls it. */
  name:z.string().trim().min(1).max(40).default('Assistant'),
  /** The command that shows its computer's screen: `bin/screen.ts` of the package pi-computer. */
  screen:absolute.optional(),
  /** Status keys that must be set before anything is let through. Each belongs to a package it cannot be without. */
  needs:z.array(z.string().min(1).max(64)).min(1).max(8).default(['computer']),
}).strict()
export type AssistantSettings=z.infer<typeof settings>
/** Null without one. A file of its own, because an older daemon must still load the main configuration. */
export function readAssistant(dir:string):AssistantSettings|null{
  const raw=readPrivate(join(dir,'assistant.json'))
  return raw===null?null:settings.parse(raw)
}

/** Whole or not at all, and on the disk when this returns: it is what is left after a power cut. */
export function save(file:string,value:unknown){
  mkdirSync(dirname(file),{recursive:true,mode:0o700})
  const temp=file+'.'+randomUUID(), handle=openSync(temp,'wx',0o600)
  try { writeSync(handle,JSON.stringify(value)); fsyncSync(handle) } catch(e){ rmSync(temp,{force:true}); throw e } finally { closeSync(handle) }
  renameSync(temp,file)
}
export function load<T>(file:string,shape:z.ZodType<T>,otherwise:T):T{
  try { return shape.parse(JSON.parse(readFileSync(file,'utf8'))) } catch { return otherwise }
}

const waitingMessage=z.object({
  /** When Pi took it into the conversation: the time of its entry in the chat file. */
  took:z.number().optional(),frame:z.string(),at:z.number(),args:z.record(z.string(),z.unknown()),tries:z.number().int()})
type Waiting=z.infer<typeof waitingMessage>
/** Marks a frame from his own screen. An answer to a `daemon:` frame never reaches a phone. */
const FROM_SCREEN='daemon:'
/** Pi may compact the conversation before it takes a message. */
const ACK_MS=20_000
export const isCommand=(text:string)=>/^\s*[/!]/.test(text)
/** How often one message is handed over. It was never saved, so nothing has acted on it yet. */
const HANDOVERS=5

/** What a chat file says the owner wrote. A last line that was cut off is skipped. */
export async function ownerMessages(file:string,since:number):Promise<{text:string,at:number}[]>{
  const out:{text:string,at:number}[]=[]
  for(const line of (await readFile(file,'utf8').catch(()=>'')).split('\n')){
    if(!line.includes('"role":"user"'))continue
    let entry
    try { entry=JSON.parse(line) } catch { continue }
    const at=entry.message?.timestamp??Date.parse(entry.timestamp)
    if(entry.type!=='message'||entry.message?.role!=='user'||!(at>=since))continue
    const {content}=entry.message
    out.push({at,text:typeof content==='string'?content:(content??[]).map((c:any)=>c?.type==='text'?c.text:'').join('\n')})
  }
  return out
}

/** The last thing the assistant said, for the line under its name. */
async function lastReply(file:string):Promise<{text:string,at:number}|null>{
  const lines=(await readFile(file,'utf8').catch(()=>'')).split('\n')
  for(let i=lines.length-1;i>=0;i--){
    if(!lines[i].includes('"role":"assistant"'))continue
    try {
      const {message,timestamp}=JSON.parse(lines[i]), text=contentText(message?.content).trim()
      if(message?.role==='assistant'&&text)return {text,at:message.timestamp??Date.parse(timestamp)}
    } catch { continue }
  }
  return null
}

const startedAt=(pid:number)=>{
  try { return execFileSync('/bin/ps',['-o','lstart=','-p',String(pid)],{encoding:'utf8',env:{LC_ALL:'C'}}).trim() } catch { return '' }
}

export type AssistantState='waiting'|'starting'|'ready'|'gave_up'
type Frame={t?:string,id?:string,name?:string,ok?:boolean,data?:any,cmd?:string,args?:any}
export type ResidentHost={
  /** A new process for the chat under this session ID, known to the server when this returns. */
  create(id:string,settings:AssistantSettings):Session
  changed():void
  /** Pi did not take a message that came from his own screen. */
  refused?(message:string,why:string):void
  /** A message or command has ended without becoming part of the conversation. */
  over?():void
  /** He is there. */
  started?():void
  /** He ended before he was there. */
  stumbled?(problem:string|null):void
  /** Tells the owner that it needs him. */
  failed(text:string,sessionFile:string|undefined):void
  now?:()=>number
}
export type ResidentTimes={
  /** Pauses before the next start. Ending this often in a row means that it cannot run. */
  pauses:number[]
  /** Having lasted this long, it did start. */
  steadyMs:number
  readyMs:number
  lockMs:number
  /** How long a call of the phone waits until Pi has said what became of a message. */
  ackMs?:number
  /** How long Stop waits for work that does not end, before his process is ended. */
  haltMs?:number
}
export const TIMES:ResidentTimes={pauses:[0,1000,3000,10_000,30_000],steadyMs:60_000,readyMs:45_000,lockMs:3000}

const MOVE_AGAIN=10*60_000

/** Changing to another conversation would leave this one without anybody. A new one is allowed: it clears the chat. */
const REFUSED=/^session\.(open|switch|fork|forkFrom|clone|import\w*)$/
const say=(e:unknown)=>String((e as Error)?.message??e).slice(0,200)

export class Resident {
  readonly settings:AssistantSettings
  readonly id:string
  state:AssistantState='waiting'
  /** Why it is not running, for the owner. */
  problem:string|null=null
  session?:Session
  /** What it said last. */
  last:{text:string,at:number}|null=null
  private readonly host:ResidentHost
  readonly times:ResidentTimes
  private readonly dir:string
  private failures=0
  private begun=0
  private timer?:NodeJS.Timeout
  private closing=false
  private moveAgain=0
  private waiters:(()=>void)[]=[]
  private statuses=new Set<string>()
  /** One of its packages says that it must not work like this, and why. */
  private refused:string|null=null
  private noted=''
  private waiting:Waiting[]=[]
  /** The names of the messages that came from his own screen. */
  private names:string[]=[]
  /** Frames whose message Pi has taken into the conversation; they go when the turn has settled. */
  private readonly taken=new Set<string>()
  private readonly me=process.pid+' '+startedAt(process.pid)+' '+randomUUID()

  constructor(value:AssistantSettings,host:ResidentHost,times:ResidentTimes=TIMES){
    this.settings=value; this.host=host; this.times=times
    this.dir=join(value.agentDir,'assistant')
    mkdirSync(value.desk,{recursive:true,mode:0o700}); mkdirSync(this.dir,{recursive:true,mode:0o700})
    // The same ID after every restart, so that a phone finds its chat again.
    const known=load(this.file('session.json'),z.object({id:z.string().regex(/^sess_[0-9a-f-]{36}$/)}),{id:''})
    this.id=known.id||'sess_'+randomUUID()
    if(!known.id)save(this.file('session.json'),{id:this.id})
    this.recall()
  }
  /** Goes up whenever the files were read again, for whoever keeps something of his in memory as well. */
  recalls=0
  /** Only the daemon that has him writes his files. */
  get holds(){ return this.holder()===this.me }
  /** What the last holder left. Another daemon may have written it since this one started. */
  private used:{at:number,text:string}[]=[]
  /** The last messages from his screen that ended without being in the conversation. */
  unsaid:string[]=[]
  private recall(){
    this.recalls++
    this.waiting=load(this.file('inbox.json'),z.array(waitingMessage),[])
    this.names=load(this.file('sent.json'),z.array(z.string()),[])
    this.unsaid=load(this.file('over.json'),z.array(z.string()),[])
    this.used=load(this.file('used.json'),z.array(z.object({at:z.number(),text:z.string()})),[])
    // It may have stopped between the two files.
    for(const w of this.waiting)if(w.frame.startsWith(FROM_SCREEN)&&!this.names.includes(w.frame.slice(FROM_SCREEN.length)))this.names.push(w.frame.slice(FROM_SCREEN.length))
  }
  private file(name:string){ return join(this.dir,name) }

  // -------------------------------------------------------------- one holder

  private holder(){ try { return readFileSync(this.file('holder'),'utf8') } catch { return '' } }
  /** False while another living daemon has it. */
  private hold(){
    const holder=this.holder()
    if(holder===this.me)return true
    const [pid,...rest]=holder.split(' ')
    if(holder&&startedAt(Number(pid))===rest.slice(0,-1).join(' ')&&rest.length>1)return false
    this.takeOver()
    if(this.holder()!==this.me)return false
    this.recall()
    return true
  }
  private takeOver(holder=this.me){
    const temp=this.file('holder.'+randomUUID()), handle=openSync(temp,'wx',0o600)
    writeSync(handle,holder); closeSync(handle); renameSync(temp,this.file('holder'))
  }
  private release(){ if(this.holder()===this.me)rmSync(this.file('holder'),{force:true}) }

  // -------------------------------------------------------------- keeping it open

  start(){
    if(this.closing||this.session||this.state==='gave_up')return
    clearTimeout(this.timer)
    if(!this.hold()){ this.timer=setTimeout(()=>this.start(),this.times.lockMs); return }
    void this.run()
  }
  /** The owner opens the chat, or asks for it: try again even after giving up. */
  wake(){ if(this.state==='gave_up'){ this.failures=0; this.state='waiting'; this.problem=null }; this.start() }
  private async run(){
    this.state='starting'; this.begun=Date.now(); this.statuses.clear(); this.refused=null; this.taken.clear()
    const session=this.session=this.host.create(this.id,this.settings)
    // Until it is ready, what the phone sends waits here.
    session.frozen=[]
    this.host.changed()
    try {
      await this.open(session)
      if(this.session!==session)return
      await this.ready(session)
    } catch(e){
      if(this.session!==session)return
      this.problem=say(e)
      console.warn('assistant:',this.problem)
      session.stop()
    }
  }
  private async open(session:Session){
    const deadline=Date.now()+this.times.readyMs
    const until=async(done:()=>boolean,what:string)=>{
      while(!done()){
        if(session.closed)throw Error(this.problem??'its process ended')
        if(this.refused)throw Error(this.refused)
        if(Date.now()>deadline)throw Error(what)
        await new Promise(r=>setTimeout(r,25))
      }
    }
    await until(()=>!!session.ready,'its process did not start')
    await this.known()
    // The built-in tools would work on the Mac. The packages bring their own, for its computer.
    // Pi writes a new conversation with its first message. Until then the newest file is the one that was cleared.
    const cleared=load(this.file('cleared.json'),z.object({file:z.string(),at:z.number()}),{file:'',at:0})
    const noted=load(this.file('chat.json'),z.object({file:z.string()}),{file:''}).file
    const empty=!!cleared.file&&cleared.file===noted&&!await this.begunSince(cleared.file,cleared.at)
    await session.request('session.open',{session:empty?{}:{continue:true},trust:true,noTools:'builtin'},Math.max(1000,deadline-Date.now()))
    await until(()=>this.settings.needs.every(n=>this.statuses.has(n)),
      'a package it cannot be without did not load: '+this.settings.needs.join(', '))
    if(this.refused)throw Error(this.refused)
  }
  /**
   * Pi passes over a chat file whose first line it cannot read, or that is gone, and begins an empty one. The assistant
   * would then have forgotten everything without a word. So the last file it wrote is noted, and has to be there.
   */
  private async known(){
    let file:unknown
    try { file=JSON.parse(readFileSync(this.file('chat.json'),'utf8')).file } catch { return }
    if(typeof file==='string'&&!await readHeader(file))
      throw Error(`its conversation ${existsSync(file)?'cannot be read':'is gone'}. Put it back from the backup, or delete assistant/chat.json to begin a new one: ${file}`)
  }
  /** Whether a conversation was written after the one that was cleared. It may have ended before that was noted. */
  private async begunSince(cleared:string,at:number){
    const dir=join(this.settings.agentDir,'sessions')
    for(const name of await readdir(dir,{recursive:true}).catch(()=>[])){
      const file=join(dir,name)
      if(name.endsWith('.jsonl')&&file!==cleared&&(await stat(file).catch(()=>null))?.mtimeMs!>=at)return true
    }
    return false
  }
  private remember(session?:Session){
    const file=session?.sessionFile
    // Pi writes a new chat's file with the first message.
    if(file&&file!==this.noted&&existsSync(file)){ this.noted=file; save(this.file('chat.json'),{file}) }
  }
  private async ready(session:Session){
    await this.handOver(session)
    // Before the way is open: nothing may come between that and what waited for it.
    if(session.sessionFile)this.last??=await lastReply(session.sessionFile)
    if(this.session!==session||session.closed)return
    const queued=session.frozen??[]
    session.frozen=undefined
    this.state='ready'; this.problem=null
    this.host.started?.()
    this.remember(session)
    const behind=this.unheard().some(w=>w.tries>0)
    for(const payload of queued){
      const frame=(()=>{ try { return JSON.parse(payload) } catch { return {} } })()
      if(!String(frame.id).startsWith(FROM_SCREEN)){ session.deliver(payload); continue }
      void this.fly(frame.id)
      if(behind&&frame.cmd==='chat.send'){
        frame.args={...frame.args,behavior:'followUp'}
        this.keepWaiting(this.waiting.map(w=>w.frame===frame.id?{...w,args:frame.args}:w))
      }
      session.deliver(JSON.stringify(frame))
    }
    this.host.changed()
    for(const done of this.waiters.splice(0))done()
  }
  /** Its process has ended. The server calls this for every end, also a wanted one. */
  ended(session:Session){
    if(this.session!==session)return
    this.session=undefined
    this.land()
    if(this.closing)return
    // Before the next start, which may need what this puts right.
    if(this.state==='starting')this.host.stumbled?.(this.problem)
    this.state='waiting'
    this.failures=Date.now()-this.begun>=this.times.steadyMs?0:this.failures+1
    if(this.failures>this.times.pauses.length){
      this.state='gave_up'
      this.problem??='it ended '+this.failures+' times in a row'
      this.host.failed('Your assistant cannot start: '+this.problem,session.sessionFile)
      for(const done of this.waiters.splice(0))done()
      this.host.changed()
      return
    }
    const pause=this.times.pauses[Math.max(0,this.failures-1)]
    // At once the first time, so that a phone that comes back finds it.
    if(pause===0)this.start(); else this.timer=setTimeout(()=>this.start(),pause)
    this.host.changed()
  }
  /** Pi has ended: nothing will be said about what was on its way. */
  private land(){
    for(const f of [...this.flights.values()])f.end(null)
    // A command ends with his process, and is not repeated.
    for(const id of this.commands.keys())this.unsay(id)
    this.commands.clear()
  }
  /** Resolves with the live session, or null when it is not there in time. */
  async wait(ms=40_000):Promise<Session|null>{
    this.wake()
    if(this.state!=='ready')await new Promise<void>(done=>{
      const timer=setTimeout(done,ms)
      this.waiters.push(()=>{ clearTimeout(timer); done() })
    })
    return this.state==='ready'&&this.session&&!this.session.closed?this.session:null
  }
  /** Ends his process when nothing goes on, so that he starts with what is in his files now. */
  restart(){
    const {session}=this
    if(this.state!=='ready'||!session||session.closed||session.frozen||session.running||session.side||this.flying||this.unheard().length||session.attention.open().length)return false
    session.stop()
    return true
  }
  close(){ this.closing=true; clearTimeout(this.timer); this.session?.stop(); this.release() }

  // -------------------------------------------------------------- moving to a newer daemon

  /** Another daemon has it now. */
  gone(){ this.land(); this.closing=true; clearTimeout(this.timer); this.session=undefined; this.state='waiting' }
  /** Takes it from [other], which has frozen it. Throws when it does not start here; the other one then goes on. */
  async adopt(commit:()=>Promise<string[]>){
    if(this.session)throw Error('Already here')
    clearTimeout(this.timer)
    const before=this.holder()
    this.takeOver()
    this.state='starting'; this.begun=Date.now(); this.statuses.clear(); this.refused=null; this.taken.clear()
    this.recall()
    const session=this.session=this.host.create(this.id,this.settings)
    session.frozen=[]
    try {
      await this.open(session)
      session.frozen.unshift(...await commit())
    } catch(e){
      this.session=undefined; session.stop(); this.state='waiting'
      console.warn('assistant: not moved here:',say(e))
      // The other one has it again. Each try stops its chat for a while, so the next is not at once. When the other
      // one ends, this one starts it.
      this.moveAgain=Date.now()+MOVE_AGAIN
      if(before)this.takeOver(before); else this.release()
      this.timer=setTimeout(()=>this.start(),this.times.lockMs)
      throw e
    }
    await this.ready(session)
  }
  get mayMove(){ return !this.session&&Date.now()>=this.moveAgain }
  /** After a failed move the old holder is again the one. */
  keep(){ this.takeOver() }

  // -------------------------------------------------------------- what goes through

  /** A frame from the phone, before it is passed on. Returns an answer when it must not be. */
  client(frame:Frame):object|null{
    if(frame.cmd&&REFUSED.test(frame.cmd))return {t:'res',id:frame.id,ok:false,error:{code:'rejected',message:'The assistant has one chat.'}}
    if(frame.cmd==='session.new'&&frame.args)delete frame.args.cwd
    if(frame.cmd==='chat.stop'){
      // On the disk first: Pi may be gone before it has stopped, and stopped work is not taken up again.
      save(this.file('stopped.json'),{at:Date.now()})
      if(frame.args?.clearQueue)this.keepWaiting([])
    }
    const message=frame.args?.message
    // Pi's own commands are not messages; doing one twice could be wrong.
    if(frame.cmd==='chat.send'&&typeof message==='string'&&!/^\s*[/!]/.test(message))
      this.keepWaiting([...this.waiting,{frame:frame.id!,at:Date.now(),args:frame.args,tries:0}].slice(-50))
    return null
  }
  /** A frame from the chat's process. */
  hostFrame(frame:Frame){
    this.read(frame)
    if(frame.t==='res'&&frame.id)this.flights.get(frame.id)?.end(frame)
  }
  private read(frame:Frame){
    const {data}=frame
    if(frame.t==='evt'&&frame.name==='ui.status'&&data?.key==='refused'&&data.text)this.refused=say(data.text)
    else if(frame.t==='evt'&&frame.name==='ui.status'&&typeof data?.key==='string'&&data.text)this.statuses.add(data.key)
    // Also when nobody waits for the answer any more, and for a message that was handed over again.
    else if(frame.t==='res'&&this.waiting.some(w=>w.frame===frame.id)){
      const it=this.waiting.find(w=>w.frame===frame.id)!, own=it.frame.startsWith(FROM_SCREEN)
      // A package that took it for itself: it will not be in the conversation.
      const over=!frame.ok||data?.disposition==='handled'
      if(over)this.keepWaiting(this.waiting.filter(w=>w!==it))
      if(!frame.ok&&own){
        this.forget(it.frame.slice(FROM_SCREEN.length))
        if(!this.listening.has(it.frame))this.host.refused?.(String(it.args.message),say((frame as any).error?.message??'refused'))
      }
      if(over&&own)this.unsay(it.frame)
      if(over)this.host.over?.()
    }
    else if(frame.t==='res'&&this.commands.has(String(frame.id))){
      const id=String(frame.id), text=this.commands.get(id)!
      this.commands.delete(id); this.unsay(id)
      if(!frame.ok&&!this.listening.has(id))this.host.refused?.(text,say((frame as any).error?.message??'refused'))
      this.host.over?.()
    }
    else if(frame.t==='evt'&&frame.name==='agent'){
      const role=data?.type==='message_end'&&data.message?.role
      if(role==='user'){
        const text=contentText(data.message.content)
        const found=this.waiting.find(w=>!this.taken.has(w.frame)&&same(w,text))
        if(found){
          this.taken.add(found.frame)
          this.keepWaiting(this.waiting.map(w=>w===found?{...w,took:data.message.timestamp}:w))
        }
        this.remember(this.session)
      } else if(role==='assistant'){
        const text=contentText(data.message.content).trim()
        if(text){ this.last={text,at:data.message.timestamp??Date.now()}; this.host.changed() }
      } else if(role==='custom'&&data.message.customType===GAVE_UP)this.host.failed(contentText(data.message.content).split('\n')[0],this.session?.sessionFile)
      else if(data?.type==='agent_settled'){
        this.remember(this.session)
        this.finish(this.taken)
        this.taken.clear()
      }
    }
  }
  // -------------------------------------------------------------- his own screen (assistant-link.ts)

  /** Whether the message with this name has come before, also before a restart. */
  knows(name:string){ return this.names.includes(name)||this.waiting.some(w=>w.frame===FROM_SCREEN+name) }
  note(name:string){ this.names=[...this.names.filter(n=>n!==name),name].slice(-1000); save(this.file('sent.json'),this.names) }
  private forget(name:string){ this.names=this.names.filter(n=>n!==name); save(this.file('sent.json'),this.names) }
  /** What is on its way to Pi, until Pi has said what became of it or has ended. */
  private readonly flights=new Map<string,{over:Promise<Frame|null>,end(frame:Frame|null):void}>()
  /** Those that a call of the phone still waits for. */
  private readonly listening=new Set<string>()
  private fly(id:string){
    let end!:(frame:Frame|null)=>void
    const over=new Promise<Frame|null>(done=>{ end=f=>{ this.flights.delete(id); done(f) } })
    this.flights.set(id,{over,end})
    return over
  }
  /** Commands from his screen that still run: they never become part of the conversation. */
  private commands=new Map<string,string>()
  private unsay(frame:string){ this.unsaid=[...this.unsaid,frame.slice(FROM_SCREEN.length)].slice(-50); save(this.file('over.json'),this.unsaid) }
  get flying(){ return this.flights.size>0 }
  /** Resolves when Pi has taken or refused everything that is on its way to it. */
  async dispatched(){ await Promise.all([...this.flights.values()].map(f=>f.over)) }
  /**
   * Takes a message from his screen. It is on the disk before Pi hears of it, and goes to Pi as soon as there is one.
   * `kept`: it goes to him as soon as he is there. `done`: it is no message in the conversation, such as a command.
   * `later`: too much waits already or, for one of Pi's own commands, he is not there: those are never repeated.
   */
  async say(name:string,text:string):Promise<'taken'|'kept'|'done'|'later'|{refused:string}>{
    if(this.knows(name))return 'kept'
    // While another daemon has him, it is the one that writes his inbox.
    if(this.holder()!==this.me)return 'later'
    // Behind those that a crash had held up. Pi takes what steers before what follows, and would turn the order round.
    const behind=this.unheard().some(w=>w.tries>0||w.args.behavior==='followUp')
    const frame={cmd:'chat.send',id:FROM_SCREEN+name,args:{message:text,...(behind?{behavior:'followUp'}:{})}}, live=this.session&&!this.session.closed?this.session:null
    const command=isCommand(text)
    if(command){
      if(!live||this.state!=='ready')return 'later'
      this.note(name); this.commands.set(frame.id,text)
    } else {
      if(this.waiting.length>=50)return 'later'
      this.keepWaiting([...this.waiting,{frame:frame.id,at:Date.now(),args:frame.args,tries:0}])
      this.note(name)
    }
    if(!live||this.state!=='ready'){ live?.deliver(JSON.stringify(frame)); return 'kept' }
    const over=this.fly(frame.id)
    this.listening.add(frame.id)
    live.deliver(JSON.stringify(frame))
    const ack=await within(over,this.times.ackMs??ACK_MS)
    this.listening.delete(frame.id)
    if(!ack)return 'kept'
    if(!ack.ok){ this.forget(name); return {refused:say((ack as any).error?.message??'refused')} }
    return command||(ack.data as any)?.disposition==='handled'?'done':'taken'
  }
  /** Whether one of his packages has said so. */
  has(status:string){ return this.statuses.has(status) }
  /** What the owner wrote and Pi has not taken into the conversation yet. */
  unheard(){ return this.waiting.filter(w=>!this.taken.has(w.frame)) }
  /** The same with those that he has just taken, which the file may not show yet. */
  sent(){ return {waiting:this.waiting,taken:new Set(this.taken)} }
  /** Begins an empty conversation. The old file stays, and a restart does not bring it back. */
  async clear(){
    const session=this.session
    if(!session||session.closed||this.state!=='ready')throw Error('not there')
    this.keepWaiting([])
    const before=session.sessionFile
    if(before&&existsSync(before))save(this.file('cleared.json'),{file:before,at:Date.now()})
    const {cancelled}=await session.request('session.new',{},30_000)
    if(cancelled){ rmSync(this.file('cleared.json'),{force:true}); throw Error('refused') }
    this.last=null; this.taken.clear()
  }
  private keepWaiting(next:Waiting[]){ this.waiting=next; save(this.file('inbox.json'),next) }
  /**
   * These are in the chat file. Which entry each one became is on the disk until nothing older waits: the same words
   * once more are another message, and must not be taken for this entry.
   */
  private finish(frames:Set<string>){
    const over=this.waiting.filter(w=>frames.has(w.frame)), rest=this.waiting.filter(w=>!frames.has(w.frame))
    if(!over.length)return
    const oldest=Math.min(...rest.map(w=>w.at))
    this.used=[...this.used,...over.flatMap(w=>w.took===undefined?[]:[{at:w.took,text:String(w.args.message)}])].filter(u=>u.at>=oldest)
    // In this order: a message with its entry in both files is still only one.
    save(this.file('used.json'),this.used)
    this.keepWaiting(rest)
  }
  /** Messages the last process had not saved. What the chat file has is done; frames still queued here are not lost. */
  private async handOver(session:Session){
    if(!this.waiting.length)return
    const saved=session.sessionFile?await ownerMessages(session.sessionFile,Math.min(...this.waiting.map(w=>w.at))):[]
    // Only now: more may have come while the file was read.
    const queued=new Set((session.frozen??[]).map(p=>{ try { return JSON.parse(p).id } catch { return '' } }))
    const pull=(at:number,text:string)=>{ const i=saved.findIndex(m=>m.at===at&&asSent(m.text)===asSent(text)); return i>=0&&!!saved.splice(i,1) }
    const done=new Set<string>()
    for(const w of this.waiting)if(w.took!==undefined&&pull(w.took,String(w.args.message)))done.add(w.frame)
    for(const u of this.used)pull(u.at,u.text)
    const found=this.waiting.map(w=>{
      if(done.has(w.frame))return w
      // Saved after it was accepted: the same words from before are another message.
      const i=saved.findIndex(m=>m.at>=w.at&&same(w,m.text))
      if(i<0)return {...w,took:undefined}
      done.add(w.frame)
      return {...w,took:saved.splice(i,1)[0].at}
    })
    this.keepWaiting(found)
    this.finish(done)
    const lost=this.waiting.filter(w=>!queued.has(w.frame)), again=lost.filter(w=>w.tries<HANDOVERS), given=lost.filter(w=>w.tries>=HANDOVERS)
    this.keepWaiting(this.waiting.filter(w=>!given.includes(w)).map(w=>again.includes(w)?{...w,tries:w.tries+1}:w))
    for(const w of given)this.host.refused?.(String(w.args.message),'it was tried '+HANDOVERS+' times')
    for(const w of again){
      if(session.closed)return
      const over=this.fly(w.frame)
      session.deliver(JSON.stringify({cmd:'chat.send',id:w.frame,args:{...w.args,behavior:'followUp'}}),true)
      await within(over,this.times.ackMs??ACK_MS)
    }
  }
}
/** Null when it takes longer than [ms]. */
export const within=<T>(work:Promise<T>,ms:number):Promise<T|null>=>{
  let timer!:NodeJS.Timeout
  return Promise.race([work,new Promise<null>(done=>{ timer=setTimeout(()=>done(null),ms) })]).finally(()=>clearTimeout(timer))
}
export const contentText=(content:unknown)=>typeof content==='string'?content:Array.isArray(content)?content.map(c=>c?.type==='text'?c.text:'').join('\n'):''
const same=(w:Waiting,text:string)=>asSent(text)===asSent(String(w.args.message))
