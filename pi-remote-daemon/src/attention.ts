// Which chats need the owner (openspec chat-attention D1 to D5).
//
// A question belongs to a live process and stays in memory. What a finished turn left behind goes to one
// JSON file in the agent directory, which an older daemon still draining sessions may write as well.
import { QuietRun, startsRoutine } from './quiet-run.ts'
import { randomUUID } from 'node:crypto'
import { createReadStream, mkdirSync, readFileSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { createInterface } from 'node:readline'
import { z } from 'zod'
import { locked } from './library-state.ts'

export type FinishedKind='answer'|'failed'|'done'
export type Asking={title:string,at:number}
/** Something a Pi package waits for, such as a release the owner has to check (openspec add-sign-off-card D3). */
export type Hold={count:number|null,text:string}
export type AttentionItem={id:string,kind:'question'|FinishedKind,at:number,name:string|null,text:string,workspaceId:string,sessionFile:string,hold?:Hold,
  /** There is nothing for him to do, so it is listed and no more (openspec coding-updates-in-coding D5). */ quiet?:true}

/** A goal run or a follow-up starts the next turn at once, so a turn is only finished after this long. */
export const SETTLE_MS=2000
const MAX_ITEMS=200
const MAX_TEXT=240

const SESSION_FILE=/_([A-Za-z0-9-]{8,128})\.jsonl$/
/** The chat's ID, from its file name: the key archives and pins use too. */
export const chatId=(file:string|null|undefined)=>file?SESSION_FILE.exec(file)?.[1]:undefined

const clip=(s:unknown)=>{const t=String(s??'').replace(/\s+/g,' ').trim();return t.length>MAX_TEXT?t.slice(0,MAX_TEXT-1)+'…':t}

/** Offers, not questions: the buttons of a progress report. */
const OFFERS=new Set(['progress.proceed','chat.archive'])
const FENCE=/^[ \t]*(`{3,})([^\n`]*)\n([\s\S]*?)(?:^[ \t]*\1`*[ \t]*$|$(?![\s\S]))/gm

/** Whether a reply ends by asking the owner something, and a line of plain text for a notification (D2). */
export function judgeReply(text:string):{kind:'answer'|'done',text:string}{
  let card=false,question=''
  const prose=text.replace(FENCE,(_all,_ticks,info:string,body:string)=>{
    const kind=info.trim().split(/\s/)[0]
    if(kind==='pi-ui'){
      try {
        const block=JSON.parse(body)
        if(['choice','brief'].includes(block?.type))card=true
        if(block?.type==='choice'&&typeof block.title==='string')question=block.title
      } catch {}
    } else if(kind==='a2ui'){
      for(const m of body.matchAll(/"event"\s*:\s*\{\s*"name"\s*:\s*"([^"]+)"/g))if(!OFFERS.has(m[1]))card=true
    }
    return '\n'
  }).replace(/<!--[\s\S]*?(?:-->|$)/g,'').split('\n').map(l=>l.replace(/^\s*(?:#{1,6}|>|[-*+]|\d+\.)\s+/,'').replace(/[*_`]+/g,'').trim()).filter(Boolean)
  const last=prose.at(-1)??''
  const asks=/[?？]["'”’)\]]*$/.test(last)
  return {kind:card||asks?'answer':'done',text:clip(asks?last:question||prose[0])}
}

/** Follows one host's frames. Never looks at streaming deltas or at history. */
export class AttentionTracker {
  private readonly asks=new Map<string,Asking&{line:string}>()
  private last:{text:string,stop?:string,error?:string}|undefined
  private timer:NodeJS.Timeout|undefined
  private report:(()=>void)|undefined
  private readonly holds=new Map<string,Hold>()
  private busy=false
  private readonly settleMs:number
  private readonly out:{changed():void,started():void,finished(kind:FinishedKind,text:string):void,held?():void}
  /** For the assistant: a routine that found nothing new gives no notice and leaves an earlier one alone. */
  private readonly quietly:boolean
  private routine:QuietRun|null=null
  /** What to do once the first message shows what kind of run began. */
  private begun:((quietly:boolean)=>void)|undefined
  constructor(out:AttentionTracker['out'],settleMs=SETTLE_MS,quietly=false){ this.out=out; this.settleMs=settleMs; this.quietly=quietly }

  /** The oldest question still waiting. */
  get asking():Asking|null {
    const first=this.asks.values().next().value
    return first?{title:first.title,at:first.at}:null
  }
  /** What a package waits for, the latest first. */
  get hold():Hold|null { return [...this.holds.values()].at(-1)??null }
  /** What still waits, with the frame that asked. */
  open(){ return [...this.asks].map(([id,a])=>({id,at:a.at,frame:JSON.parse(a.line||'{}')})) }
  /** The frames that asked what still waits, for a client that attached after they were sent. */
  waiting(){ return [...this.asks.values()].map(a=>a.line) }

  private ask(id:string,title:unknown,line:string){
    const known=this.asks.get(id)
    if(known){known.line=line;return} // An overlay drawn again: keep its latest picture.
    this.asks.set(id,{title:clip(title),at:Date.now(),line})
    this.out.changed()
  }
  private withdraw(id:string){ if(this.asks.delete(id))this.out.changed() }

  /** A frame from the host, and the line it came in. */
  host(frame:{t?:string,id?:string,method?:string,params?:any,name?:string,data?:any},line=''){
    const {data}=frame
    if(frame.t==='req'){
      if(typeof frame.id==='string'&&/^ui\.(select|confirm|input|editor)$/.test(frame.method??''))this.ask(frame.id,frame.params?.title,line)
      return
    }
    if(frame.t!=='evt')return
    if(frame.name==='ui.cancel'&&typeof data?.id==='string')this.withdraw(data.id)
    else if(frame.name==='ui.surface'&&typeof data?.surfaceId==='string'){
      // `blocked`: Pi marks an overlay that holds the turn until the owner deals with it.
      if(data.blocked&&!data.hidden)this.ask('surface:'+data.surfaceId,typeof data.blocked==='string'?data.blocked:'',line)
      else this.withdraw('surface:'+data.surfaceId)
    }
    else if(frame.name==='ui.close'&&typeof data?.surfaceId==='string')this.withdraw('surface:'+data.surfaceId)
    else if(frame.name==='ui.reset'){ if(this.asks.size){this.asks.clear();this.out.changed()} }
    else if(frame.name==='attention.hold'&&typeof data?.id==='string'){
      this.holds.delete(data.id)
      this.holds.set(data.id,{count:Number.isInteger(data.count)?data.count:null,text:clip(data.text)})
      // The card itself comes at the end of the turn, and so does the reminder.
      if(!this.busy)this.out.held?.()
    }
    else if(frame.name==='attention.release'&&typeof data?.id==='string'){ this.holds.delete(data.id); this.out.held?.() }
    else if(frame.name==='agent')this.agent(data)
  }
  /** A command from the client. */
  client(frame:{cmd?:string,args?:any}){
    if(frame.cmd==='ui.respond'&&typeof frame.args?.id==='string')this.withdraw(frame.args.id)
  }
  private agent(data:any){
    if(data?.type==='agent_start'){
      clearTimeout(this.timer)
      const before=this.report
      this.report=undefined
      this.last=undefined
      this.busy=true
      this.routine=null
      // The answer before it still counts when a routine follows.
      this.begun=routine=>{ this.begun=undefined; if(routine)before?.(); else this.out.started() }
      if(!this.quietly)this.begun(false)
      return
    }
    if(this.quietly&&data?.type==='message_end'&&data.message){
      const m=data.message
      if(startsRoutine(m))this.routine=new QuietRun()
      else if(m.role==='user'||m.role==='custom')this.routine=null
      else this.routine?.take(m)
      this.begun?.(!!this.routine)
    }
    if(data?.type==='message_end'&&data.message?.role==='assistant'){
      const {content,stopReason,errorMessage}=data.message
      const text=Array.isArray(content)?content.filter((b:any)=>b?.type==='text'&&typeof b.text==='string').map((b:any)=>b.text).join('\n')
        :typeof content==='string'?content:''
      this.last={text,stop:stopReason,error:errorMessage}
    } else if(data?.type==='agent_settled'){
      const last=this.last
      this.last=undefined
      this.busy=false
      this.begun?.(false)
      if(this.routine?.quiet)return
      if(!last||last.stop==='aborted'){ if(this.holds.size)this.out.held?.(); return }
      clearTimeout(this.timer)
      this.report=()=>{
        this.report=undefined
        if(last.stop==='error')return this.out.finished('failed',clip(last.error))
        const {kind,text}=judgeReply(last.text)
        this.out.finished(kind,text)
      }
      this.timer=setTimeout(()=>this.report?.(),this.settleMs)
    }
  }
  /** The process is ending: no further turn can follow, so a finished one is reported now. */
  dispose(){ clearTimeout(this.timer); this.report?.(); this.asks.clear() }
}

const itemSchema=z.object({id:z.string(),kind:z.enum(['answer','failed','done']),at:z.number(),name:z.string().nullable(),
  text:z.string(),workspaceId:z.string(),sessionFile:z.string(),
  // Not a kind of its own: an older daemon drops a field it doesn't know, but would reject the whole file for a kind.
  hold:z.object({count:z.number().int().nullable(),text:z.string()}).optional(),quiet:z.literal(true).optional()})
const stateSchema=z.object({v:z.literal(1),items:z.array(itemSchema)})
type Stored=z.infer<typeof itemSchema>
export const attentionFile=(agentDir:string)=>join(agentDir,'studio-attention.json')

/** A record that cannot be read counts as empty: it only holds reminders (D3). */
export function readAttention(agentDir:string):Stored[]{
  try { return stateSchema.parse(JSON.parse(readFileSync(attentionFile(agentDir),'utf8'))).items } catch { return [] }
}
/** Changes with every write, so a change by another daemon is noticed without reading the file. */
export function attentionStamp(agentDir:string){
  try { const s=statSync(attentionFile(agentDir)); return s.mtimeMs+':'+s.ino } catch { return '' }
}
function change(agentDir:string,work:(items:Stored[])=>Stored[]){
  mkdirSync(agentDir,{recursive:true,mode:0o700})
  const file=attentionFile(agentDir)
  locked(file,()=>{
    const before=readAttention(agentDir), after=work(before)
    if(after===before)return
    const temp=file+'.'+randomUUID()
    try {
      writeFileSync(temp,JSON.stringify({v:1,items:after}),{flag:'wx',mode:0o600})
      renameSync(temp,file)
    } catch(error){ rmSync(temp,{force:true}); throw error }
  })
}
export function putAttention(agentDir:string,item:Stored){
  change(agentDir,items=>[item,...items.filter(i=>i.id!==item.id)].sort((a,b)=>b.at-a.at).slice(0,MAX_ITEMS))
}
/** Clears what was recorded up to [until], so a reply that came after the owner looked is kept (D5). */
export function clearAttention(agentDir:string,id:string,until=Infinity){
  change(agentDir,items=>{
    const item=items.find(i=>i.id===id&&i.at<=until)
    if(!item)return items
    if(!item.hold)return items.filter(i=>i!==item)
    // Seen, but not settled. It stays the same occurrence, so the phone doesn't notify again.
    return isHeld(item)?items:items.map(i=>i===item?held(item,item.hold!):i)
  })
}
const isHeld=(i:Stored)=>i.kind==='answer'&&i.text===i.hold?.text
const held=({quiet:_,...i}:Stored,hold:Hold):Stored=>({...i,kind:'answer',text:hold.text,hold})
/** What a finished turn leaves behind while a package waits: a failure is shown first, anything else is the wait itself. */
export const withHold=(item:Stored,hold:Hold|null):Stored=>!hold?item:item.kind==='failed'?{...item,hold}:held(item,hold)
/** Sets, changes or ends the wait of a chat outside a turn. [fresh] is the entry of a chat that had none. */
export function holdAttention(agentDir:string,fresh:Stored,hold:Hold|null){
  change(agentDir,items=>{
    const item=items.find(i=>i.id===fresh.id)
    if(!item)return hold?[held(fresh,hold),...items].slice(0,MAX_ITEMS):items
    if(!hold){
      if(!item.hold)return items
      if(isHeld(item))return items.filter(i=>i!==item)
      const {hold:_,...rest}=item
      return items.map(i=>i===item?rest:i)
    }
    if(item.hold?.count===hold.count&&item.hold.text===hold.text)return items
    return items.map(i=>i===item?(item.kind==='failed'?{...item,hold}:held(item,hold)):i)
  })
}

/** What to call a chat with no name: its first message, as the app does. Reads only the start of the file. */
export async function firstMessage(file:string):Promise<string|null>{
  const input=createReadStream(file,{end:1024*1024,encoding:'utf8'})
  const lines=createInterface({input,crlfDelay:Infinity})
  try {
    for await(const line of lines){
      if(!line.includes('"role":"user"'))continue
      const content=JSON.parse(line).message?.content
      const text=typeof content==='string'?content:(content??[]).find((c:any)=>c?.type==='text')?.text
      if(text)return clip(text)
    }
  } catch {} finally { lines.close(); input.destroy() }
  return null
}

const names=new Map<string,{stamp:string,name:string|null}>()
/** The name saved in a chat's file: the last one given counts. Read again only when the file has changed. */
export async function savedName(file:string):Promise<string|null>{
  let stamp:string
  try { const s=statSync(file); stamp=s.mtimeMs+':'+s.size } catch { return null }
  const known=names.get(file)
  if(known?.stamp===stamp)return known.name
  let name:string|null=null
  const input=createReadStream(file,{encoding:'utf8'})
  const lines=createInterface({input,crlfDelay:Infinity})
  try {
    for await(const line of lines){
      if(!line.includes('"type":"session_info"'))continue
      try { const entry=JSON.parse(line); if(entry.type==='session_info')name=String(entry.name??'').trim()||null } catch {}
    }
  } catch { return known?.name??null } finally { lines.close(); input.destroy() }
  if(names.size>=500)names.clear()
  names.set(file,{stamp,name})
  return name
}
