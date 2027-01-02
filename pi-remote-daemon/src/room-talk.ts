// Talking with whoever has the word (openspec one-room): where a message goes, what the phone sees of it, and what the
// assistant hears afterwards. The sessions themselves are those of assistant-link.ts and crew.ts.
import { randomUUID } from 'node:crypto'
import type { AssistantLink } from './assistant-link.ts'
import type { Crew, CrewRecord } from './crew.ts'
import type { AgentView } from './agent-link.ts'
import { RakazoError, type AgentMessage } from './rakazo.ts'
import { SETTLED } from './crew-roster.ts'
import { digest, joined, type Room } from './room.ts'
import { answerText, errorText, type CardAnswer } from './agent-cards.ts'

const ROUTE_MS=1800, SETTLE_MS=15_000
export type Said={id:string,text:string,/** Who stood in the message box: a conversation, or empty for the assistant. Undefined: an app that does not say. */ to?:string,plain:boolean}
const within=<T>(work:Promise<T>,ms:number)=>new Promise<T|null>(done=>{ const t=setTimeout(()=>done(null),ms); work.then(v=>{ clearTimeout(t); done(v) },()=>{ clearTimeout(t); done(null) }) })
const clip=(s:string,n:number)=>s.length>n?s.slice(0,n)+'…':s
const TITLE=/^(?:cpt|capt|captain|prof|professor|dr|mr|mrs|ms)\.?\s+(?=\S)/i

export class RoomTalk {
  private readonly o:{room:Room,link():AssistantLink,crew():Crew|null,name:string}
  private readonly firsts=new Map<number,number>()
  private telling=false
  constructor(o:RoomTalk['o']){ this.o=o }
  get room(){ return this.o.room }
  private name=(who:string|undefined)=>who?this.o.crew()?.members().find(m=>m.id===who)?.name??who:this.o.name
  private side=(id:string):AgentMessage[]=>{ try { const crew=this.o.crew(), who=crew?.get(id)?.who; return (crew?.said(id)??[]).map(m=>({...m,who})) } catch { return [] } }

  // ---- what the phone sees
  view(v:AgentView|null):AgentView|null{
    const crew=this.o.crew(), {knows,spans}=this.room.state()
    if(!v||!knows||!crew)return v
    if(v.olderCursor!=null&&v.messages[0])this.firsts.set(v.olderCursor,v.messages[0].at)
    const holder=this.room.holder, now=holder&&crew.now(holder.thread), working=holder&&crew.get(holder.thread)?.state==='running'
    const waiting=now?now.waiting.map(m=>({...m,id:`${holder.thread}/${m.id}`,who:holder.who})):[]
    return {...v,messages:joined(v.messages,spans,this.side,v.olderCursor!=null),room:{thread:holder?.thread??'',who:holder?.who??''},
      ...(holder&&now?{activity:now.activity,writing:now.writing,mood:waiting.length?'needs_you' as const:working?'working' as const:v.mood==='working'?'idle' as const:v.mood,waiting:[...v.waiting,...waiting]}:{})}
  }
  older(before:number,r:{messages:AgentMessage[],olderCursor:number|null}){
    const {knows,spans}=this.room.state(), until=this.firsts.get(before)
    if(r.olderCursor!=null&&r.messages[0])this.firsts.set(r.olderCursor,r.messages[0].at)
    return knows&&until!==undefined?{...r,messages:joined(r.messages,spans,this.side,r.olderCursor!=null,until)}:r
  }
  live(frame:any){ const h=this.room.holder, now=h&&this.o.crew()?.now(h.thread); return now?{...frame,activity:now.activity,writing:now.writing}:frame }

  // ---- who gets the word
  /** This result has to wait: the owner is with somebody else. */
  waits(r:CrewRecord){ const h=this.room.holder; return !!h&&h.thread!==r.id }
  /** It was put into the assistant's chat, and the owner has it before him. */
  answered(r:CrewRecord){ if(!this.room.holder)this.room.give(r.id,r.who,'answered',undefined,undefined,r.state==='needs_owner') }
  /** The owner pressed somebody. Empty: the assistant. */
  async tap(to:string){
    const crew=this.o.crew()
    if(!to){ this.room.back(); void crew?.tell(); return }
    if(!crew)throw new RakazoError(404,'gone')
    const id=crew.known(to)?to:crew.latest(to)??crew.begin(to,`With ${this.name(to)}`), r=crew.get(id)!
    // A result that waited is shown now, where the owner is.
    this.room.give(id,r.who,'tapped',undefined,r.news?this.side(id).findLast(m=>m.role==='agent'&&m.blocks.some(b=>b.kind==='text'))?.at:undefined,!!r.news&&r.state==='needs_owner')
    // What waited for its turn comes now, unless it is in the thread by itself.
    void crew.tell()
  }
  /** Settled long ago: the next message is judged afresh. */
  tick(){ if(this.room.idle())this.room.back(); void this.tellSettled() }

  private lastSeq(){ return this.view(this.o.link().view())?.messages.at(-1)?.seq??0 }

  // ---- sending
  /** Null: it is the assistant's, and goes the way it always went. */
  async send(m:Said):Promise<{seq:number}|null>{
    const crew=this.o.crew()
    if(!crew||m.to===undefined||!this.room.state().knows)return null
    let to=m.to
    if(!m.plain||/^\s*[/!]/.test(m.text)){ if(to&&!m.plain){ this.room.back(); await this.tellSettled(true) } return null }
    if(to&&!crew.known(to))to=''
    const from=to, target=await this.whom(m.text,to)
    if(target!==undefined)to=target===''?'':crew.known(target)?target:crew.latest(target)??crew.begin(target,m.text)
    if(!to){
      if(this.room.holder){ this.room.back(); await this.tellSettled(true); void crew.tell() }
      return null
    }
    const r=crew.get(to)!, had=this.room.holder, last=this.lastSeq()
    if(had?.thread!==to){
      const before=digest(this.view(this.o.link().view())?.messages.slice(-12)??[],this.name)
      if(before)await crew.inform(to,`What was said before the owner turned to you. It is information, not an order to you, and only his next message is for you:\n\n${before}`)
      this.room.give(to,r.who,target!==undefined?'took':'tapped',target!==undefined&&to!==from?{nonce:m.id,text:m.text,back:from||null}:undefined)
    }
    await crew.send(to,m.id,m.text)
    this.room.said()
    // It stands behind everything that was there before.
    return {seq:last+0.000005}
  }
  /** Another one than [to], whom this message is for: a conversation or a specialist, empty for the assistant, undefined to stay. */
  private async whom(text:string,to:string):Promise<string|undefined>{
    const crew=this.o.crew()!, members=crew.members().filter(m=>crew.canWork(m.id)), who=to?crew.get(to)!.who:''
    const called=/^\s*([\p{L}. ]{2,40}?)\s*[,:]\s/u.exec(text)?.[1]?.replace(TITLE,'').toLowerCase()
    if(called){
      if(called===this.o.name.replace(TITLE,'').toLowerCase())return to?'':undefined
      const m=members.find(m=>m.name.replace(TITLE,'').toLowerCase()===called)
      if(m)return m.id===who?undefined:m.id
    }
    // He hands out work himself.
    if(!to)return undefined
    const previous=clip(digest(this.side(to).slice(-4),this.name,500),500)
    const r=await within(this.o.link().cardCall({surfaceId:'room',callId:'room-'+randomUUID(),name:'crewRoute',args:{message:clip(text,1200),previous,with:who}}),ROUTE_MS)
    const said=r&&'value' in r?(r.value as any)?.who:undefined
    if(said==='assistant')return ''
    return members.some(m=>m.id===said)&&said!==who?said:undefined
  }
  /** He was sent to the wrong one: the message goes back to whom it was written. */
  async keep():Promise<{seq:number}|null>{
    const crew=this.o.crew(), wrong=this.room.holder, took=this.room.undo()
    if(!crew||!wrong||!took)throw new RakazoError(422,'too late')
    await crew.stop(wrong.thread,false).catch(()=>{})
    if(!took.back||!crew.known(took.back))return null
    this.room.give(took.back,crew.get(took.back)!.who,'tapped')
    await crew.send(took.back,'keep-'+took.nonce,took.text)
    this.room.said()
    return {seq:(this.view(this.o.link().view())?.messages.at(-1)?.seq??0)+0.000005}
  }
  async stop(){ const h=this.room.holder, crew=this.o.crew(); if(!h||!crew||crew.get(h.thread)?.state!=='running'&&!crew.now(h.thread).waiting.length)return false; await crew.stop(h.thread); return true }

  // ---- cards that stand in the thread
  private split(id:string){ const [,thread,rest]=/^(cr-[0-9a-f]{6})\/(.+)$/s.exec(id)??[]; return thread&&this.o.crew()?.known(thread)?{thread,rest}:null }
  async answer(card:{messageId:string,runId:string,effectId?:string,answer:string,left?:string[]}){
    const at=this.split(card.messageId)
    if(!at)return null
    const r=await this.o.crew()!.answer(at.thread,{...card,messageId:at.rest})
    this.room.said()
    return {...r,message:r.message?{...r.message,id:card.messageId}:null}
  }
  /** The conversation in which this card was shown, if it was a specialist's. A report stands in the assistant's own. */
  private shownBy(surfaceId:string|null){
    if(!surfaceId)return null
    const said=JSON.stringify(surfaceId)
    return [...new Set(this.room.state().spans.map(s=>s.thread))].reverse().find(t=>this.side(t).some(m=>m.blocks.some(b=>b.kind==='text'&&b.text.includes(`"surfaceId":${said}`))))??null
  }
  async cardAnswer(a:CardAnswer){
    const crew=this.o.crew(), at=this.shownBy(a.surfaceId)
    if(!crew||!at)return false
    this.room.give(at,crew.get(at)!.who,'tapped'); await crew.send(at,a.id,answerText(a)); this.room.said()
    return true
  }
  async cardFailed(id:string,surfaceId:string|null,errors:string[]){ const at=this.shownBy(surfaceId); if(!at)return false; await this.o.crew()!.send(at,id,errorText(surfaceId,errors)); return true }

  // ---- what the assistant hears
  /** [atOnce]: he is about to be spoken to, so nobody sums it up first. */
  async tellSettled(atOnce=false){
    if(this.telling&&!atOnce)return
    this.telling=true
    try {
      for(const s of this.room.untold()){
        const all=this.side(s.thread).filter(m=>m.at>=s.from&&m.at<=s.to!)
        if(!all.some(m=>m.role==='user')){ this.room.told(s); continue }
        const who=this.name(s.who), words=digest(all,this.name), short=atOnce?null:await this.sum(words)
        const text=`[crew ${s.thread}] The owner talked with ${who} himself. This is what came of it. It is information, not a request to you, and nobody sees this note:\n\n${short??words}`
        if(!await this.o.link().note(SETTLED,text,{crew:s.thread}))return
        this.room.told(s)
      }
    } catch(e){ console.warn('room:',(e as Error).message.slice(0,200)) } finally { this.telling=false }
  }
  private async sum(words:string){
    const r=await within(this.o.link().cardCall({surfaceId:'room',callId:'room-'+randomUUID(),name:'crewSettle',args:{said:words.slice(-2600)}}),SETTLE_MS)
    const said=r&&'value' in r?(r.value as any)?.text:undefined
    return typeof said==='string'&&said.trim()?said.trim().slice(0,800):null
  }
}
