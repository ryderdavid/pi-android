// One side conversation as the phone sees it (openspec assistant-crew D7): the same view as the assistant's own chat, so
// that the same parts draw it. While its process runs the process is asked, else the file is read.
import { allOver, begun, callEnded, yesTo } from './request-card.ts'
import { randomUUID } from 'node:crypto'
import { existsSync, readFileSync } from 'node:fs'
import { RakazoError, type AgentBlock, type AgentMessage } from './rakazo.ts'
import type { AgentView } from './agent-link.ts'
import { doing, readDialog, readEntries } from './assistant-link.ts'
import { foundIn } from './found-pictures.ts'
import { contentText } from './assistant.ts'
import type { CrewMember, CrewRecord } from './crew.ts'
import type { Session } from './session.ts'

const PAGE=150, PAGE_CHARS=2_000_000
type Card={id:string,after:number,at:number,block:AgentBlock}

export class CrewView {
  private readonly id:string
  private readonly o:{record():CrewRecord|undefined,member():CrewMember|null,session():Session|undefined,captain:string,heard?():void}
  private readonly out=new Set<(frame:object)=>void>()
  private messages:AgentMessage[]=[]
  private first=0
  /** The number that the next entry gets. */
  end=0
  private cards:Card[]=[]
  private writing=''
  private stopping=false
  private timer:NodeJS.Timeout|undefined
  private reading:Promise<void>|null=null
  /** All that was read of it so far, for the shared thread (openspec one-room D9). */
  private readonly kept=new Map<string,AgentMessage>()
  private whole=false
  all():AgentMessage[]{
    if(!this.whole){ this.whole=true; for(const m of this.shown({entries:this.entries(),first:0}))if(!this.kept.has(m.id))this.kept.set(m.id,m) }
    // Also those that were answered: what he agreed to stays in sight.
    this.open()
    return [...[...this.kept.values()].filter(m=>!m.blocks.some(b=>b.kind==='brief')),...this.cards.map(this.message)].sort((a,b)=>a.seq-b.seq)
  }
  get live(){ return this.writing }
  waiting(){ return this.open().map(this.message) }
  private again=false
  activity:string|null=null
  /** The last thing it said, whole, and why it failed. */
  last=''
  error=''
  constructor(id:string,o:CrewView['o']){ this.id=id; this.o=o }

  watch(out:(frame:object)=>void){ this.out.add(out); return ()=>{ this.out.delete(out) } }
  close(){ clearTimeout(this.timer) }
  ended(){ this.activity=null; this.writing=''; for(const decide of [...this.own.values()])decide(null); this.cards=this.cards.filter(c=>c.id.startsWith('studio-')); this.refresh() }

  private entries():unknown[]{
    const file=this.o.record()?.file
    if(!file||!existsSync(file))return []
    // The first line is the header. A side conversation has no branches.
    return readFileSync(file,'utf8').split('\n').slice(1).flatMap(l=>{ try { return l?[JSON.parse(l)]:[] } catch { return [] } })
  }
  private async page(before?:number){
    const session=this.o.session()
    if(session&&before===undefined){
      const r=await session.request('session.entries',{branchOnly:true,limit:PAGE,maxChars:PAGE_CHARS},30_000)
      const first=r.totalCount-r.entries.length
      return {entries:r.entries,first,end:r.totalCount as number}
    }
    const all=this.entries(), end=before??all.length, first=Math.max(0,end-PAGE)
    return {entries:all.slice(first,end),first,end}
  }
  private shown=(p:{entries:unknown[],first:number})=>readEntries(p.entries as any,p.first,undefined,undefined,foundIn(this.o.record()?.file))
  /** Reads the newest page. Calls that arrive meanwhile share a second read after it. */
  read():Promise<void>{
    if(this.reading){ this.again=true; return this.reading }
    const work=(async()=>{ do { this.again=false; const p=await this.page(); this.messages=this.shown(p); this.first=p.first; this.end=p.end; for(const m of this.messages)this.kept.set(m.id,m) } while(this.again); this.o.heard?.() })()
    this.reading=work
    const over=()=>{ this.reading=null }
    work.then(over,over)
    return work
  }
  private refresh(){ void this.read().catch(()=>{}).then(()=>this.publish()) }
  publish(){ if(this.out.size){ const v=this.made(); for(const out of this.out)out(v) } }
  private speak(){ this.timer??=setTimeout(()=>{ this.timer=undefined; for(const out of this.out)out({kind:'live',activity:this.activity,writing:this.writing}) },50) }

  frame(f:any){
    const {data}=f
    if(f.t==='evt'&&f.name==='agent')queueMicrotask(()=>this.o.heard?.())
    if(f.t==='req'||f.name==='ui.cancel'||f.name==='session.bound')return this.refresh()
    if(f.t!=='evt'||f.name!=='agent')return
    switch(data?.type){
      case 'agent_start': this.writing=''; this.activity=null; this.error=''; this.publish(); break
      case 'message_start': if(data.message?.role==='assistant')this.writing=''; break
      case 'message_update': { const u=data.assistantMessageEvent; if(u?.type==='text_delta'&&typeof u.delta==='string'){ this.writing=(this.writing+u.delta).slice(0,100_000); this.speak() } break }
      case 'message_end': {
        const m=data.message
        if(m?.role==='assistant'){ this.last=contentText(m.content).trim()||this.last; if(m.stopReason==='error')this.error=String(m.errorMessage??'').slice(0,300) }
        void this.read().then(()=>{ if(m?.role==='assistant')this.writing=''; this.publish() },()=>{})
        break
      }
      case 'tool_execution_start': this.activity=doing(String(data.toolName)); this.speak(); break
      case 'tool_execution_end': this.change(b=>callEnded(b,data.toolCallId,data.isError===true)); this.activity=null; this.speak(); break
      case 'agent_settled': this.change(allOver); this.writing=''; this.activity=null; this.stopping=false; this.refresh()
    }
  }

  /** Questions of the daemon itself in this conversation (openspec crew-acts). */
  private readonly own=new Map<string,(answer:'allow'|'deny'|null)=>void>()
  get asking(){ return this.own.size>0 }
  /** Asks the owner here. Null when nobody answers in time, or when the work is stopped. */
  async ask(block:Extract<AgentBlock,{kind:'approval'}>,signal:AbortSignal,patienceMs=30*60_000):Promise<'allow'|'deny'|null>{
    // It stands after what led to it.
    await this.read().catch(()=>{})
    if(signal.aborted)return null
    const id='studio-'+randomUUID(), card:Card={id,after:this.end-1,at:Date.now(),block:{...block,runId:id,effectId:id}}
    return new Promise(done=>{
      const decide=(answer:'allow'|'deny'|null)=>{
        if(!this.own.delete(id))return
        clearTimeout(timer); signal.removeEventListener('abort',stop)
        card.block={...card.block,state:answer==='allow'?'approved':answer==='deny'?'denied':'expired'} as AgentBlock
        this.publish(); this.o.heard?.(); done(answer)
      }
      const stop=()=>decide(null), timer=setTimeout(stop,patienceMs)
      signal.addEventListener('abort',stop,{once:true})
      this.cards.push(card); this.own.set(id,decide); this.publish(); this.o.heard?.()
    })
  }
  /** Its questions that wait. One that is gone without an answer ran out. */
  private open():Card[]{
    const asked=this.o.session()?.attention.open()??[]
    const now=asked.flatMap(a=>{
      const block=readDialog(a.id,a.frame)
      if(!block)return []
      let card=this.cards.find(c=>c.id===a.id)
      if(!card)this.cards.push(card={id:a.id,after:this.end-1,at:a.at,block})
      return [card]
    })
    now.push(...this.cards.filter(c=>this.own.has(c.id)))
    for(const c of this.cards)if(!now.includes(c)&&'state' in c.block&&c.block.state==='pending')c.block={...c.block,state:'expired'} as AgentBlock
    return now
  }
  private message=(c:Card):AgentMessage=>({id:'ask:'+c.id,seq:c.after+0.3,role:'agent',at:c.at,runId:c.id,blocks:[c.block]})
  private with(messages:AgentMessage[]){ return [...messages,...this.cards.filter(c=>c.after>=this.first-1).map(this.message)].sort((a,b)=>a.seq-b.seq) }
  private change(next:(b:AgentBlock)=>AgentBlock){ for(const c of this.cards)c.block=next(c.block) }
  async answer(card:{messageId:string,runId:string,effectId?:string,answer:string,left?:string[]}){
    const session=this.o.session(), found=this.open().find(c=>'ask:'+c.id===card.messageId&&c.id===card.runId), b=found?.block
    let accepted=false
    const give=async(value:unknown,state:string,answer?:string)=>{
      const before=found!.block
      // Before the answer goes: the call may end sooner than the answer to this does.
      if(state==='approved')found!.block=begun(before,card.left)
      const {matched}=await session!.request('ui.respond',{id:found!.id,value}).catch(e=>{ found!.block=before; throw e })
      if(matched!==true)found!.block=before
      if(matched===true)found!.block={...found!.block,state,...(answer?{answer}:{})} as AgentBlock
      session!.attention.client({cmd:'ui.respond',args:{id:found!.id}})
      return matched===true
    }
    const decide=found&&this.own.get(found.id)
    if(decide&&b?.kind==='approval'){ if(card.effectId===found!.id&&(card.answer==='allow'||card.answer==='deny')){ decide(card.answer); accepted=true } }
    else if(session&&b?.kind==='approval'&&card.effectId===found!.id&&['allow','deny','always'].includes(card.answer)){ const always=card.answer==='always', value=card.answer==='deny'?false:yesTo(b,card.left,always); accepted=value!==null&&await give(value,value?'approved':'denied'); if(accepted&&always)found!.block={...found!.block,always:true} as AgentBlock }
    else if(session&&b?.kind==='question'&&!card.effectId&&(!b.options.length||b.options.some(o=>o.id===card.answer)))accepted=await give(card.answer,'answered',card.answer)
    this.publish()
    const now=this.cards.find(c=>'ask:'+c.id===card.messageId)
    return {accepted,message:now?this.message(now):null}
  }

  async view():Promise<AgentView>{ await this.read(); return this.made() }
  private made():AgentView{
    const r=this.o.record(), m=this.o.member(), waiting=this.open().map(this.message)
    const mood=waiting.length?'needs_you' as const:r?.state==='running'?'working' as const:r?.state==='needs_owner'?'needs_you' as const:r?.state==='failed'?'failed' as const:'idle' as const
    return {kind:'agent',engine:'pi',now:Date.now(),id:'crew:'+this.id,name:m?.name??'',link:'live',mood,version:null,openUrl:'',activity:this.activity,writing:this.writing,
      unread:false,unprompted:false,finishedLongAt:null,stopping:this.stopping,messages:this.with(this.messages),waiting,olderCursor:this.first>0?this.first:null,artwork:m?.artwork??null,driving:null,model:null,
      thread:{id:this.id,who:r?.who??'',title:r?.title??'',state:r?.state??'finished',role:m?.role??'',captain:this.o.captain}}
  }
  async older(before:number){
    const p=await this.page(before)
    if(!p.entries.length)throw new RakazoError(422,'place')
    return {messages:this.shown(p),olderCursor:p.first>0?p.first:null}
  }
}
