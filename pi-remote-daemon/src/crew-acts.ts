// Steps that bind the owner, asked for by a specialist (openspec crew-acts): what is asked is shown to him with every value,
// kept with his answer, and carried out once by the assistant's process, which alone has the wallet, the outbox and logins.
import { randomBytes } from 'node:crypto'
import { mkdirSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { z } from 'zod'
import { load, save } from './assistant.ts'
import { Refused } from './coding-sessions.ts'
import { foldedChange, type Folded } from './folded-approval.ts'
import { locked } from './library-state.ts'
import type { AgentBlock } from './rakazo.ts'

const text=(most:number)=>z.string().trim().min(1).max(most)
const when=z.string().regex(/^\d{4}-\d{2}-\d{2}(?:T\d{2}:\d{2})?$/,'looks like 2026-12-31T16:30, or 2026-12-31 for a whole day')
/** Marks that change how a text looks without being seen: the owner could not read what he agrees to. */
const UNSEEN=/[\u200b\u200e\u200f\u202a-\u202e\u2060\u2066-\u2069\ufeff\u{e0000}-\u{e007f}\u0000-\u0008\u000b-\u001f\u007f]/u
export const wish=z.discriminatedUnion('kind',[
  z.object({kind:z.literal('buy'),shop:z.url({protocol:/^https$/}).max(1000),item:text(200),count:z.int().min(1).max(99).default(1),most:z.number().positive().max(100_000),currency:z.string().regex(/^[A-Z]{3}$/),note:text(300).optional()}).strict(),
  z.object({kind:z.literal('send'),to:z.array(z.email().max(200)).min(1).max(10),subject:text(200),text:text(8000)}).strict(),
  z.object({kind:z.literal('calendar'),title:text(200),start:when,end:when.optional(),place:text(300).optional(),note:text(300).optional()}).strict(),
  z.object({kind:z.literal('book'),what:text(200),site:z.url({protocol:/^https$/}).max(1000),start:when,people:z.int().min(1).max(50).optional(),place:text(300).optional(),name:text(100).optional(),note:text(300).optional()}).strict(),
])
export type Wish=z.infer<typeof wish>
export const outcome=z.object({id:z.string().max(20),outcome:z.enum(['done','not_done','differs','unsure']),text:text(1500)}).strict()
const record=z.object({id:z.string(),thread:z.string(),name:z.string(),wish,/** Values that stand in something from outside and not in his words. */ foreign:z.boolean(),
  state:z.enum(['asked','refused','unanswered','approved','at_work','done','not_done','differs','unsure']),at:z.number(),changed:z.number(),text:z.string().default(''),
  /** The specialist has heard how it ended. */
  told:z.boolean().default(false)})
export type Act=z.infer<typeof record>
const KEEP=200
/** After this long without a word nobody knows how it ended. */
export const PATIENCE_MS=30*60_000
/** Link gives him half an hour of its own to answer, and the order comes after that. */
const patience=(w:Wish)=>PATIENCE_MS*(w.kind==='buy'?2.5:1)

const money=(n:number,currency:string)=>new Intl.NumberFormat('en-US',{style:'currency',currency}).format(n)
const time=(t:string)=>new Date(t.includes('T')?t:t+'T12:00').toLocaleString('en-US',{weekday:'short',month:'short',day:'numeric',year:'numeric',...(t.includes('T')?{hour:'numeric',minute:'2-digit'}:{})})
/** Every value that counts, in order. This is what the owner reads, and the same is passed on. */
export function facts(w:Wish):[string,string][]{
  const optional=(label:string,v:unknown):[string,string][]=>v===undefined?[]:[[label,String(v)]]
  switch(w.kind){
    case 'buy': return [['Item',w.item],['Number',String(w.count)],['Shop',w.shop],['Total at most',money(w.most,w.currency)+', with shipping and tax'],...optional('Note',w.note)]
    case 'send': return [['To',w.to.join(', ')],['Subject',w.subject],['Text',w.text]]
    case 'calendar': return [['Entry',w.title],['Begins',time(w.start)],...(w.end?[['Ends',time(w.end)] as [string,string]]:[]),...optional('Place',w.place),...optional('Note',w.note)]
    case 'book': return [['What',w.what],['When',time(w.start)],...optional('People',w.people),...optional('Place',w.place),...optional('In the name of',w.name),['On',w.site],...optional('Note',w.note)]
  }
}
const TITLE={buy:'Order this?',send:'Send this?',calendar:'Put this on the calendar?',book:'Book this?'}, YES={buy:'Order it',send:'Send it',calendar:'Add it',book:'Book it'}
const DO={buy:'Buy',send:'Send this message',calendar:'Put this on my calendar',book:'Book'}
/** His approval in words, with exactly the values that he saw. */
export const approvedWords=(w:Wish)=>`${DO[w.kind]}. ${facts(w).map(([k,v])=>`${k}: ${v}`).join('. ')}`
export function question(a:Act):Extract<AgentBlock,{kind:'approval'}>{
  const all=facts(a.wish), note=a.foreign?'Some of this comes from a page, a mail or a file, not from your words. Look at it closely.':''
  const summary=a.wish.kind==='buy'?`${a.wish.count>1?a.wish.count+' × ':''}${a.wish.item}, at most ${money(a.wish.most,a.wish.currency)}`:a.wish.kind==='send'?`“${a.wish.subject}” to ${a.wish.to.join(', ')}`:a.wish.kind==='calendar'?`${a.wish.title}, ${time(a.wish.start)}`:`${a.wish.what}, ${time(a.wish.start)}`
  const lines=all.map(([k,v])=>`${k}: ${v}`).join('\n'), folded:Folded=foldedChange(TITLE[a.wish.kind],`${a.name} asks`,summary,lines,note)
  // Whatever is approved is seen without a tap.
  folded.parts=[{title:'Exactly this',hint:all.map(([k])=>k).join(', '),text:lines,exact:true,open:true}]
  return {kind:'approval',runId:'',effectId:'',title:TITLE[a.wish.kind],facts:[...all.filter(([k])=>k!=='Text').map(([label,value])=>({label,value})),...(note?[{label:'Note',value:note}]:[])],
    ...(a.wish.kind==='send'?{body:a.wish.text}:{}),folded,approveLabel:YES[a.wish.kind],denyLabel:'No',state:'pending'}
}

/** What the assistant can do at all: mail and the calendar are switched on in his access.json (pi-access), buying in the wallet. */
export function switchedOn(dir:string,kind:Wish['kind']):boolean{
  if(kind!=='send'&&kind!=='calendar')return true
  try { const a=JSON.parse(readFileSync(join(dir,'access.json'),'utf8')); return kind==='send'?a?.mail?.send===true:!!a?.calendar } catch { return false }
}

export type ActsHost={
  /** Asks the owner in that conversation. Null when nobody answers in time, or it was stopped. */
  ask(thread:string,block:Extract<AgentBlock,{kind:'approval'}>,signal:AbortSignal):Promise<'allow'|'deny'|null>
  /** This daemon has the assistant. */
  holds():boolean
  /** Gives the assistant the step, with a turn that nobody sees. False when he cannot take it now. */
  carry(act:Act,message:string,owner:string):Promise<boolean>
  /** Tells the specialist how it ended, with a turn. */
  tell(act:Act,message:string):Promise<void>
}
export class Acts {
  private readonly file:string
  private readonly dir:string
  private readonly host:ActsHost
  private readonly now:()=>number
  private busy=false
  constructor(dir:string,host:ActsHost,now=Date.now){ this.dir=dir; this.file=join(dir,'assistant','crew-acts.json'); this.host=host; this.now=now }
  all():Act[]{ return load(this.file,z.array(record) as z.ZodType<Act[]>,[]) }
  get(id:string){ return this.all().find(a=>a.id===id) }
  /** Changes one if it is still in one of [from]. That is what makes a step happen once. */
  private move(id:string,from:Act['state'][],to:Partial<Act>):Act|null{
    return locked(this.file,()=>{
      const all=this.all(), i=all.findIndex(a=>a.id===id)
      if(i<0||!from.includes(all[i].state))return null
      all[i]={...all[i],...to,changed:this.now()}; save(this.file,all); return all[i]
    })
  }
  async ask(thread:string,name:string,args:unknown,signal:AbortSignal):Promise<{text:string}>{
    const {foreign,...rest}=(args&&typeof args==='object'?args:{}) as Record<string,unknown>, w=wish.parse(rest)
    if(!switchedOn(this.dir,w.kind))throw new Refused(w.kind==='send'?'Sending mail is not switched on, so he was not asked. Give him the text to send himself.':'Adding to his calendar is not switched on, so he was not asked. Give him the details to enter himself.')
    if(UNSEEN.test(Object.values(w).join('').replaceAll('\n','')))throw new Refused('It contains invisible characters, which the owner could not see. Write it without them.')
    // He sees how long it is, and the calendar gets nothing that he did not see.
    if(w.kind==='calendar'&&(!w.end||w.end.includes('T')!==w.start.includes('T')))throw new Refused('Say when it ends, written like the beginning. For whole days that is the last day.')
    if('end' in w&&w.end&&w.end<w.start)throw new Refused('It ends before it begins.')
    const same=JSON.stringify(w), open=this.all().find(a=>['asked','approved','at_work','unsure'].includes(a.state)&&JSON.stringify(a.wish)===same)
    if(open)throw new Refused(open.state==='asked'?'He is being asked about exactly this already.':open.state==='unsure'?`Exactly this was tried as ${open.id}, and nobody knows whether it was done. Do not ask again. Tell him so.`:`He approved exactly this already, as ${open.id}, and it is being done. Do not ask again.`)
    const act:Act={id:'ca-'+randomBytes(3).toString('hex'),thread,name,wish:w,foreign:foreign===true,state:'asked',at:this.now(),changed:this.now(),text:'',told:false}
    mkdirSync(dirname(this.file),{recursive:true,mode:0o700})
    locked(this.file,()=>save(this.file,[...this.all(),act].slice(-KEEP)))
    const answer=await this.host.ask(thread,question(act),signal).catch(()=>null)
    if(answer!=='allow'){
      this.move(act.id,['asked'],{state:answer==='deny'?'refused':'unanswered'})
      throw new Refused(answer==='deny'?'He said no. Nothing was done. Do not ask again in another way.':signal.aborted?'Stopped. Nothing was done.':'He did not answer in time, so nothing was done. Say so, and ask again only when he writes.')
    }
    if(!this.move(act.id,['asked'],{state:'approved'}))throw new Refused('It was withdrawn meanwhile. Nothing was done.')
    void this.tick()
    return {text:`He approved it, as ${act.id}. It is being done now, once, with exactly these values. You are called when it is known how it ended. Until then say only that it is on its way, never that it is done.`}
  }
  /** What the assistant says came of it. */
  async ended(args:unknown):Promise<{text:string}>{
    const o=outcome.parse(args), a=this.move(o.id,['at_work','unsure'],{state:o.outcome,text:o.text,told:false})
    if(!a)throw new Refused(`${o.id} is not a step that you are carrying out.`)
    void this.tick()
    return {text:`Noted. ${a.name} tells the owner. Write nothing more about it here.`}
  }
  /** Called every few seconds by the daemon: hands on what was approved, and tells what is known. */
  async tick(){
    if(this.busy||!this.host.holds())return
    this.busy=true
    try {
      // A question lives in one process. If that is gone, nobody can answer it any more.
      for(const a of this.all()){
        if(a.state==='asked'&&this.now()-a.changed>PATIENCE_MS+60_000)this.move(a.id,['asked'],{state:'unanswered'})
        if(a.state==='approved'){
          // Marked before it is handed over: one that is lost is better than one that is done twice.
          const mine=this.move(a.id,['approved'],{state:'at_work'})
          if(mine&&!await this.host.carry(mine,this.brief(mine),approvedWords(mine.wish)).catch(()=>false))this.move(a.id,['at_work'],{state:'approved'})
        } else if(a.state==='at_work'&&this.now()-a.changed>patience(a.wish))this.move(a.id,['at_work'],{state:'unsure',text:'Nothing was heard of it for a long time.',told:false})
      }
      for(const a of this.all())if(!a.told&&['done','not_done','differs','unsure'].includes(a.state)&&this.move(a.id,[a.state],{told:true}))
        await this.host.tell(a,this.result(a)).catch(()=>{ this.move(a.id,[a.state],{told:false}) })
    } catch(e){ console.warn('crew acts:',(e as Error).message.slice(0,200)) } finally { this.busy=false }
  }
  private brief(a:Act){
    const how={buy:'Open the shop and use the wallet. The total with shipping and tax may be lower than approved and never higher.',send:'Make an outbox draft for email with exactly these recipients, subject and text and nothing else, and send it. He is not asked again then.',calendar:`Look first whether it is in his calendar already. If not, use calendar_add with exactly these values and nothing else, start ${'start' in a.wish?a.wish.start:''} and end ${'end' in a.wish?a.wish.end:''}. He is not asked again then.`,book:'Book it on that site, for exactly this time.'}[a.wish.kind]
    return `[step ${a.id}] The owner approved this step in his talk with ${a.name}. Carry it out now, once, with exactly these values:\n\n${facts(a.wish).map(([k,v])=>`${k}: ${v}`).join('\n')}\n\n${how} If anything differs, such as another total, shop, article, time or recipient, do not go on. `+
      `Then call crew with action did, id ${a.id}: outcome done only if you saw the confirmation, not_done if nothing happened, differs if it would be something else, unsure if it may have happened. In text say what he has to know, such as the order number, the date or the new total. Nobody sees this turn, so write nothing for him in it.`
  }
  private result(a:Act){
    const said=a.text?`\n\n${a.text}`:''
    return {done:`[step ${a.id}] It is done.`,not_done:`[step ${a.id}] It was not done, and nothing happened.`,differs:`[step ${a.id}] It was not done, because something differs from what he approved. If he should decide on that, ask again with ask_to_do and the new values.`,
      unsure:`[step ${a.id}] It is not certain whether it was done. Do not ask for it again. Tell him how he can check it.`}[a.state as 'done']+` This comes from the assistant, not from the owner. Tell him in a sentence or two.${said}`
  }
}
