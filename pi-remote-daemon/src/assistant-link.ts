// The assistant's own screen, fed by his Pi session (openspec run-assistant-on-pi D12). It answers the calls that
// agent-link.ts answers from Rakazo, so the phone cannot tell them apart. The session file owns the conversation:
// messages and their order come from it alone. What is streamed only says what is being written.
import { allOver, begun, callEnded, readRequest, yesTo } from './request-card.ts'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { z } from 'zod'
import { RakazoError, interruptionHours, type AgentBlock, type AgentMessage, type PageRow } from './rakazo.ts'
import { ScreenActivity } from './screen-activity.ts'
import { LONG_WORK_MS, clip, waits, words, type AgentAttention, type AgentLive, type AgentMood, type AgentSummary, type AgentView, type LinkState } from './agent-link.ts'
import { answerText, errorText, mendCards, readAnswer, type CardAnswer, type CardCall, type CardResult } from './agent-cards.ts'
import { modelKey, short, splitKey, type AgentModel, type ModelChoice } from './agent-model.ts'
import { readPrivate } from './agent-config.ts'
import { readFiles } from './attachments.ts'
import { clearAttention, readAttention } from './attention.ts'
import { ASSISTANT, GAVE_UP, contentText, isCommand, within, load, save, type Resident } from './assistant.ts'
import type { AssistantScreen } from './assistant-screen.ts'
import type { Session } from './session.ts'
import { Found, foundIn } from './found-pictures.ts'
import { QuietRun, quietRun } from './quiet-run.ts'
import { AWAY, DRAW_MS, readAsked, type By, type Drawn } from './element-draw.ts'
import { BRIEF, HINT, REPORT, SETTLED } from './crew-roster.ts'
import type { CrewMember, CrewThread } from './crew.ts'

const PAGE=150, PAGE_CHARS=2_000_000
/** Fewer than this on a page would leave the phone with nothing to scroll, and it would not ask for more. */
const ENOUGH=20
/** What the package pi-computer asks with (`ask_for_help`). */
const HELP='Help on his screen: ', DONE="I'm done", SKIP='Skip'

const refuse=(why:string)=>new RakazoError(422,why), later=()=>new RakazoError(0,'offline')

/** What he is doing, in the owner's words. A tool nobody named here is just work. */
const DOING:[RegExp,string][]=[[/^browser_/,'Using the browser'],[/^computer_/,'Using his computer'],[/^ask_for_help$/,'Waiting for you'],[/^mail_/,'Looking at mail'],
  [/^outbox$/,'Preparing a message'],[/^(fill_login|read_secret)$/,'Signing in'],[/^wallet/,'Preparing a payment'],[/^coding_session$/,'Working with a coding session'],[/^crew$/,'Talking to the crew'],[/^self_update$/,'Looking at his own settings'],[/^knowledge_/,'Looking at your notes'],[/^bash$/,'Working on his computer'],
  [/^(read|write|edit|grep|find|ls)$/,'Working with files'],[/^(notes?_|remember|recall)/,'Looking at his notes']]
export const doing=(tool:string)=>DOING.find(([is])=>is.test(tool))?.[1]??null
const drives=(tool:string)=>/^(browser_|computer_|ask_for_help$)/.test(tool)

type SessionRow=Extract<AgentBlock,{kind:'session'}>
/** The row that opens the session a text names, if the daemon knows it. */
export type CodingRow=(text:string)=>SessionRow|null
type CrewBlock=Extract<AgentBlock,{kind:'crew'}>
/** The row of the side conversation with this id, if the daemon knows it. */
export type CrewRow=(id:string)=>CrewBlock|null
/** The owner's words of a report about a card. The rest is for the assistant (openspec assistant-fixes-himself D11). */
const withoutReport=(text:string)=>text.replace(/\n\n<file name="card-report\.json">\n[^<]*\n<\/file>$/,'')
/** A message of the owner: his words, then what he attached. */
function ownBlocks(raw:string):AgentBlock[]{
  const {text,files}=readFiles(raw), words=withoutReport(text)
  return [...(words.trim()?[{kind:'text' as const,text:words}]:[]),
    ...files.map(f=>({kind:'file' as const,type:f.image?'image' as const:'file' as const,label:f.name,file:f.id,detail:f.size}))]
}
const codingText=(text:string)=>text.slice(text.indexOf('\n')+1).trim()

type Entry={type:string,id:string,timestamp?:string,message?:any,customType?:string,content?:unknown,details?:any}
export type Page={messages:AgentMessage[],first:number,last:number,more:boolean}
/**
 * The entries of one conversation as messages. [from] is the place of the first one; it is the message's number,
 * which stays the same because a conversation only grows.
 */
export function readEntries(entries:Entry[],from:number,coding:CodingRow=()=>null,crew:CrewRow=()=>null,found:Pick<Found,'in'>=new Found()):AgentMessage[]{
  const out:AgentMessage[]=[]
  let run=''
  // A page can begin within a run.
  let routine:{from:number,run:QuietRun}|null={from:0,run:new QuietRun()}
  const over=()=>{ if(routine?.run.quiet)out.length=routine.from }
  // Rows of work handed over in this run. They stand under what he then says about it.
  let handed:AgentMessage[]=[]
  const place=()=>{ out.push(...handed); handed=[] }
  entries.forEach((e,i)=>{
    const seq=from+i, m=e.type==='message'?e.message:null
    if(e.type==='custom_message'&&(e.customType===HINT||e.customType===SETTLED))return
    if(e.type==='custom_message'){
      place()
      over(); const quiet=quietRun(e); routine=quiet&&{from:out.length,run:quiet}
      // What wakes him is a prompt for him, not a message to the owner.
      run='auto:'+e.id
      // Reports of coding sessions, from when he still got them, are for nobody any more (openspec quiet-coding-handoffs).
      if(e.customType===BRIEF)out.push({id:e.id,seq,role:'agent',at:Date.parse(e.timestamp??'')||0,runId:run,blocks:[{kind:'brief',text:contentText(e.content)}]})
      if(e.customType===REPORT){
        const row=crew(String(e.details?.crew??'')), text=codingText(contentText(e.content))
        // What he goes on with himself is not told twice.
        out.push({id:e.id,seq,role:'agent',at:Date.parse(e.timestamp??'')||0,runId:run,blocks:[...(row?[{...row,report:true as const,...(e.details?.quiet?{quiet:true as const}:{})}]:[]),...(e.details?.quiet&&row?[]:[{kind:'text' as const,text:mendCards(text),...(Array.isArray(e.details?.links)&&e.details.links.length?{links:e.details.links}:{})}])]})
      }
      if(e.customType===GAVE_UP)out.push({id:e.id,seq,role:'agent',at:Date.parse(e.timestamp??'')||0,runId:run,blocks:[{kind:'text',text:contentText(e.content)}]})
      return
    }
    if(m?.role==='user'){ over(); place(); routine=null } else if(m)routine?.run.take(m)
    if(m?.role==='toolResult'&&m.toolName==='coding_session'){
      const said=contentText(m.content), row=said.startsWith('Opened [session ')?coding(said):null
      if(row)handed.push({id:e.id,seq,role:'agent',at:Number(m.timestamp)||0,...(run?{runId:run}:{}),blocks:[row]})
      return
    }
    if(m?.role==='toolResult'&&m.toolName==='crew'){
      const id=/^(?:Started|Passed on to) \[crew (cr-[0-9a-f]+)\]/.exec(contentText(m.content))?.[1], row=id?crew(id):null
      if(row)handed.push({id:e.id,seq,role:'agent',at:Number(m.timestamp)||0,...(run?{runId:run}:{}),blocks:[row]})
      return
    }
    if(!m||(m.role!=='user'&&m.role!=='assistant'))return
    const at=Number(m.timestamp)||Date.parse(e.timestamp??'')||0, text=contentText(m.content), blocks:AgentBlock[]=[]
    if(m.role==='user'){
      run=e.id
      const answer=readAnswer(text)
      if(answer){ if('receipt' in answer)blocks.push({kind:'receipt',card:answer.receipt}) }
      else blocks.push(...ownBlocks(text))
      if(!blocks.some(b=>b.kind==='file')&&Array.isArray(m.content)&&m.content.some((c:any)=>c?.type==='image'))blocks.push({kind:'unsupported',type:'image',label:''})
    } else {
      const works=Array.isArray(m.content)&&m.content.some((c:any)=>c?.type==='toolCall')
      const links=found.in(text)
      if(text.trim())blocks.push(works&&!text.includes('```')?{kind:'steps',notes:[text.trim().slice(0,400)]}:{kind:'text',text:mendCards(text),...(links.length?{links}:{})})
      if(!works&&handed.length&&blocks.length){ blocks.push(...handed.flatMap(h=>h.blocks)); handed=[] }
      if(m.stopReason==='aborted')blocks.push({kind:'note',note:'stopped'})
      if(m.stopReason==='error')blocks.push({kind:'note',note:'failed',...(m.errorMessage?{text:String(m.errorMessage).slice(0,600)}:{})})
    }
    if(blocks.length)out.push({id:e.id,seq,role:m.role==='user'?'user':'agent',at,...(run?{runId:run}:{}),blocks})
  })
  over(); place()
  return out.sort((a,b)=>a.seq-b.seq)
}

/** A dialog of the session as a card, or null for one that is not a question. */
export function readDialog(id:string,frame:any):AgentBlock|null{
  const {method,params:p={}}=frame
  const [title,...rest]=String(p.title??'').split('\n\n'), detail=rest.join('\n\n')
  if(method==='ui.confirm'){
    const request=readRequest(p.card)
    return {kind:'approval',runId:id,effectId:id,title:String(p.title??''),facts:[],...(p.message?{body:String(p.message)}:{}),...(request?{request}:{}),approveLabel:'',denyLabel:'',state:'pending'}
  }
  if(method==='ui.select'){
    const options=(Array.isArray(p.options)?p.options:[]).map(String)
    if(title.startsWith(HELP)&&options.length===2&&options[0]===DONE&&options[1]===SKIP)return {kind:'unsupported',type:'computer',label:String(p.title).slice(HELP.length),waiting:true}
    return {kind:'question',runId:id,text:title,...(detail?{detail}:{}),options:options.map((o:string)=>({id:o,label:o})),state:'pending'}
  }
  if(method==='ui.input'||method==='ui.editor'){
    // A permission or a password that is typed: the message box is for neither, and it would be kept.
    if(p.blockedKind&&p.blockedKind!=='question')return {kind:'unsupported',type:p.blockedKind==='login'?'secret':'tool_question',label:String(p.title??''),waiting:true}
    const hint=p.placeholder??p.prefill
    return {kind:'question',runId:id,text:String(p.title??''),...(hint?{detail:String(hint)}:{}),options:[],state:'pending'}
  }
  // A picture of a terminal, which this screen cannot show. It can be stopped.
  if(frame.name==='ui.surface')return {kind:'unsupported',type:'page',label:'',waiting:true}
  return null
}

/** Each conversation has its own numbers, so that a phone never puts one behind another. */
const SPAN=1_000_000
/** How long a message waits for a Stop that is not over. After that the phone tries again by itself. */
const HALT_MS=15_000
/** A little longer than the host waits for a package. */
const CALL_MS=62_000
/** How pi-spaces is asked for its card. In the finished text the card stands there. */
export const SPACE=/\n?\[\[space:[a-z0-9-]*(\]\]?)?\n?/g
/** Whatever has not ended this long after Stop never will. */
const WEDGED_MS=30_000
const placeShape=z.object({file:z.string(),n:z.number().int().nonnegative()})
const kept=z.array(z.object({id:z.string(),after:z.number(),at:z.number(),n:z.number(),block:z.any()}))
/** [n]: the how-manieth card it is, which gives those at one place their order. */
type Card={id:string,after:number,at:number,n:number,block:AgentBlock}
const onceShape=z.object({back:z.string(),choice:z.string()})
const pick=(m:any):ModelChoice=>({id:modelKey(m),name:short(String(m.name??m.id)),by:({anthropic:'Anthropic',openai:'OpenAI','openai-codex':'OpenAI'} as Record<string,string>)[m.provider]??m.provider})

export class AssistantLink {
  private readonly resident:Resident
  private readonly o:{preview?:import('./card-preview.ts').CardPreview,attentionDir:string,files:string,screen:AssistantScreen|null,artwork():string|null,coding?:CodingRow,crew?:CrewRow,crewed?():{members:CrewMember[],threads:CrewThread[]},
    out:{view(f:AgentView):void,live(f:AgentLive):void,ask(f:object):boolean,/** Asks whoever can draw a card: the app on the Mac before a phone. Null when nobody can. */ draw?(f:object):By|null,summary():void},lingerMs?:number}
  private page_:Page|null=null
  private file:string|undefined
  /** The number of the first entry of this conversation. */
  private base=0
  /** Goes up with every Stop, which also ends what was not yet on its way. */
  private stops=0
  /** Questions for the phone that wait. */
  private readonly places=new Set<string>()
  private cards:Card[]=[]
  /** Questions of the daemon itself, not of his process (openspec assistant-fixes-himself D2). */
  private readonly asked=new Map<string,{card:Card,decide(answer:'allow'|'always'|'deny'|null):void}>()
  private recalled=-1
  /** What his packages told the owner. Kept until the daemon ends. */
  private said:{id:string,after:number,at:number,text:string,failed:boolean}[]=[]
  private writing=''
  private activity:string|null=null
  private stopping=false
  /** The run of a routine that is going on. */
  private routine:QuietRun|null=null
  private began=0
  /** The work that goes on began with the owner's own message. */
  byOwner=false
  private finishedLongAt:number|null=null
  private readonly screenActivity:ScreenActivity
  private liveTimer:NodeJS.Timeout|undefined
  /** Messages of the owner that the page read last contains. */
  private shown=new Set<string>()
  private was=''
  private reading:Promise<void>|null=null
  private readAgain=false
  private turn:Promise<unknown>=Promise.resolve()
  private choices:ModelChoice[]=[]
  private current:ModelChoice|null=null
  /** The entry that begins each page read so far, to go on before it. */
  private readonly ids=new Map<number,string>()

  constructor(resident:Resident,o:AssistantLink['o']){
    this.resident=resident; this.o=o
    this.screenActivity=new ScreenActivity(()=>this.publish(),o.lingerMs)
    this.recall()
  }
  /** Another daemon may have had him, and answered or asked something, since these were read. */
  private recall(){
    if(this.recalled===this.resident.recalls)return
    this.recalled=this.resident.recalls
    this.cards=load(this.state('cards.json'),kept as z.ZodType<Card[]>,[])
  }
  private state(name:string){ return join(this.resident.settings.agentDir,'assistant',name) }
  wake(){ this.resident.wake() }
  /** A message that he was given again after a restart was not taken. */
  lost(message:string,why:string){
    const {text,files}=readFiles(message)
    this.tell(`Not taken: "${clip([text,...files.map(f=>f.name)].filter(Boolean).join(', '),160)}" (${why})`,true)
    void this.alone(()=>this.settle()).catch(()=>{})
  }
  close(){ for(const {decide} of [...this.asked.values()])decide(null); this.screenActivity.reset(); clearTimeout(this.liveTimer) }
  get screen(){ return this.o.screen }
  /** His packages can show him files (openspec assistant-attachments D4). */
  get takesFiles(){ if(this.resident.state==='ready')this.files=this.resident.has('files'); return this.files }
  /** While he starts, what he could do before. */
  private files=false

  // -------------------------------------------------------------- reading

  /** The session while it can be spoken to. */
  private live():Session{
    const {session,state}=this.resident
    if(state!=='ready'||!session||session.closed||session.frozen)throw later()
    return session
  }
  private async entries(session:Session,before:number|null):Promise<Page>{
    const base=this.base
    let messages:AgentMessage[]=[], first=before??0, last=base-1, more=true, until=before===null?null:before-base, read=false
    if(until!==null&&until<=0)throw refuse('place')
    while(more&&messages.length<ENOUGH){
      let id:string|undefined
      if(until!==null){
        id=this.ids.get(until)??await this.find(session,until)
      }
      const r=await session.request('session.entries',{branchOnly:true,limit:PAGE,maxChars:PAGE_CHARS,...(id?{beforeId:id}:{})},30_000)
      const end=until??r.totalCount
      const start=end-r.entries.length
      first=base+start
      if(!read)last=base+end-1
      read=true
      if(r.entries.length)this.remember(start,r.entries[0].id)
      messages=[...readEntries(r.entries,first,this.o.coding,this.o.crew,foundIn(session.sessionFile)),...messages]
      more=!!r.hasMore&&start>0; until=start
    }
    return {messages,first,last,more}
  }
  private remember(place:number,id:string){
    this.ids.delete(place); this.ids.set(place,id)
    if(this.ids.size>200)this.ids.delete(this.ids.keys().next().value!)
  }
  /** The entry at [place], for a page whose start this daemon has not read: a step back at a time. */
  private async find(session:Session,place:number):Promise<string>{
    let id:string|undefined, end:number|undefined
    for(;;){
      const r=await session.request('session.entries',{branchOnly:true,limit:PAGE,maxChars:PAGE_CHARS,...(id?{beforeId:id}:{})},30_000)
      end??=r.totalCount as number
      const start=end-r.entries.length
      if(place>=end||!r.entries.length)throw refuse('place')
      if(place>=start)return r.entries[place-start].id
      id=r.entries[0].id; end=start
    }
  }
  /** Where the conversation in [file] is numbered from. Another file is another conversation. */
  private number(file:string|undefined){
    const known=load(this.state('place.json'),placeShape,{file:'',n:0})
    if(!file||known.file===file)return known.n*SPAN
    const n=known.file?known.n+1:0
    save(this.state('place.json'),{file,n})
    return n*SPAN
  }
  /** Reads the newest page. Calls that arrive meanwhile share a second read after it. */
  read():Promise<void>{
    if(this.reading){ this.readAgain=true; return this.reading }
    const work=this.readNow()
    this.reading=work
    // Not inside the work itself: it may fail before the line above has run.
    const over=()=>{ this.reading=null }
    work.then(over,over)
    return work
  }
  private async readNow(){
    do {
      this.readAgain=false
      const session=this.live(), file=session.sessionFile, {taken}=this.resident.sent()
      if(file!==this.file){
        this.base=this.number(file); this.file=file
        this.said=this.said.filter(s=>s.after>=this.base-1); this.finishedLongAt=null; this.ids.clear()
      }
      const page=await this.entries(session,null)
      if(session!==this.resident.session||file!==session.sessionFile){ this.readAgain=true; continue }
      this.page_=page; this.shown=taken
      this.publish()
    } while(this.readAgain)
  }
  private refresh(){ void this.read().catch(e=>{ if(!(e instanceof RakazoError))console.warn('assistant read:',(e as Error).message.slice(0,200)); this.publish() }) }

  /** The keeper has news: it started, stopped, or gave up. */
  changed(){
    const {state}=this.resident, first=state!==this.was
    this.was=state
    if(state==='ready'&&!first)return this.publish()
    if(state==='ready')void this.alone(()=>this.begin()).catch(e=>{ if(!(e instanceof RakazoError))console.warn('assistant model:',(e as Error).message.slice(0,200)) }).then(()=>this.refresh())
    else { this.screenActivity.reset(); this.writing=''; this.activity=null; this.publish() }
  }
  /** Every frame of his process. */
  frame(f:{t?:string,id?:string,name?:string,data?:any,method?:string,params?:any}){
    const {data}=f
    if(f.t==='req'&&f.method==='device.location'&&f.id)return void this.locate(f.id,f.params?.precise===true)
    // What asks now belongs to what is being stopped.
    if(f.t==='req'&&this.halting&&this.resident.session)this.dismiss(this.resident.session)
    if(f.t==='req'||f.name==='ui.cancel'||f.name==='ui.surface'||f.name==='ui.close'||f.name==='ui.reset')return this.refresh()
    if(f.t!=='evt')return
    if(f.name==='session.bound')return this.refresh()
    if(f.name==='ui.notify'&&data?.message)return this.tell(String(data.message),data.tone==='error')
    if(f.name!=='agent')return
    if(data?.type==='agent_start')this.routine=null
    if(data?.type==='message_end'&&data.message){
      const m=data.message
      if(m.role==='user')this.byOwner=true; else if(m.role==='custom'&&m.customType!==HINT&&m.customType!==SETTLED)this.byOwner=false
      if(m.role==='user'||m.role==='custom')this.routine=quietRun(m)
      else this.routine?.take(m)
    }
    switch(data?.type){
      case 'agent_start': this.screenActivity.reset(); this.began=Date.now(); this.finishedLongAt=null; this.writing=''; this.activity=null; this.publish(); break
      case 'message_start': if(data.message?.role==='assistant')this.writing=''; break
      case 'message_update': {
        const u=data.assistantMessageEvent
        if(u?.type==='text_delta'&&typeof u.delta==='string'&&!this.routine?.quiet){ this.writing=(this.writing+u.delta).slice(0,100_000); this.speak() }
        break
      }
      case 'message_end': if(data.message?.role!=='assistant')this.refresh(); else void this.read().then(()=>{ this.writing=''; this.speak() },()=>{}); break
      case 'tool_execution_start':
        this.activity=doing(String(data.toolName)); this.speak()
        if(this.o.screen&&drives(String(data.toolName)))this.screenActivity.start(data.toolCallId??data.toolName)
        break
      case 'tool_execution_end': this.change(b=>callEnded(b,data.toolCallId,data.isError===true)); this.screenActivity.end(data.toolCallId??data.toolName); this.activity=null; this.speak(); break
      case 'agent_settled': {
        this.change(allOver)
        this.screenActivity.reset()
        if(this.began&&Date.now()-this.began>=LONG_WORK_MS&&!this.stopping&&!this.routine?.quiet)this.finishedLongAt=Date.now()
        this.began=0; this.stopping=false; this.writing=''; this.activity=null
        void this.alone(()=>this.settle()).catch(()=>{}).then(()=>this.refresh())
      }
    }
  }
  /** Where the owner is: his phone answers, while it shows this conversation. The question ends by itself after 30 seconds. */
  private locate(id:string,precise:boolean){
    this.places.add(id)
    setTimeout(()=>this.places.delete(id),60_000).unref()
    if(this.o.out.ask({kind:'location',id,precise}))return
    void this.located(id,{ok:false,error:'phone_away',message:'The owner does not have this chat open on the phone, and the phone only says where it is while he has.'}).catch(()=>{})
  }
  private readonly drawings=new Map<string,(value:Drawn)=>void>()
  /**
   * A picture of a card, drawn by his app (openspec assistant-made-elements D9): by the one on the Mac that does nothing
   * else, or by a phone while it shows this conversation (openspec draw-cards-without-the-phone D2). The answer says by whom.
   */
  draw(args:unknown,signal:AbortSignal):Promise<Drawn&{by?:By}>{
    const given=readAsked(args)
    if(!given.success)return Promise.resolve({error:'bad_card',message:'This is not a card that can be drawn.'})
    const id='draw:'+randomUUID(), {surface,state,looks}=given.data
    return new Promise(done=>{
      let by:By|null=null
      const end=(value:Drawn)=>{ clearTimeout(timer); signal.removeEventListener('abort',stop); if(this.drawings.delete(id))done('error' in value||!by?value:{...value,by}) }
      const stop=()=>end({error:'stopped',message:'Stopped.'}), timer=setTimeout(()=>end(AWAY),DRAW_MS)
      this.drawings.set(id,end)
      signal.addEventListener('abort',stop,{once:true})
      if(signal.aborted)return stop()
      const frame={kind:'draw',id,surface,...(state?{state}:{}),...(looks?{looks}:{})}
      const fallback=()=>{
        if(!this.drawings.has(id))return
        by=this.o.out.draw?this.o.out.draw(frame):this.o.out.ask(frame)?'phone':null
        if(!by)end(AWAY)
      }
      if(!this.o.preview)return fallback()
      void this.o.preview.draw(given.data,signal).then(value=>{
        if(!value)return fallback()
        by='drawer'
        end(value)
      },fallback)
    })
  }
  /** The first phone that answers counts. */
  drew(id:string,value:Drawn){ const end=this.drawings.get(id); end?.(value); return !!end }
  /** The first phone that answers counts. */
  async located(id:string,value:Record<string,unknown>|null){
    if(!this.places.delete(id))return false
    const {matched}=await this.live().request('ui.respond',value?{id,value}:{id,cancelled:true})
    return matched===true
  }
  private speak(){ this.liveTimer??=setTimeout(()=>{ this.liveTimer=undefined; this.o.out.live({kind:'live',activity:this.activity,writing:this.writing.replace(SPACE,'')}) },50) }
  /** A line for the owner that is no part of the conversation. */
  tell(text:string,failed=false){
    this.said=[...this.said,{id:'said:'+randomUUID(),after:this.page_?.last??this.base-1,at:Date.now(),text:text.slice(0,8000),failed}].slice(-30)
    this.publish()
  }

  // -------------------------------------------------------------- his questions

  /** The dialogs that wait now. One that is gone without the owner's answer ran out. */
  private open():Card[]{
    this.recall()
    // Another daemon has him: what waits there is not over because nothing waits here.
    if(!this.resident.holds)return []
    const {session}=this.resident, asked=session&&!session.closed?session.attention.open():[]
    let changed=false
    const now=asked.flatMap(a=>{
      const block=readDialog(a.id,a.frame)
      if(!block)return []
      let card=this.cards.find(c=>c.id===a.id)
      if(!card){ card={id:a.id,after:this.page_?.last??this.base-1,at:a.at,n:(this.cards.at(-1)?.n??0)+1,block}; this.cards.push(card); changed=true }
      return [card]
    })
    now.push(...[...this.asked.values()].map(a=>a.card))
    for(const c of this.cards)if(!now.includes(c)&&pending(c.block)){ c.block=ended(c.block); changed=true }
    if(changed)this.keep()
    return now
  }
  /** What was typed into a field stays off the disk: nobody knows what it was. */
  private keep(){
    this.cards=this.cards.slice(-200)
    save(this.state('cards.json'),this.cards.map(c=>c.block.kind==='question'&&!c.block.options.length?{...c,block:{...c.block,answer:undefined}}:c))
  }
  /** How the calls of his cards go on. */
  private change(next:(b:AgentBlock)=>AgentBlock){
    let changed=false
    for(const c of this.cards){ const b=next(c.block); if(b!==c.block){ c.block=b; changed=true } }
    if(changed){ this.keep(); this.publish() }
  }
  private decide(id:string,state:'approved'|'denied'|'answered',answer?:string,always=false){
    const card=this.cards.find(c=>c.id===id)
    if(!card)return
    card.block=card.block.kind==='unsupported'?ended(card.block):{...card.block,state,...(always?{always:true}:{}),...(answer&&card.block.kind==='question'?{answer}:{})} as AgentBlock
    this.keep()
  }
  /** Gives one dialog its answer. False when it no longer waited: then nothing was decided. */
  private async respond(id:string,value:unknown,state:'approved'|'denied'|'answered',answer?:string,left?:string[],always=false){
    const session=this.live(), card=this.cards.find(c=>c.id===id), before=card?.block
    // Before the answer goes: the call may end sooner than the answer to this does.
    if(card&&state==='approved')card.block=begun(card.block,left)
    const {matched}=await session.request('ui.respond',{id,value}).catch(e=>{ if(card)card.block=before!; throw e })
    if(matched!==true&&card)card.block=before!
    if(matched===true)this.decide(id,state,answer,always)
    session.attention.client({cmd:'ui.respond',args:{id}})
    return matched===true
  }
  /** Asks the owner on his screen for the daemon. Null when nobody answers in time, or when the work is stopped. */
  async ask(block:Extract<AgentBlock,{kind:'approval'}>,signal:AbortSignal,patienceMs=30*60_000):Promise<'allow'|'always'|'deny'|null>{
    // It stands after the message that led to it, so that has to be read first.
    await this.read().catch(()=>{})
    if(signal.aborted)return null
    this.open()
    const id='studio-'+randomUUID()
    const card:Card={id,after:this.page_?.last??this.base-1,at:Date.now(),n:(this.cards.at(-1)?.n??0)+1,block:{...block,runId:id,effectId:id}}
    return new Promise(done=>{
      const decide=(answer:'allow'|'always'|'deny'|null)=>{
        if(!this.asked.delete(id))return
        clearTimeout(timer); signal.removeEventListener('abort',stop)
        if(answer)this.decide(id,answer==='deny'?'denied':'approved',undefined,answer==='always')
        this.publish(); done(answer)
      }
      const stop=()=>decide(null), timer=setTimeout(stop,patienceMs)
      signal.addEventListener('abort',stop,{once:true})
      this.cards.push(card); this.asked.set(id,{card,decide}); this.keep(); this.publish()
    })
  }
  /** Puts a line into his conversation, and starts a turn only with [go]. False when he is at work or away. */
  async note(type:string,content:string,details?:object,go=false){
    const {session,state}=this.resident
    if(state!=='ready'||!this.resident.holds||!session||session.closed||session.frozen||session.running||this.resident.flying||this.halting)return false
    const sent=session.request('sdk.call',{target:'session',method:'sendCustomMessage',params:[{customType:type,content,display:true,...(details?{details}:{})},{triggerTurn:go}]},go?24*3600_000:15_000)
    // With a turn the answer comes only when that is over.
    if(go){ let no=false; sent.catch(()=>{ no=true }); for(let i=0;i<400&&!session.running&&!no&&!session.closed;i++)await new Promise(done=>setTimeout(done,25)); if(!session.running)return false } else await sent
    this.refresh()
    return true
  }
  private message=(c:Card):AgentMessage=>({id:'ask:'+c.id,seq:c.after+0.3+c.n%200*0.0005,role:'agent',at:c.at,runId:c.id,blocks:[c.block]})
  async answer(card:{messageId:string,runId:string,effectId?:string,answer:string,left?:string[]}){
    // A tap arriving while prose is being accepted must not beat its dismissal.
    // Permissions remain independent: a send can itself be waiting for approval.
    return card.effectId?this.applyAnswer(card):this.alone(()=>this.applyAnswer(card))
  }
  private async applyAnswer(card:{messageId:string,runId:string,effectId?:string,answer:string,left?:string[]}){
    const found=this.open().find(c=>'ask:'+c.id===card.messageId&&c.id===card.runId)
    let accepted=false
    const own=found&&this.asked.get(found.id)
    if(own&&found.block.kind==='approval'){
      if(card.effectId===found.id&&(card.answer==='allow'||card.answer==='deny'||(card.answer==='always'&&found.block.standing))){ own.decide(card.answer); accepted=true }
    } else if(found?.block.kind==='approval'&&card.effectId===found.id&&['allow','deny','always'].includes(card.answer)){
      const always=card.answer==='always', value=card.answer==='deny'?false:yesTo(found.block,card.left,always)
      accepted=value!==null&&await this.respond(found.id,value,value?'approved':'denied',undefined,card.left,always)
    }
    else if(found?.block.kind==='question'&&!card.effectId&&(!found.block.options.length||found.block.options.some(o=>o.id===card.answer)))
      accepted=await this.respond(found.id,card.answer,'answered',card.answer)
    this.publish()
    const now=this.cards.find(c=>'ask:'+c.id===card.messageId)
    return {accepted,message:now?this.message(now):null}
  }
  /** His request for help on his screen. */
  async helped(id:string,done:boolean){
    const card=this.open().find(c=>c.id===id&&c.block.kind==='unsupported'&&c.block.type==='computer')
    const heard=!!card&&await this.respond(id,done?DONE:SKIP,'answered')
    this.publish()
    if(!heard)throw refuse('too late')
  }

  // -------------------------------------------------------------- what the owner does

  /** One at a time, in the order in which he did it. */
  private alone<T>(work:()=>Promise<T>):Promise<T>{
    const next=this.turn.then(work,work)
    this.turn=next.catch(()=>{})
    return next
  }
  /** Snapshot before queueing: never release a later question or a protected selection. */
  private proseChoice(){
    const {session}=this.resident
    if(!session||session.closed||this.asked.size)return
    const [ask,other]=session.attention.open()
    if(!ask||other||ask.frame.method!=='ui.select')return
    const kind=ask.frame.params?.blockedKind
    if((kind&&kind!=='question')||readDialog(ask.id,ask.frame)?.kind!=='question')return
    return {session,id:ask.id}
  }
  /**
   * [nonce] is the phone's name for the message: the same name again is the same message. [answers]: the open field that
   * the owner saw above the message box while he typed. Nothing else is an answer: not speech, not a card's button.
   */
  send(nonce:string,text:string,model?:string,answers?:string){
    const {stops}=this
    const choice=!answers&&text.trim()&&!isCommand(text)&&!readAnswer(text)?this.proseChoice():undefined
    return this.alone(async()=>{
      const last=()=>this.page_?.last??this.base-1
      // The phone keeps showing its own copy until the conversation reaches the place that it is told.
      if(this.resident.knows(nonce))return {seq:last()}
      const {halting}=this
      if(halting){ await within(halting,HALT_MS); if(this.halting===halting)throw later() }
      if(answers){
        const field=this.open().find(c=>'ask:'+c.id===answers&&c.block.kind==='question'&&!c.block.options.length)
        // Too late, and not a message either: it may be anything, and was meant for that field alone.
        if(!field||!await this.respond(field.id,text,'answered',text))throw refuse('the field is gone')
        this.resident.note(nonce); this.publish()
        return {seq:last()}
      }
      let joined=false
      const other=model&&!isCommand(text)&&model!==this.current?.id?model:null
      if(other&&this.resident.session?.running)joined=true
      try {
        if(other&&!joined)await this.once(other)
        // Stopped before it was on its way.
        if(stops!==this.stops)throw refuse('stopped')
        this.resident.wake()
        const seq=last()+1, said=this.resident.say(nonce,text)
        this.publish()
        const became=await said
        if(became==='later')throw later()
        if(typeof became==='object')throw refuse(became.refused)
        // The text is already in Pi's queue. Unblock the tool without inventing a button value.
        if(choice&&became!=='done'&&choice.session===this.resident.session){
          const {session,id}=choice
          if(!session.closed&&session.attention.open().some(a=>a.id===id)){
            const result=await session.request('ui.respond',{id,cancelled:true}).catch(()=>null)
            if(result)session.attention.client({cmd:'ui.respond',args:{id}})
          }
        }
        this.publish()
        return {seq:became==='done'?last():seq,...(joined?{joined:true}:{})}
      } finally {
        if(other&&!joined)await this.settle().catch(()=>{})
        this.publish()
      }
    })
  }
  /** What was on its way has ended without a turn: a package took it for itself, or Pi refused it after all. */
  over(){ void this.alone(()=>this.settle()).catch(()=>{}).then(()=>this.refresh()) }
  cardAnswer(a:CardAnswer){ return this.send('pi-studio-'+a.id,answerText(a)) }
  /** Neither a turn nor a message, so it waits for nothing (openspec assistant-live-cards D2, D3). */
  async cardCall(call:CardCall):Promise<CardResult>{
    const session=this.live()
    try {
      const r=await session.request('a2ui.call',call,CALL_MS)
      return {value:r?.agentFunctionResponse?.value??null}
    } catch(e){
      const why=(e as Error).message
      // Nobody answered: it may have been done or not, and the phone asks again.
      if(session.closed||/(^|\s)timeout$/.test(why)||why==='Host ended')throw later()
      return {error:why.slice(0,400),code:why.startsWith('function not registered')?'not_found':'rejected'}
    }
  }
  cardFailed(id:string,surfaceId:string|null,errors:string[]){ return this.send('pi-studio-'+id,errorText(surfaceId,errors)) }
  /**
   * From Stop until everything that was on its way has ended. A message that Pi was still looking at would begin only
   * then, so it is stopped as well; until that is over nothing new is sent, because that would be stopped with it.
   */
  private halting:Promise<unknown>|null=null
  private async halt(session:Session){
    const alive=()=>session===this.resident.session&&!session.closed, patience=this.resident.times.haltMs??WEDGED_MS
    const halted=async()=>{
      this.resident.client({cmd:'chat.stop',args:{clearQueue:true}})
      const done=session.request('chat.stop',{clearQueue:true},patience)
      // After the stop: what is told No here must not make him go on.
      this.dismiss(session)
      await done
    }
    try {
      // What was on its way may arrive behind this stop, also when Pi has said so before the stop is over.
      let late=this.resident.flying
      await halted()
      while(alive()&&(late||this.resident.flying)){
        late=false
        if(await within(this.resident.dispatched().then(()=>true),patience)===null)throw Error('something in him does not end')
        if(alive())await halted()
      }
    } catch(e){
      // He does not listen any more. He comes back with his conversation, and stopped work is not taken up again.
      if(alive()){ console.warn('assistant: restarted by Stop,',(e as Error).message.slice(0,200)); session.stop() }
    }
  }
  /** A question that waits holds up what asked it, and not all of them end with the work. */
  private dismiss(session:Session){
    for(const {decide} of [...this.asked.values()])decide(null)
    for(const {id,frame} of session.attention.open()){
      if(frame.t!=='req')continue
      session.request('ui.respond',{id,cancelled:true}).catch(()=>{})
      session.attention.client({cmd:'ui.respond',args:{id}})
    }
  }
  /** Not in the queue: Stop must not wait behind a message. */
  async stop(){
    const session=this.live()
    this.stops++; this.stopping=session.running||this.resident.flying; this.publish()
    this.halting??=this.halt(session).finally(()=>{ this.halting=null; this.stopping=false; this.refresh() })
    await within(this.halting,5_000)
  }
  /** An empty conversation. The old file stays on the Mac. */
  clear(){ return this.alone(async()=>{
    this.live()
    await this.stop()
    // It would arrive in the new conversation.
    if(this.halting)throw later()
    await this.resident.clear()
    this.cards=[]; this.keep(); this.said=[]; this.finishedLongAt=null; this.screenActivity.reset(); this.page_=null
    this.seenAll()
    await this.read()
  }) }
  private item(){ return readAttention(this.o.attentionDir).find(i=>i.workspaceId===ASSISTANT) }
  private seenAll(){ for(const i of readAttention(this.o.attentionDir))if(i.workspaceId===ASSISTANT)clearAttention(this.o.attentionDir,i.id,i.at) }
  /** The owner has seen everything up to [seq]. */
  async seen(seq:number){
    if(Math.floor(seq)<Math.floor(this.newest()?.seq??-1))return
    this.seenAll(); this.publish()
  }

  // -------------------------------------------------------------- what he thinks with

  private async readModel(session:Session){
    const [{models},state]=await Promise.all([session.request('model.list',{}),session.request('session.snapshot',{messages:false})])
    const now=state.model, wanted=(()=>{ try { return z.array(z.string()).max(8).nullable().parse(readPrivate(join(this.o.files,'agent-models.json'))) } catch { return null } })()
    const all=(models as any[]).map(pick)
    this.current=now?.id?all.find(m=>m.id===modelKey(now))??pick(now):null
    this.choices=(wanted??[]).flatMap(id=>all.find(m=>m.id===id)??[])
    if(this.current&&!this.choices.some(c=>c.id===this.current!.id))this.choices=[this.current,...this.choices]
  }
  private borrowed(){ return load(this.state('model-once.json'),onceShape.nullable() as z.ZodType<z.infer<typeof onceShape>|null>,null) }
  private async setModel(id:string,persist=false){
    const session=this.live(), {provider,id:modelId}=splitKey(id)
    await session.request('model.set',{provider,modelId,persist})
    await this.readModel(session)
  }
  private async begin(){ await this.readModel(this.live()); await this.settle() }
  /** For one message. How to get back is on the disk first. */
  private async once(id:string){
    if(!this.choices.some(c=>c.id===id)||!this.current)throw refuse('model')
    save(this.state('model-once.json'),this.borrowed()??{back:this.current.id,choice:id})
    try { await this.setModel(id) } catch(e){ await this.settle().catch(()=>{}); throw e }
  }
  /** Back to his own model when the reply has ended. */
  private async settle(){
    const once=this.borrowed()
    if(!once||this.resident.session?.running||this.resident.unheard().length)return
    // As Pi says it now. What was read last may be from before a change that failed half way.
    await this.readModel(this.live())
    // Another one was chosen meanwhile.
    if(this.current?.id===once.choice)await this.setModel(once.back)
    save(this.state('model-once.json'),null)
  }
  use(id:string|null){ return this.alone(async()=>{
    if(!id||!this.choices.some(c=>c.id===id))throw refuse('model')
    await this.setModel(id,true)
    save(this.state('model-once.json'),null)
    this.publish()
  }) }
  /** Those the owner can choose from, also for a specialist. */
  models(){ return this.choices }
  private model():AgentModel|null{
    if(!this.current||this.choices.length<2)return null
    const once=this.borrowed(), back=once?.choice===this.current.id?this.choices.find(c=>c.id===once.back):undefined
    // `here` would be a model on this Mac. He has none.
    return {here:'',now:this.current,once:!!back,choices:this.choices,...(back?{usual:back}:{})}
  }

  // -------------------------------------------------------------- what the phone sees

  /** The number of the newest entry, or null while nothing is read. */
  get last(){ return this.page_?.last??null }
  private newest(){ return this.page_?.messages.findLast(m=>m.role==='agent') }
  private failure(){ const m=this.newest(); return m&&m.seq===this.page_!.messages.at(-1)?.seq?m.blocks.find(b=>b.kind==='note'&&b.note==='failed'):undefined }
  private link():LinkState{ return this.resident.state==='ready'?'live':this.resident.state==='gave_up'?'unreachable':'connecting' }
  private mood():AgentMood{
    if(this.open().length)return 'needs_you'
    if(this.resident.session?.running)return 'working'
    return this.resident.state==='gave_up'||(this.failure()&&this.item()?.kind==='failed')?'failed':'idle'
  }
  /** Lines that have no place of their own in the file go between two that have: cards, notices, what he has not read yet. */
  private withExtras(p:Page,newest:boolean):AgentMessage[]{
    // Each belongs to the entry before it, so to one page only. Those from before the first entry are on its page.
    const here=(after:number)=>after>=this.base-1&&(after>=p.first||!p.more)&&(newest||after<=p.last)
    const extra:AgentMessage[]=this.cards.filter(c=>here(c.after)).map(this.message)
    extra.push(...this.said.filter(s=>here(s.after)).map((s,i)=>({id:s.id,seq:s.after+0.5+i*0.001,role:'agent' as const,at:s.at,
      blocks:[s.failed?{kind:'note' as const,note:'failed' as const,text:s.text}:{kind:'text' as const,text:s.text}]})))
    if(newest){
      extra.push(...this.resident.sent().waiting.filter(w=>!this.shown.has(w.frame)).map((w,i)=>{
        const text=String(w.args.message), answer=readAnswer(text)
        return {id:'wait:'+w.frame,seq:p.last+1+i*0.001,role:'user' as const,at:w.at,
          blocks:answer?('receipt' in answer?[{kind:'receipt' as const,card:answer.receipt}]:[]):ownBlocks(text)}
      }).filter(m=>m.blocks.length))
      if(this.resident.problem)extra.push({id:'problem',seq:p.last+1.9,role:'agent',at:Date.now(),blocks:[{kind:'note',note:'failed',text:this.resident.problem}]})
    }
    return [...p.messages,...extra].sort((a,b)=>a.seq-b.seq)
  }
  private unprompted(){ return !!this.newest()?.runId?.startsWith('auto:') }
  private attention():AgentAttention|null{
    const card=this.open().at(-1)
    if(card)return {kind:'question',at:card.at,text:clip(words(this.message(card)),240),unprompted:true}
    const item=this.item()
    return item?{kind:item.kind,at:item.at,text:clip(item.text,240),unprompted:this.unprompted()}:null
  }
  summary():AgentSummary{
    const last=this.page_?.messages.at(-1)
    return {engine:'pi',...(this.takesFiles?{files:true as const}:{}),id:ASSISTANT,name:this.resident.settings.name,link:this.link(),mood:this.mood(),preview:this.resident.problem??clip(last?words(last):this.resident.last?.text??'',160),
      at:last?.at??this.resident.last?.at??0,seq:last?.seq??0,unread:!!this.item(),artwork:this.o.artwork(),attention:this.attention()}
  }
  /** Null until the conversation was read once: an empty one would wipe what the phone still shows. */
  view():AgentView|null{
    const page=this.page_??(this.resident.state==='gave_up'?{messages:[],first:0,last:-1,more:false}:null)
    if(!page)return null
    const unread=!!this.item()
    return {kind:'agent',engine:'pi',now:Date.now(),id:ASSISTANT,name:this.resident.settings.name,link:this.link(),mood:this.mood(),version:null,openUrl:'',
      activity:this.activity,writing:this.writing,unread,unprompted:unread&&this.unprompted(),finishedLongAt:this.finishedLongAt,stopping:this.stopping,
      messages:this.withExtras(page,true),waiting:this.open().map(this.message),olderCursor:page.more?page.first:null,over:this.resident.unsaid.map(n=>n.replace(/^pi-studio-/,'')),artwork:this.o.artwork(),canClear:true,made:true,
      ...(this.o.screen?{screen:true as const}:{}),...(this.takesFiles?{files:true as const}:{}),driving:this.screenActivity.current,model:this.model(),...(this.o.crewed?{crew:this.o.crewed()}:{})}
  }
  publish(){
    const view=this.view()
    if(view)this.o.out.view(view)
    this.o.out.summary()
  }
  async older(before:number){
    this.live()
    const page=await this.entries(this.live(),before)
    return {messages:this.withExtras(page,false),olderCursor:page.more?page.first:null}
  }
  /** What he was told to remember, as pi-access keeps it: one line of JSON each. */
  private facts(){
    const file=z.object({facts:z.string().startsWith('/').optional()}).parse(JSON.parse(readText(join(this.resident.settings.agentDir,'access.json'))||'{}')).facts
    if(!file)return []
    const lines=readText(file).split('\n').flatMap(l=>{ try { const {at,fact}=JSON.parse(l); return typeof fact==='string'?[{at:Date.parse(at)||0,fact}]:[] } catch { return [] } })
    return lines.length?[{title:'What he remembers',content:lines.reverse().map(l=>'- '+l.fact.replace(/\s+/g,' ')).join('\n').slice(0,200_000),at:lines[0].at}]:[]
  }
  /** Only the rows that he has a source for. */
  async page(){
    const dir=this.resident.settings.agentDir
    const row=<T>(read:()=>T):PageRow<T>=>{ try { return {ok:true,value:read()} } catch { return {ok:false} } }
    const hours=interruptionHours(readText(join(dir,'AGENTS.md')))
    return {waiting:this.open().map(this.message).filter(waits),version:null,
      checkIns:row(()=>(JSON.parse(readText(join(dir,'routines','routines.json'))||'[]') as any[]).filter(r=>r.state==='active')
        .map(r=>({name:String(r.title),nextAt:Date.parse(r.next)||null})).sort((a,b)=>(a.nextAt??Infinity)-(b.nextAt??Infinity))),
      computer:this.o.screen?await this.o.screen.status().then(s=>s.state as string,()=>null):null,
      notes:row(()=>this.facts()),
      approvals:{ok:true as const,value:'auto' as const},
      ...(hours?{hours:{ok:true as const,value:hours}}:{})}
  }
}
const readText=(file:string)=>{ try { return readFileSync(file,'utf8') } catch(e:any){ if(e.code==='ENOENT')return ''; throw e } }
const pending=(b:AgentBlock)=>((b.kind==='approval'||b.kind==='question')&&b.state==='pending')||(b.kind==='unsupported'&&!!b.waiting)
const ended=(b:AgentBlock):AgentBlock=>{
  if(b.kind==='approval'||b.kind==='question')return {...b,state:'expired'}
  if(b.kind==='unsupported'){ const {waiting:_w,...rest}=b; return rest }
  return b
}
