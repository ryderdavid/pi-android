// The owner's assistant: one Pi chat that this daemon keeps open (openspec run-assistant-on-pi D1 to D4).
//
// It has its own agent directory, starts with the daemon, is never ended to make room, and is started again when
// it dies. Nothing reaches it before the packages it needs have reported themselves: without them its tools would
// be missing, and the owner's `!` would run on the Mac.
import { execFileSync } from 'node:child_process'
import { closeSync, existsSync, fsyncSync, mkdirSync, openSync, readFileSync, renameSync, rmSync, writeSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import { dirname, isAbsolute, join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { z } from 'zod'
import { readPrivate } from './agent-config.ts'
import type { Session } from './session.ts'
import { readHeader } from './session-storage.ts'

export const ASSISTANT='assistant'
/** Entries that pi-assistant writes (the package is separate, so the name is all they share). */
const GAVE_UP='assistant.gave_up'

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
function save(file:string,value:unknown){
  mkdirSync(dirname(file),{recursive:true,mode:0o700})
  const temp=file+'.'+randomUUID(), handle=openSync(temp,'wx',0o600)
  try { writeSync(handle,JSON.stringify(value)); fsyncSync(handle) } catch(e){ rmSync(temp,{force:true}); throw e } finally { closeSync(handle) }
  renameSync(temp,file)
}
function load<T>(file:string,shape:z.ZodType<T>,otherwise:T):T{
  try { return shape.parse(JSON.parse(readFileSync(file,'utf8'))) } catch { return otherwise }
}

const waitingMessage=z.object({frame:z.string(),at:z.number(),args:z.record(z.string(),z.unknown()),tries:z.number().int()})
type Waiting=z.infer<typeof waitingMessage>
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
  private readonly times:ResidentTimes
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
  private waiting:Waiting[]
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
    this.waiting=load(this.file('inbox.json'),z.array(waitingMessage),[])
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
    return this.holder()===this.me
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
    await session.request('session.open',{session:{continue:true},trust:true,noTools:'builtin'},Math.max(1000,deadline-Date.now()))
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
  private remember(session?:Session){
    const file=session?.sessionFile
    // Pi writes a new chat's file with the first answer.
    if(file&&file!==this.noted&&existsSync(file)){ this.noted=file; save(this.file('chat.json'),{file}) }
  }
  private async ready(session:Session){
    await this.handOver(session)
    if(this.session!==session||session.closed)return
    const queued=session.frozen??[]
    session.frozen=undefined
    this.state='ready'; this.problem=null
    if(session.sessionFile)this.last??=await lastReply(session.sessionFile)
    this.remember(session)
    for(const payload of queued)session.deliver(payload)
    this.host.changed()
    for(const done of this.waiters.splice(0))done()
  }
  /** Its process has ended. The server calls this for every end, also a wanted one. */
  ended(session:Session){
    if(this.session!==session)return
    this.session=undefined
    if(this.closing)return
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
  /** Resolves with the live session, or null when it is not there in time. */
  async wait(ms=40_000):Promise<Session|null>{
    this.wake()
    if(this.state!=='ready')await new Promise<void>(done=>{
      const timer=setTimeout(done,ms)
      this.waiters.push(()=>{ clearTimeout(timer); done() })
    })
    return this.state==='ready'&&this.session&&!this.session.closed?this.session:null
  }
  close(){ this.closing=true; clearTimeout(this.timer); this.session?.stop(); this.release() }

  // -------------------------------------------------------------- moving to a newer daemon

  /** Another daemon has it now. */
  gone(){ this.closing=true; clearTimeout(this.timer); this.session=undefined; this.state='waiting' }
  /** Takes it from [other], which has frozen it. Throws when it does not start here; the other one then goes on. */
  async adopt(commit:()=>Promise<string[]>){
    if(this.session)throw Error('Already here')
    clearTimeout(this.timer)
    const before=this.holder()
    this.takeOver()
    this.state='starting'; this.begun=Date.now(); this.statuses.clear(); this.refused=null; this.taken.clear()
    this.waiting=load(this.file('inbox.json'),z.array(waitingMessage),[])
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
    const {data}=frame
    if(frame.t==='evt'&&frame.name==='ui.status'&&data?.key==='refused'&&data.text)this.refused=say(data.text)
    else if(frame.t==='evt'&&frame.name==='ui.status'&&typeof data?.key==='string'&&data.text)this.statuses.add(data.key)
    else if(frame.t==='res'&&!frame.ok&&this.waiting.some(w=>w.frame===frame.id))this.keepWaiting(this.waiting.filter(w=>w.frame!==frame.id))
    else if(frame.t==='evt'&&frame.name==='agent'){
      const role=data?.type==='message_end'&&data.message?.role
      if(role==='user'){
        const text=contentText(data.message.content)
        const found=this.waiting.find(w=>!this.taken.has(w.frame)&&same(w,text))
        if(found)this.taken.add(found.frame)
      } else if(role==='assistant'){
        const text=contentText(data.message.content).trim()
        if(text){ this.last={text,at:data.message.timestamp??Date.now()}; this.host.changed() }
      } else if(role==='custom'&&data.message.customType===GAVE_UP)this.host.failed(contentText(data.message.content).split('\n')[0],this.session?.sessionFile)
      else if(data?.type==='agent_settled'){
        this.remember(this.session)
        if(this.taken.size)this.keepWaiting(this.waiting.filter(w=>!this.taken.has(w.frame)))
        this.taken.clear()
      }
    }
  }
  private keepWaiting(next:Waiting[]){ this.waiting=next; save(this.file('inbox.json'),next) }
  /** Messages the last process had not saved. What the chat file has is done; frames still queued here are not lost. */
  private async handOver(session:Session){
    if(!this.waiting.length)return
    const queued=new Set((session.frozen??[]).map(p=>{ try { return JSON.parse(p).id } catch { return '' } }))
    const saved=session.sessionFile?await ownerMessages(session.sessionFile,Math.min(...this.waiting.map(w=>w.at))-5000):[]
    const lost:Waiting[]=[]
    for(const w of this.waiting){
      const at=saved.findIndex(m=>same(w,m.text))
      if(at>=0)saved.splice(at,1); else lost.push(w)
    }
    const again=lost.filter(w=>!queued.has(w.frame)&&w.tries<HANDOVERS).map(w=>({...w,tries:w.tries+1}))
    this.keepWaiting(lost.filter(w=>queued.has(w.frame)).concat(again))
    for(const w of again)await session.request('chat.send',{...w.args,behavior:'followUp'}).catch(e=>console.warn('assistant: a message was refused,',say(e)))
  }
}
const contentText=(content:unknown)=>typeof content==='string'?content:Array.isArray(content)?content.map(c=>c?.type==='text'?c.text:'').join('\n'):''
const same=(w:Waiting,text:string)=>text.trim()===String(w.args.message).trim()
