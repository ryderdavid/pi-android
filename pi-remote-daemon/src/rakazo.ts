// Everything this daemon knows about Rakazo (openspec add-agent-chat). It speaks the connection Rakazo's
// own apps use, which is not a public API and may change with any release: keep every call, field name and
// quirk in this file. The calls are recorded in openspec/changes/add-agent-chat/rakazo-0.41.0.md.
import type { RequestCard } from './request-card.ts'
import type { Folded } from './folded-approval.ts'
import { z } from 'zod'
import { mendCards, readAnswer, withoutCards, type CardAnswer } from './agent-cards.ts'

/** The releases this build was tested with, by the revision and the web build Rakazo reports. */
const TESTED=[{name:'0.41.0',revision:'a581d7f9c894f74652ae522080fdf0af654a5c8c',build:'20261223052205'}]

/** [status] 0: Rakazo could not be reached. Never carries a request, a header or a body: errors get logged. */
export class RakazoError extends Error {
  readonly status:number
  constructor(status:number,call:string){ super('Rakazo '+call+' '+(status||'unreachable')); this.status=status }
}

// ---------------------------------------------------------------- what Rakazo sends

const id=z.string().min(1).max(200)
const run=z.object({id,status:z.string(),trigger:z.string().optional(),error:z.string().nullish(),
  startedAt:z.string().nullish(),completedAt:z.string().nullish(),createdAt:z.string()})
/** A block of a kind this build does not know must never cost the whole message. */
const block=z.looseObject({kind:z.string()})
const message=z.object({id:z.string(),seq:z.number(),role:z.enum(['user','bot','system']),blocks:z.array(block),
  runId:z.string().optional(),createdAt:z.string()})
const thread=z.object({threadId:id,cursor:z.number(),messages:z.array(message),olderCursor:z.number().nullable(),
  run:run.nullish(),activeRuns:z.array(run).default([]),computer:z.object({state:z.string()}).optional()})
const bot=z.object({id,spaceId:id,name:z.string(),threadId:id,unread:z.boolean().default(false),
  instructions:z.string().default(''),canEdit:z.boolean().optional(),archivedAt:z.string().nullish(),
  /** His own model. Both null: the account's main model. */
  modelProvider:z.string().nullish(),modelId:z.string().nullish()})
const event=z.object({type:z.string(),seq:z.number(),runId:z.string().optional(),createdAt:z.string().optional(),
  payload:z.record(z.string(),z.unknown()).default({})})
export type RakazoThread=z.infer<typeof thread>
export type RakazoBot=z.infer<typeof bot>
export type RakazoEvent=z.infer<typeof event>
type Block=z.infer<typeof block>

// ---------------------------------------------------------------- what the phone gets

export type CardState='pending'|'answered'|'approved'|'denied'|'expired'|'inactive'
/** What "always allow" would cover: this tool, the tools of this card, or reading one site. */
export type Standing={scope:'tool'|'tools'}|{scope:'site',site:string}
  /** Coding sessions in one project (openspec assistant-fixes-himself D2). Only the daemon's own card has it. */
  |{scope:'project',site:string}
export type AgentBlock=
  /** [links]: addresses in it that may be loaded without a tap. */
  |{kind:'text',text:string,links?:string[]}
  |{kind:'steps',notes:string[]}
  |{kind:'receipt',card:CardAnswer}
  |{kind:'question',runId:string,text:string,detail?:string,options:{id:string,label:string}[],state:CardState,answer?:string}
  /** A coding session he opened (openspec assistant-fixes-himself D7). */
  |{kind:'session',/** How it stands comes with the attention list, by this. */ id:string,label:string,workspaceId:string,sessionFile:string}
  /** Work that a specialist has (openspec assistant-crew). [report]: what follows came from there. */
  |{kind:'crew',id:string,who:string,label:string,state:string,report?:true,
     /** It came back to him, and he goes on with it himself: what it says is in the side conversation. */
     quiet?:true}
  /** What the assistant wrote to a specialist, in that conversation. */
  |{kind:'brief',text:string}
  |{kind:'approval',runId:string,effectId:string,title:string,facts:{label:string,value:string}[],body?:string,code?:boolean,
     /** The same, short and to unfold, for an app that knows it (openspec short-handoff-card). */
     folded?:Folded,
     /** A question about requests, with each value and how each ended (openspec draw-readable-approvals). */
     request?:RequestCard,
     approveLabel:string,denyLabel:string,state:CardState,standing?:Standing,
     /** The owner allowed it for good, as Rakazo recorded it. */
     always?:true}
  |{kind:'unsupported',label:string,type:string,waiting?:boolean}
  /** What the owner attached (openspec assistant-attachments): [file] names the upload, [detail] is its size. */
  |{kind:'file',type:'image'|'file',label:string,file:string,detail:string}
  |{kind:'note',note:'stopped'|'failed',text?:string}
  /** From here on somebody else has the word (openspec one-room). [keep]: it can be taken back, to this conversation, or to the assistant if empty. */
  |{kind:'turn',who:string,thread:string,why:'answered'|'asks'|'took'|'tapped'|'back',keep?:string}
export type AgentMessage={/** Set on what a specialist said, or the owner to it, in the shared thread (openspec one-room). */ who?:string,id:string,seq:number,role:'user'|'agent',at:number,runId?:string,blocks:AgentBlock[]}

const text=(v:unknown,limit=100_000)=>typeof v==='string'?v.slice(0,limit):''
const list=(v:unknown)=>Array.isArray(v)?v as any[]:[]
/** Rakazo escapes Markdown in the one-line titles of its cards. */
const plain=(v:unknown,limit=2000)=>text(v,limit).replace(/\\([\\!"#$%&'()*+,\-./:;<=>?@[\]^_`{|}~])/g,'$1').trim()

/** Blocks that only drive Rakazo's own screens. */
const SILENT=new Set(['meta','progress','thinking','feedback_receipt','delivery'])
/** Kinds the app names but does not draw. The label is what the block is about, if it says. */
const NAMED:Record<string,(b:any)=>unknown>={
  image:b=>b.name, file:b=>b.name, page:b=>b.title, chart:b=>b.spec?.title??b.title, app_connect:b=>b.name, connect:b=>b.name,
  computer:b=>b.text, voice_call:b=>b.title, call_request:b=>b.reason, phone_call:b=>b.toLabel, subagent:b=>b.name,
  child_bot:b=>b.name, cloud_agent:b=>b.title, skill_draft:b=>b.name, mcp_approval:b=>b.name, app:b=>b.tool,
  tool_question:b=>b.question?.message, routine_event:b=>b.name, handoff:b=>b.text, channel_message:b=>b.fromLabel,
  bot_message_sent:b=>b.toBotName, bot_message_received:b=>b.fromBotName,
}

/** Splits a detail of "Key: value" lines, as Rakazo writes it for connected apps, into facts and the rest. */
function facts(detail:string){
  const found:{label:string,value:string}[]=[]
  const lines=detail.split('\n')
  while(lines.length){
    const m=/^([A-Z][\w /-]{0,30}): (\S.{0,300})$/.exec(lines[0])
    if(!m)break
    found.push({label:m[1],value:m[2]}); lines.shift()
  }
  return {facts:found,body:lines.join('\n').trim()||undefined}
}

/** What Rakazo writes when its automatic check gave no answer. A real reason is kept word for word. */
const UNCHECKED:Record<string,string>={
  'Checker timed out.':'The automatic check took too long, so this needs your answer.',
  'Checker failed.':'The automatic check failed, so this needs your answer.',
  'Checker returned no decision.':'The automatic check gave no answer, so this needs yours.',
}
const explained=(detail:string)=>{
  const end=detail.indexOf('\n'), first=end<0?detail:detail.slice(0,end)
  return Object.hasOwn(UNCHECKED,first)?UNCHECKED[first]+(end<0?'':detail.slice(end)):detail
}

const at={kind:z.string(),ref:z.string().min(1)}
/** Strict: a key this build does not know may change what a step does. */
const browserStep=z.union([
  z.strictObject({...at,kind:z.literal('click')}),
  z.strictObject({...at,kind:z.enum(['fill','type']),text:z.string()}),
  z.strictObject({...at,kind:z.literal('upload'),paths:z.array(z.string()).min(1)}),
  z.strictObject({...at,kind:z.literal('fill_secret'),secret:z.string(),field:z.string()}),
  z.strictObject({...at,kind:z.literal('fill_code'),secret:z.string().optional()}),
])
/**
 * The steps of a browser approval in words (openspec readable-browser-approval), or null to show Rakazo's own
 * text: all steps are understood, or none is translated. A list that Rakazo cut off is no longer valid JSON.
 */
function browserSteps(b:any){
  if(plain(b.text)!=='Allow Browser act?')return null
  const m=/^(?:([^\n]*)\n)?Actions: (\[[^\n]*\])$/.exec(text(b.detail,20_000))
  if(!m)return null
  let raw:unknown
  try { raw=JSON.parse(m[2]) } catch { return null }
  const steps=z.array(browserStep).min(1).safeParse(raw)
  if(!steps.success)return null
  // Rakazo names a control only by its number on the page.
  const facts=steps.data.map(s=>{
    switch(s.kind){
      case 'click':return {label:'Click',value:'A control on his screen ('+s.ref+')'}
      case 'fill':return {label:'Fill in',value:s.text||'Nothing (clears the field)'}
      case 'type':return {label:'Type',value:s.text||'Nothing (clears the field)'}
      case 'upload':return {label:'Upload',value:s.paths.join('\n')}
      case 'fill_secret':return {label:'Fill in',value:s.field+' from the saved login “'+s.secret+'”'}
      case 'fill_code':return {label:'Fill in',value:s.secret===undefined?'A one-time code':'The code for the saved login “'+s.secret+'”'}
    }
  })
  return {title:'Allow these steps in his browser?',facts,body:m[1]?explained(m[1]):undefined}
}

const PAYS=/\b(pay\w*|purchas\w*|buy\w*|orders?|checkout|charges?|transfers?|wire|withdraw\w*|payouts?|refunds?|invoices?|donat\w*|tips?|subscribe|bids?|trades?|sell)\b/i
const spaced=(s:string)=>s.replace(/([a-z])([A-Z])/g,'$1 $2').replace(/[_.-]+/g,' ')
/**
 * The standing answer a card may offer, or null (openspec always-allow-ordinary-tools). Only answers known to
 * be about ordinary tools: never a payment, and nothing for a card this build does not know. Rakazo offers
 * "always" for a paid web request too; that one names a site without `anySite`, which only a plain fetch has.
 */
function standing(b:any):Standing|null{
  if(b.receipt||b.outgoingDraft||b.emailEnvelope||b.emailRecipients)return null
  const label=list(b.actions).find(a=>a?.id==='always')?.label
  if(typeof label!=='string')return null
  if(b.site!==undefined){
    const site=text(b.site,300)
    return b.anySite===true&&site&&label==='Always allow '+site?{scope:'site',site}:null
  }
  // The tool's name stands before the arrow. What follows is what it is given, which may mention anything.
  if(label==='Always allow this tool')return PAYS.test(spaced(plain(b.text).split('→')[0]))?null:{scope:'tool'}
  if(label==='Always allow these tools')return PAYS.test(spaced(plain(b.text)+' '+text(b.detail,20_000)))?null:{scope:'tools'}
  return null
}

function ask(b:any,runId:string|undefined,waiting:boolean):AgentBlock{
  const done=b.status==='answered'
  if(b.input==='secret'||b.credential||b.oneTimeCode)
    return {kind:'unsupported',type:'secret',label:plain(b.text,300),...(waiting&&!done?{waiting:true}:{})}
  const open:CardState=waiting?'pending':'inactive'
  if(b.approvalEffectId){
    const state:CardState=b.expired?'expired':done?(b.answer==='deny'?'denied':'approved'):open
    const label=(id:string)=>plain(list(b.actions).find(a=>a?.id===id)?.label,60)
    const draft=b.outgoingDraft?.values
    const shape=draft
      ?{facts:[...(draft.to?[{label:'To',value:text(draft.to,300)}]:[]),...(draft.replyTo?[{label:'Reply to',value:text(draft.replyTo,300)}]:[]),
          ...(draft.subject?[{label:'Subject',value:text(draft.subject,1000)}]:[])],body:[text(draft.body,20_000),plain(b.detail,4000)].filter(Boolean).join('\n\n')||undefined}
      :b.emailEnvelope
        ?{facts:[{label:'To',value:list(b.emailEnvelope.to).join(', ')},...(list(b.emailEnvelope.cc).length?[{label:'Cc',value:list(b.emailEnvelope.cc).join(', ')}]:[])],body:text(b.detail,20_000)||undefined}
        :b.detailFormat==='code'?{facts:[],body:text(b.detail,20_000)||undefined}:browserSteps(b)??facts(explained(text(b.detail,20_000)))
    const more=standing(b)
    return {kind:'approval',runId:runId??'',effectId:String(b.approvalEffectId),title:plain(b.text,600),...shape,
      ...(b.detailFormat==='code'&&!draft?{code:true}:{}),approveLabel:label('allow'),denyLabel:label('deny'),state,
      ...(more&&(state==='pending'||b.answer==='always')?{standing:more}:{}),...(more&&done&&!b.expired&&b.answer==='always'?{always:true as const}:{})}
  }
  const options=list(b.actions).filter(a=>typeof a?.id==='string').map(a=>({id:a.id as string,label:plain(a.label,300)}))
  const answer=done?options.find(o=>o.id===b.answer)?.label??plain(b.answer,2000):undefined
  return {kind:'question',runId:runId??'',text:text(b.text,8000),...(b.detail?{detail:text(b.detail,8000)}:{}),options,
    state:b.expired?'expired':done?'answered':open,...(answer?{answer}:{})}
}

/** One Rakazo message as the phone gets it, built from known fields only, or null when it shows nothing. */
function reduce(m:z.infer<typeof message>,waitingRuns:Set<string>,runningRuns:Set<string>):AgentMessage|null{
  // A message that woke the agent holds its whole prompt; Rakazo's own chat leaves it out as well.
  if(m.role==='system'||m.id.startsWith('progress:')||m.blocks.some(b=>b.kind==='delivery'))return null
  const blocks:AgentBlock[]=[]
  for(const b of m.blocks as (Block&Record<string,any>)[]){
    if(SILENT.has(b.kind))continue
    if(b.kind==='text'){
      const said=text(b.text), answer=m.role==='user'?readAnswer(said):null
      if(answer){ if('receipt' in answer)blocks.push({kind:'receipt',card:answer.receipt}) }
      else if(said.trim())blocks.push({kind:'text',text:m.role==='user'?said:mendCards(said)})
    }
    else if(b.kind==='card')blocks.push({kind:'text',text:list(b.lines).map(l=>'**'+plain(l?.k,200)+'** '+plain(l?.v,2000)).join('  \n')})
    else if(b.kind==='steps'){
      // A step is named after an internal tool ("Recall memory"). Only what he wrote about it is for the owner.
      const notes=list(b.steps).map(s=>text(s?.note,400).trim()).filter(Boolean)
      if(notes.length)blocks.push({kind:'steps',notes})
    }
    else if(b.kind==='ask')blocks.push(ask(b,m.runId,!!m.runId&&waitingRuns.has(m.runId)))
    else {
      const waiting=b.kind==='tool_question'&&b.status==='pending'&&!!m.runId&&runningRuns.has(m.runId)
        ||b.kind==='computer'&&!!m.runId&&waitingRuns.has(m.runId)
      blocks.push({kind:'unsupported',type:b.kind,label:plain(NAMED[b.kind]?.(b),300),...(waiting?{waiting:true}:{})})
    }
  }
  if(!blocks.length)return null
  return {id:m.id,seq:m.seq,role:m.role==='user'?'user':'agent',at:Date.parse(m.createdAt)||0,...(m.runId?{runId:m.runId}:{}),blocks}
}

const WORKING=new Set(['queued','leased','running'])
const WAITING=new Set(['waiting_input','waiting_takeover'])
export type AgentThread={threadId:string,cursor:number,messages:AgentMessage[],olderCursor:number|null,
  working:{runId:string,trigger?:string,since:number,running:boolean}|null,waitingRuns:string[],failed:{runId:string,error:string,at:number}|null,
  activity:string|null,writing:string,computer:string|null,
  /** Every run that has not ended. */
  active:string[]}

/** What the agent is doing, from the message Rakazo keeps for a run in progress. */
function live(t:RakazoThread){
  const blocks=t.messages.filter(m=>m.id.startsWith('progress:')).flatMap(m=>m.blocks) as any[]
  const status=blocks.findLast(b=>b.kind==='progress'&&b.activity)
  const step=blocks.findLast(b=>b.kind==='steps')?.steps?.at(-1)?.label
  return {activity:plain(status?.text,120)||plain(step,120)||null,
    writing:blocks.filter(b=>b.kind==='text'||(b.kind==='progress'&&!b.activity)).map(b=>text(b.text)).join('')}
}

export function reduceThread(t:RakazoThread):AgentThread{
  const waiting=new Set(t.activeRuns.filter(r=>WAITING.has(r.status)).map(r=>r.id))
  const running=new Set(t.activeRuns.filter(r=>WORKING.has(r.status)).map(r=>r.id))
  const work=t.activeRuns.find(r=>WORKING.has(r.status))
  const failed=t.run?.status==='failed'?t.run:null
  return {threadId:t.threadId,cursor:t.cursor,olderCursor:t.olderCursor,
    messages:t.messages.map(m=>reduce(m,waiting,running)).filter(m=>m!==null).sort((a,b)=>a.seq-b.seq),
    working:work?{runId:work.id,trigger:work.trigger,since:Date.parse(work.startedAt??work.createdAt),running:work.status==='running'}:null,
    waitingRuns:[...waiting],failed:failed?{runId:failed.id,error:plain(failed.error,300),at:Date.parse(failed.completedAt??failed.createdAt)}:null,
    ...(work?live(t):{activity:null,writing:''}),computer:t.computer?.state??null,
    active:t.activeRuns.map(r=>r.id)}
}

/** Tools that show or move something on his screen (openspec live-view-in-chat D1). */
export const drives=(e:RakazoEvent)=>e.type==='agent.tool.called'&&/^(browser_\w+|computer_\w+|open_path|launch_app)$/.test(text(e.payload.name,80))

/** What a stream event says about the text being written; null when it says nothing about it. */
export function reduceProgress(e:RakazoEvent):{activity?:string,append?:string,replace?:string}|null{
  if(e.type==='agent.tool.called'){
    const name=text(e.payload.name,80).replace(/[_.]+/g,' ').trim()
    return name&&name!=='ask user'?{activity:name[0].toUpperCase()+name.slice(1)}:null
  }
  if(e.type!=='thread.progress'||typeof e.payload.thinkingDelta==='string')return null
  if(e.payload.activity===true)return {activity:plain(e.payload.text,120)}
  if(typeof e.payload.delta==='string')return e.payload.reset===true?{replace:e.payload.delta}:{append:e.payload.delta}
  return {replace:text(e.payload.text)}
}

// ---------------------------------------------------------------- the agent's page

/** The models of the account: its main one, the connected accounts with their own model, and every name. */
export type RakazoModels={main:{provider:string,id:string}|null,accounts:{provider:string,id:string|null}[],catalog:Map<string,string>}

export type PageRow<T>={ok:true,value:T}|{ok:false}
export type AgentPage={
  checkIns:PageRow<{name:string,nextAt:number|null}[]>
  work:PageRow<{title:string,notes:string,parked:boolean}[]>
  notes:PageRow<{title:string,content:string,at:number}[]>
  files:PageRow<{count:number,more:boolean}>
  approvals:PageRow<'ask'|'auto'|'never'>
  hours:PageRow<{from:string,to:string}>
}
/** The agent's instructions are the only place its hours exist (design C9). */
export function interruptionHours(instructions:string):{from:string,to:string}|null{
  for(const line of withoutCards(instructions).split('\n')){
    if(!/proactive|interrupt/i.test(line))continue
    const m=/between (\d{1,2}):(\d{2}) and (\d{1,2}):(\d{2})/i.exec(line)
    if(m&&+m[1]<24&&+m[3]<24&&+m[2]<60&&+m[4]<60)return {from:m[1].padStart(2,'0')+':'+m[2],to:m[3].padStart(2,'0')+':'+m[4]}
  }
  return null
}

// ---------------------------------------------------------------- the client

export type RakazoVersion={name:string,tested:boolean}
/** His computer (openspec agent-live-view). `control`: who may act on the screen; `leaseId` when it is the owner. */
export type AgentComputer={state:'stopped'|'booting'|'running'|'suspended'|'error',control:'none'|'agent'|'owner'|'other',leaseId?:string,
  screen:boolean,width:number,height:number}
const computer=z.object({state:z.enum(['stopped','booting','running','suspended','error']),controlHolder:z.enum(['bot','user','none']),
  controlLeaseId:id.nullish(),screenAvailable:z.boolean(),runsOnUserMachine:z.boolean().optional(),screenWidth:z.number().int().positive(),screenHeight:z.number().int().positive()})
const reduceComputer=(c:z.infer<typeof computer>):AgentComputer=>({state:c.state,
  control:c.controlHolder==='none'?'none':c.controlHolder==='bot'?'agent':c.controlLeaseId?'owner':'other',
  ...(c.controlLeaseId&&c.controlHolder==='user'?{leaseId:c.controlLeaseId}:{}),
  screen:c.screenAvailable&&!c.runsOnUserMachine,width:c.screenWidth,height:c.screenHeight})
/** The only addresses a screen may have: Rakazo's own viewer behind an encrypted pass (design D1). */
const SCREEN_PATH=/^\/novnc\/session\/(view|control)\/\d+\.[A-Za-z0-9_-]+\/[A-Za-z0-9_.-]+\.html$/
export type RakazoTarget={apiUrl:string,webUrl:string,spaceId:string,botId:string}

const TIMEOUT_MS=20_000
/** A computer that was stopped is built again from its last save. */
const WAKE_MS=120_000
/** Rakazo sends a heartbeat after 20 s of silence. */
const SILENCE_MS=60_000

export class RakazoClient {
  private readonly target:RakazoTarget
  private readonly token:string
  private build:string|null=null
  constructor(target:RakazoTarget,token:string){ this.target=target; this.token=token }

  private async open(call:string,input:unknown,signal:AbortSignal){
    let answer:Response
    try {
      answer=await fetch(this.target.apiUrl+'/rpc/'+call,{method:'POST',redirect:'error',signal,
        headers:{'content-type':'application/json',authorization:'Bearer '+this.token,...(this.target.spaceId?{'x-rakazo-space-id':this.target.spaceId}:{})},
        body:JSON.stringify({json:input})})
    } catch { throw new RakazoError(0,call) }
    this.build=answer.headers.get('x-rakazo-build')??this.build
    if(!answer.ok){ await answer.body?.cancel().catch(()=>{}); throw new RakazoError(answer.status,call) }
    return answer
  }
  private async call<T>(name:string,input:unknown,shape:z.ZodType<T>,ms=TIMEOUT_MS):Promise<T>{
    const answer=await this.open(name,input,AbortSignal.timeout(ms))
    let body:unknown
    try { body=JSON.parse(await answer.text()).json } catch { throw new RakazoError(0,name) }
    const parsed=shape.safeParse(body)
    // 502: an answer this build does not understand, which is what an untested release looks like.
    if(!parsed.success)throw new RakazoError(502,name)
    return parsed.data
  }
  private get botId(){ return {botId:this.target.botId} }

  /** Rakazo names its revision only to callers on this Mac, and a build id on every answer. */
  async version():Promise<RakazoVersion>{
    let revision:string|undefined
    try {
      const answer=await fetch(this.target.apiUrl+'/internal/health',{redirect:'error',signal:AbortSignal.timeout(5000)})
      if(answer.ok)revision=z.object({revision:z.string().max(80).nullish()}).parse(await answer.json()).revision??undefined
    } catch {}
    const known=TESTED.find(t=>revision?t.revision===revision:t.build===this.build)
    if(known)return {name:known.name,tested:true}
    return {name:revision?.slice(0,12)??(this.build?'build '+this.build:'unknown'),tested:false}
  }
  bot(){ return this.call('bots/get',this.botId,bot) }
  /** Changes his instructions, unless somebody else did meanwhile: then it throws and nothing is overwritten. */
  async instruct(before:string,after:string){ await this.call('bots/update',{...this.botId,instructions:after,expectedInstructions:before},z.unknown()) }
  /** Every agent the account can use, in all its spaces. */
  async agents(){
    const {spaces}=await this.call('spaces/list',{},z.object({spaces:z.array(z.object({id,bots:z.array(z.object({id,name:z.string()}))}))}))
    return spaces.flatMap(s=>s.bots.map(b=>({id:b.id,spaceId:s.id,name:b.name})))
  }
  thread(){ return this.call('threads/get',this.botId,thread) }
  async older(before:number):Promise<{messages:AgentMessage[],olderCursor:number|null}>{
    const page=await this.call('threads/messages',{...this.botId,before},z.object({messages:z.array(message),olderCursor:z.number().nullable()}))
    const none=new Set<string>()
    return {messages:page.messages.map(m=>reduce(m,none,none)).filter(m=>m!==null),olderCursor:page.olderCursor}
  }
  /** Cards that still wait but are older than the first page of the conversation. */
  async waiting(shown:Set<string>,waitingRuns:string[]):Promise<AgentMessage[]>{
    const {runs}=await this.call('runs/list',{filter:'active',status:'waiting_input'},z.object({runs:z.array(z.object({runId:id,botId:id,waitingMessageId:id.optional()}))}))
    const out:AgentMessage[]=[]
    for(const r of runs){
      if(r.botId!==this.target.botId||!r.waitingMessageId||shown.has(r.waitingMessageId)||out.length>=10)continue
      const page=await this.call('threads/messages',{...this.botId,around:{messageId:r.waitingMessageId}},z.object({messages:z.array(message)}))
      const found=page.messages.find(m=>m.id===r.waitingMessageId)
      const card=found&&reduce(found,new Set([...waitingRuns,r.runId]),new Set())
      if(card)out.push(card)
    }
    return out
  }
  /** Sending the same [nonce] again returns the first send and saves nothing. */
  async send(threadId:string,nonce:string,body:string){
    return this.call('threads/send',{...this.botId,text:body,clientNonce:nonce,expectedThreadId:threadId},z.object({seq:z.number(),runId:id.optional()}))
  }
  /** His own model, or null for the account's main one. A run reads it when it starts. */
  async setModel(model:{provider:string,id:string}|null){
    await this.call('bots/update',{...this.botId,modelProvider:model?.provider??null,modelId:model?.id??null},z.unknown())
  }
  /** The model that checks actions for the whole account, or null for this Mac's (openspec checker-follows-model). */
  async checker(){
    const {primary}=await this.call('models/role',{role:'approval'},z.object({primary:z.object({provider:z.string(),modelId:z.string()}).nullish()}))
    return primary?{provider:primary.provider,id:primary.modelId}:null
  }
  async setChecker(model:{provider:string,id:string}|null){
    await this.call('models/setRole',{role:'approval',primary:model&&{provider:model.provider,modelId:model.id}},z.unknown())
  }
  async models():Promise<RakazoModels>{
    const choice=z.object({provider:z.string(),modelId:z.string()}).nullish()
    const [role,accounts,all]=await Promise.all([
      this.call('models/role',{role:'main'},z.object({primary:choice,deploymentPrimary:choice})),
      this.call('models/credentials',{},z.array(z.object({provider:z.string(),modelId:z.string().nullish()}))),
      this.call('models/list',{},z.array(z.object({provider:z.string(),id:z.string(),label:z.string()}))),
    ])
    const main=role.primary??role.deploymentPrimary
    return {main:main?{provider:main.provider,id:main.modelId}:null,accounts:accounts.map(a=>({provider:a.provider,id:a.modelId??null})),
      catalog:new Map(all.map(m=>[m.provider+'/'+m.id,m.label]))}
  }
  async stop(){ await this.call('threads/stop',this.botId,z.unknown()) }
  /** Deletes the conversation for good and stops what runs in it. Notes, files and routines stay. */
  async clear(){ await this.call('threads/clear',this.botId,z.unknown()) }
  async computer(){ return reduceComputer(await this.call('computer/status',this.botId,computer)) }
  async wake(){ return reduceComputer(await this.call('computer/boot',this.botId,computer,WAKE_MS)) }
  /** Where his screen can be seen, or null while it cannot. Control needs the lease; without one Rakazo ignores every touch. */
  async screen(leaseId?:string):Promise<string|null>{
    const {url}=await this.call('computer/screenUrl',{...this.botId,...(leaseId?{controlLeaseId:leaseId}:{viewOnly:true})},z.object({url:z.string().nullable()}))
    if(!url)return null
    const at=URL.canParse(url)?new URL(url):null, kind=at&&SCREEN_PATH.exec(at.pathname)?.[1]
    if(!at||kind!==(leaseId?'control':'view'))throw new RakazoError(502,'computer/screenUrl')
    return this.target.webUrl+at.pathname+at.search
  }
  /** Takes the screen from him, or renews the owner's own lease. */
  async takeScreen(){ return (await this.call('computer/takeover',this.botId,z.object({leaseId:id}))).leaseId }
  /** Throws 409 when [leaseId] has ended. */
  async keepScreen(leaseId?:string,used=false){ await this.call('computer/heartbeat',{...this.botId,...(leaseId?{controlLeaseId:leaseId,userInput:used}:{})},z.unknown()) }
  /** Gives the screen back. With [answer] it also answers his request, and throws 409 when he no longer waits. */
  async giveScreen(leaseId?:string,answer?:{reason:'done'|'skipped',runId:string}){ await this.call('computer/release',{...this.botId,...(leaseId?{leaseId}:{}),...answer},z.unknown()) }
  /** Throws 409 when the card is answered, expired, or [effectId] is no longer the action it asks about. */
  async answer(threadId:string,card:{messageId:string,runId:string,effectId?:string,answer:string}){
    await this.call('threads/answer',{...this.botId,expectedThreadId:threadId,messageId:card.messageId,runId:card.runId,answer:card.answer,
      ...(card.effectId?{approvalEffectId:card.effectId}:{})},z.unknown())
  }
  async markRead(seq:number){ await this.call('threads/markRead',{...this.botId,displayedSeq:seq},z.unknown()) }

  async page():Promise<AgentPage>{
    // One part Rakazo cannot answer must not hide the others. A rejected session is not such a part.
    const row=async<T>(work:Promise<T|null>):Promise<PageRow<T>>=>{
      try { const value=await work; return value===null?{ok:false}:{ok:true,value} }
      catch(e){ if(e instanceof RakazoError&&(e.status===401||e.status===0))throw e; return {ok:false} }
    }
    const at=(s:string|null|undefined)=>s?Date.parse(s)||null:null
    const [checkIns,work,notes,files,approvals,hours]=await Promise.all([
      row(this.call('routines/list',this.botId,z.array(z.object({name:z.string(),active:z.boolean(),nextRunAt:z.string().nullish()})))
        .then(r=>r.filter(x=>x.active).map(x=>({name:x.name.slice(0,200),nextAt:at(x.nextRunAt)})).sort((a,b)=>(a.nextAt??Infinity)-(b.nextAt??Infinity)))),
      row(this.call('scratchpad/list',this.botId,z.array(z.object({title:z.string(),notes:z.string(),status:z.string()})))
        .then(r=>r.filter(x=>x.status!=='done').map(x=>({title:x.title,notes:x.notes,parked:x.status==='parked'})))),
      row(this.call('memory/list',this.botId,z.array(z.object({path:z.string(),content:z.string(),updatedAt:z.string()})))
        // A new agent's memory holds only its own name as a heading.
        .then(r=>r.filter(x=>x.content.replace(/^# .*\n?/,'').trim()).map(x=>({title:x.path.replace(/\.md$/i,''),content:x.content.slice(0,200_000),at:at(x.updatedAt)??0})))),
      row(this.call('artifacts/listSpace',{...this.botId,madeByBots:true,limit:60},z.object({items:z.array(z.unknown()),nextCursor:z.string().nullable()}))
        .then(r=>({count:r.items.length,more:r.nextCursor!==null}))),
      row(this.call('autoReview/get',{},z.object({mode:z.enum(['ask','auto','never'])})).then(r=>r.mode)),
      row(this.bot().then(b=>interruptionHours(b.instructions))),
    ])
    return {checkIns,work,notes,files,approvals,hours}
  }

  /** Every event after [cursor], until the stream ends or [signal] stops it. */
  async *follow(cursor:number,signal:AbortSignal):AsyncGenerator<RakazoEvent>{
    const quiet=new AbortController()
    let timer=setTimeout(()=>quiet.abort(),SILENCE_MS)
    try {
      const answer=await this.open('threads/subscribe',{...this.botId,cursor},AbortSignal.any([signal,quiet.signal]))
      let rest=''
      const decoder=new TextDecoder()
      for await(const chunk of answer.body!){
        clearTimeout(timer); timer=setTimeout(()=>quiet.abort(),SILENCE_MS)
        rest+=decoder.decode(chunk as Uint8Array,{stream:true})
        const frames=rest.split(/\r?\n\r?\n/); rest=frames.pop()!
        for(const frame of frames){
          const lines=frame.split(/\r?\n/)
          const data=lines.filter(l=>l.startsWith('data:')).map(l=>l.slice(5).trimStart()).join('\n')
          const kind=lines.find(l=>l.startsWith('event:'))?.slice(6).trim()
          if(kind==='error'){
            let status=0
            try { status=JSON.parse(data).json?.status??0 } catch {}
            throw new RakazoError(status,'threads/subscribe')
          }
          if(kind==='done')return
          if(!data)continue
          let parsed
          try { parsed=event.safeParse(JSON.parse(data).json) } catch { continue }
          if(parsed.success&&parsed.data.type!=='heartbeat')yield parsed.data
        }
      }
    } catch(e){
      if(signal.aborted)return
      throw e instanceof RakazoError?e:new RakazoError(0,'threads/subscribe')
    } finally { clearTimeout(timer) }
  }
}

/** Exchanges a password for a session. The password is used once and kept nowhere. */
export async function rakazoSignIn(apiUrl:string,webUrl:string,email:string,password:string):Promise<string>{
  let answer:Response
  try {
    answer=await fetch(apiUrl+'/api/auth/sign-in/email',{method:'POST',redirect:'error',signal:AbortSignal.timeout(TIMEOUT_MS),
      // Rakazo refuses a sign-in that does not name one of its own addresses.
      headers:{'content-type':'application/json',origin:webUrl,'user-agent':'Pi Studio daemon'},body:JSON.stringify({email,password})})
  } catch { throw new RakazoError(0,'sign-in') }
  if(!answer.ok)throw new RakazoError(answer.status,'sign-in')
  const token=z.object({token:z.string().min(20).max(4096)}).safeParse(await answer.json().catch(()=>null))
  if(!token.success)throw new RakazoError(502,'sign-in')
  return token.data.token
}
