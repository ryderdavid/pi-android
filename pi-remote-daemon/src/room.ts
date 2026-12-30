// One conversation with whoever has the word (openspec one-room). Every specialist keeps a session of its own; this knows
// who the owner is talking with, and which of what was said elsewhere belongs into the assistant's thread, and where.
import { mkdirSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { z } from 'zod'
import { load, save } from './assistant.ts'
import { locked } from './library-state.ts'
import type { AgentMessage } from './rakazo.ts'

export const WHY=['answered','took','tapped'] as const
export type Why=typeof WHY[number]
const span=z.object({thread:z.string(),who:z.string(),from:z.number(),to:z.number().nullable(),/** What was said there from here on is shown at the beginning: a result that waited. */ since:z.number().optional(),why:z.enum(WHY),/** What came is a question. */ asks:z.boolean().optional(),
  /** The message that brought it here and whom it was written to, while it can be taken back. */
  /** The assistant knows what came of it. */
  told:z.boolean().optional(),
  took:z.object({nonce:z.string(),text:z.string(),back:z.string().nullable()}).optional()})
export type Span=z.infer<typeof span>
const shape=z.object({knows:z.boolean().default(false),spans:z.array(span).default([]),/** When the owner or the one with the word last said something. */ at:z.number().default(0),corrected:z.number().default(0)})
type State=z.infer<typeof shape>
const KEEP=300
/** After this long without a word the assistant has it again. */
export const IDLE_MS=30*60_000

export class Room {
  private readonly file:string
  private readonly now:()=>number
  private readonly changed:()=>void
  constructor(dir:string,changed:()=>void,now=Date.now){ this.file=join(dir,'assistant','room.json'); this.changed=changed; this.now=now }
  state():State{ return load(this.file,shape as z.ZodType<State>,shape.parse({})) }
  private put(to:(s:State)=>State|null){
    let did=false
    mkdirSync(dirname(this.file),{recursive:true,mode:0o700})
    locked(this.file,()=>{ const next=to(this.state()); if(next){ save(this.file,{...next,spans:next.spans.slice(-KEEP)}); did=true } })
    if(did)this.changed()
  }
  /** The app that is there says whether it can show this. Without it the assistant has the word. */
  knows(yes:boolean){ const s=this.state(); if(s.knows!==yes)this.put(s=>({...s,knows:yes,spans:yes?s.spans:this.closed(s.spans)})) }
  /** The conversation that has the word. Null: the assistant. */
  get holder():(Span)|null{ const s=this.state(), last=s.spans.at(-1); return s.knows&&last&&last.to===null?last:null }
  private closed(spans:Span[]){ const at=this.now(); return spans.map(x=>x.to===null?{...x,to:at}:x) }
  give(thread:string,who:string,why:Why,took?:Span['took'],since?:number,asks=false){
    this.put(s=>{
      if(!s.knows)return null
      const last=s.spans.at(-1), at=this.now()
      if(last?.to===null&&last.thread===thread)return {...s,at}
      return {...s,at,spans:[...this.closed(s.spans),{thread,who,from:at,to:null,why,...(took?{took}:{}),...(since?{since}:{}),...(asks?{asks}:{})}]}
    })
  }
  /** The assistant has it again. */
  back(){ this.put(s=>s.spans.at(-1)?.to===null?{...s,at:this.now(),spans:this.closed(s.spans)}:null) }
  said(){ this.put(s=>({...s,at:this.now(),spans:s.spans.map(({took,...x},i)=>i===s.spans.length-1&&took&&this.now()-x.from>1000?x:{...x,...(took?{took}:{})})})) }
  /** Those that are over and that the assistant has not heard of. */
  untold(){ return this.state().spans.filter(s=>s.to!==null&&!s.told) }
  told(done:Span){ this.put(s=>({...s,spans:s.spans.map(x=>x.thread===done.thread&&x.from===done.from?{...x,told:true}:x)})) }
  idle(){ const s=this.state(); return this.holder!==null&&this.now()-s.at>IDLE_MS }
  /** Takes the last change back: what was said in it does not belong to the thread. */
  undo():NonNullable<Span['took']>|null{
    const took=this.holder?.took
    if(took)this.put(s=>({...s,corrected:s.corrected+1,spans:s.spans.slice(0,-1)}))
    return took??null
  }
}

/**
 * [main] with what was said elsewhere, by time. [side] gives the messages of a conversation. Only spans from the first of
 * [main] on, or from the beginning if there is no [more], and before [until], where the next page begins.
 */
export function joined(main:AgentMessage[],spans:Span[],side:(thread:string)=>AgentMessage[],more:boolean,until=Infinity):AgentMessage[]{
  const first=more?main[0]?.at??Infinity:0, extra:AgentMessage[]=[], above:AgentMessage[]=[]
  for(const s of spans){
    const said=side(s.thread).filter(m=>m.at>=(s.since??s.from)&&(s.to===null||m.at<=s.to))
    if(!said.length&&s.to!==null&&s.why!=='took')continue
    // The result itself stands in [main]. The line says from whom it is, so it stands above it, on the same page (openspec mocks-are-specs D9).
    const report=s.why==='answered'?main.findLast(m=>m.at<=s.from&&m.blocks.some(b=>b.kind==='crew'&&b.report&&b.id===s.thread)):undefined
    const why=s.asks?'asks' as const:s.since!==undefined?'answered' as const:s.why
    const mark:AgentMessage={id:`turn:${s.from}`,seq:0,role:'agent',at:s.from,blocks:[{kind:'turn',who:s.who,thread:s.thread,why,...(s.to===null&&s.took?{keep:s.took.back??''}:{})}]}
    const all=said.map(m=>({...m,id:`${s.thread}/${m.id}`,who:s.who,at:Math.max(m.at,s.from)}))
    // A message that went to somebody else stands first, and below it who took it.
    if(report){ above.push({...mark,at:report.at,seq:report.seq-0.3}); extra.push(...all) }
    else if(s.why==='took'&&all[0]?.role==='user')extra.push(all[0],{...mark,at:all[0].at},...all.slice(1)); else extra.push(mark,...all)
    if(s.to!==null&&spans.at(-1)===s)extra.push({id:`turn:${s.to}`,seq:0,role:'agent',at:s.to,blocks:[{kind:'turn',who:'',thread:'',why:'back'}]})
  }
  const own=[...main].sort((a,b)=>a.seq-b.seq), after=new Map<number,number>()
  const placed=extra.filter(m=>m.at>=first&&m.at<until).map((m,i)=>({m,i})).sort((a,b)=>a.m.at-b.m.at||a.i-b.i).map(({m})=>{
    let base=own.length?Math.floor(own[0].seq)-1:0
    for(const o of own)if(o.at<=m.at)base=Math.max(base,Math.floor(o.seq))
    const n=(after.get(base)??0)+1; after.set(base,n)
    return {...m,seq:base+0.6+n*0.00001}
  })
  return [...main,...above,...placed].sort((a,b)=>a.seq-b.seq)
}

/** What was said last, for whoever gets the word next. Not the owner's words to him, and never an instruction. */
export function digest(messages:AgentMessage[],name:(who:string|undefined)=>string,room=2000):string{
  const lines:string[]=[]
  for(const m of messages.toReversed()){
    const text=m.blocks.flatMap(b=>b.kind==='text'?[b.text.replace(/^```(?:a2ui|pi-ui)[\s\S]*?^```[ \t]*$/gm,'[a card]').trim()]:[]).join('\n').trim()
    if(!text)continue
    // A result that came back stands in the assistant's chat, and is not his.
    const from=m.who??m.blocks.flatMap(b=>b.kind==='crew'&&b.report?[b.who]:[])[0]
    const line=`${m.role==='user'?'Owner':name(from)}: ${text.length>700?text.slice(0,700)+'…':text}`
    if((room-=line.length)<0)break
    lines.unshift(line)
  }
  return lines.join('\n\n')
}
