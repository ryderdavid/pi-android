// One signed-in connection to the owner's agent, kept up by the daemon and shown to every phone (openspec
// add-agent-chat). Rakazo owns the conversation: this only mirrors it. The live stream says that something
// changed; messages and their order always come from the snapshot (design C5), so a dropped connection can
// neither repeat a message nor reorder one.
import type { CrewMember, CrewThread } from './crew.ts'
import { RakazoClient, RakazoError, drives, reduceProgress, reduceThread, type AgentMessage, type AgentPage, type AgentThread, type RakazoBot, type RakazoEvent, type RakazoVersion } from './rakazo.ts'
import { judgeReply } from './attention.ts'
import { answerText, errorText, withCards, type CardAnswer, type CardCall, type CardResult } from './agent-cards.ts'
import { checkerFor, isOver, modelKey, offered, readCheckers, readOnce, splitKey, writeCheckers, writeOnce, type AgentModel, type Once } from './agent-model.ts'
import { filesStamp, readSettings, readState, readToken, writeState, type AgentSettings, type AgentState } from './agent-config.ts'

export type LinkState='connecting'|'live'|'unreachable'|'signed_out'
export type AgentMood='idle'|'working'|'needs_you'|'failed'
/** What the agent wants from the owner, for the attention list. `unprompted`: he spoke first (design C8). */
export type AgentAttention={kind:'question'|'answer'|'failed'|'done',at:number,text:string,unprompted:boolean}
/** `engine`: 'pi' when he is a Pi session of this daemon (openspec run-assistant-on-pi D12). */
export type AgentSummary={engine?:'pi',files?:true,id:string,name:string,link:LinkState,mood:AgentMood,preview:string,at:number,seq:number,unread:boolean,artwork:string|null,attention:AgentAttention|null}
/** `now`: the Mac's clock, for the phone to judge how long ago something was. */
/** `over`: messages, by the phone's names, that have ended without being in the conversation. The phone need not wait to see them. */
export type AgentView={kind:'agent',engine?:'pi',over?:string[],now:number,id:string,name:string,link:LinkState,mood:AgentMood,version:RakazoVersion|null,openUrl:string,
  activity:string|null,writing:string,unread:boolean,unprompted:boolean,finishedLongAt:number|null,stopping:boolean,
  messages:AgentMessage[],waiting:AgentMessage[],olderCursor:number|null,artwork:string|null,
  /** Who has the word: a conversation and whose it is, both empty for the assistant (openspec one-room). */
  room?:{thread:string,who:string},
  /** This daemon can clear the conversation (openspec clear-agent-chat). */
  canClear?:true,
  /** This daemon can show his screen (openspec agent-live-view). */
  screen?:true,
  /** He takes files with a message (openspec assistant-attachments D4). */
  files?:true,
  /** This daemon lists what he made (openspec made-things-gallery D4). */
  made?:true,
  /** The run that is using his screen, or was just now (openspec live-view-in-chat). */
  driving:string|null,
  /** What he thinks with, or null when there is nothing to choose (openspec agent-mail-and-model). */
  model:AgentModel|null
  /** The specialists and what they have (openspec assistant-crew). */
  crew?:{members:CrewMember[],threads:CrewThread[]}
  /** The card of the coding sessions, wherever it stands (openspec coding-sessions-card D5). It is among the messages too. */
  card?:AgentMessage|null
  /** Set when this is the side conversation of a specialist and not his own. */
  thread?:{id:string,who:string,title:string,state:string,role:string,captain:string}}
export type AgentLive={kind:'live',activity:string|null,writing:string}

/** From when finished work is worth a celebration (design C10). */
export const LONG_WORK_MS=120_000
const TEACH_AGAIN_MS=600_000
/** How long his screen stays worth showing after he last used it, and while he waits for the owner. */
export const DRIVE_LINGER_MS=180_000
const DRIVE_WAIT_MS=1_800_000
export const clip=(s:string,n:number)=>{const t=s.replace(/\s+/g,' ').trim();return t.length>n?t.slice(0,n-1)+'…':t}
/** Everything a message says, for the rule that decides whether it asks something. */
const said=(m:AgentMessage)=>m.blocks.flatMap(b=>b.kind==='text'?[b.text]:[]).join('\n\n')
/** A line for a preview or a notification. Never the source of a card. */
export const words=(m:AgentMessage)=>{
  for(const b of m.blocks){
    if(b.kind==='text'){
      const line=judgeReply(b.text).text||/"(?:title|question)"\s*:\s*"([^"]{1,200})"/.exec(b.text)?.[1]
      if(line)return line
    }
    if(b.kind==='receipt')return b.card.summary
    if(b.kind==='question')return b.text
    if(b.kind==='approval')return b.title
    if((b.kind==='unsupported'||b.kind==='file')&&b.label)return b.label
  }
  for(const b of m.blocks)if(b.kind==='crew')return b.label
  return ''
}
export const waits=(m:AgentMessage)=>m.blocks.some(b=>((b.kind==='question'||b.kind==='approval')&&b.state==='pending')||(b.kind==='unsupported'&&b.waiting))

const ownModelOf=(bot:RakazoBot)=>bot.modelProvider&&bot.modelId?modelKey({provider:bot.modelProvider,id:bot.modelId}):null

export class AgentLink {
  private readonly dir:string
  private readonly out:{view(frame:AgentView):void,live(frame:AgentLive):void,summary():void}
  private readonly artwork:()=>string|null
  private readonly retryMs:number
  private settings:AgentSettings|null=null
  private client:RakazoClient|null=null
  private link:LinkState='connecting'
  private version:RakazoVersion|null=null
  private name=''
  private unread=false
  private thread:AgentThread|null=null
  private waiting:AgentMessage[]=[]
  private activity:string|null=null
  private writing=''
  private state:AgentState
  private finishedLongAt:number|null=null
  private stopping=false
  private teachAgain=0
  private readonly triggers=new Map<string,string>()
  /** Runs seen at work. One that was only queued is replaced by a newer message, not stopped. */
  private readonly atWork=new Set<string>()
  /** Progress newer than the last snapshot, applied again on top of an older one. */
  private recent:RakazoEvent[]=[]
  private readonly life=new AbortController()
  private reading:Promise<void>|null=null
  private readAgain=false
  private liveTimer:NodeJS.Timeout|undefined
  private drove:{runId:string,at:number}|null=null
  private driveTimer:NodeJS.Timeout|undefined
  private readonly lingerMs:number
  private waker:(()=>void)|undefined
  private models:ReturnType<typeof offered>=null
  private modelsRead=0
  /** The model Rakazo has for him, as "provider/id"; null for the account's main one. */
  private ownModel:string|null=null
  private once:Once|null=null
  /** The checker that was last seen to fit his model; undefined until then. */
  private checker:string|null|undefined
  /** One change of his model at a time. */
  private modelTurn:Promise<unknown>=Promise.resolve()

  constructor(dir:string,out:AgentLink['out'],artwork:()=>string|null,retryMs=1000,lingerMs=DRIVE_LINGER_MS){
    this.dir=dir; this.out=out; this.artwork=artwork; this.retryMs=retryMs; this.lingerMs=lingerMs; this.state=readState(dir); this.once=readOnce(dir)
  }
  start(){ void this.run() }
  close(){ this.life.abort(); clearTimeout(this.liveTimer); clearTimeout(this.driveTimer); this.waker?.() }
  get configured(){ return !!this.settings }

  // -------------------------------------------------------------- the connection

  private sleep(ms:number){
    return new Promise<void>(done=>{
      const timer=setTimeout(end,ms), self=this
      function end(){ clearTimeout(timer); self.waker=undefined; done() }
      this.waker=end
    })
  }
  /** Waits until the owner runs the setup command. Looks only at the files, never at Rakazo. */
  private async filesChanged(from:string){
    while(!this.life.signal.aborted&&filesStamp(this.dir)===from)await this.sleep(Math.min(3000,this.retryMs*3))
  }
  private set(link:LinkState){ if(link!==this.link){ this.link=link; this.publish() } }

  private async run(){
    let failures=0
    while(!this.life.signal.aborted){
      const stamp=filesStamp(this.dir)
      let settings:AgentSettings|null=null, token:string|null=null
      try { settings=readSettings(this.dir); token=settings&&readToken(this.dir) }
      catch(e){ console.warn('agent settings:',(e as Error).message.slice(0,200)) }
      if(settings?.botId!==this.settings?.botId){ this.thread=null; this.waiting=[]; this.name=''; this.models=null; this.modelsRead=0; this.ownModel=null; this.checker=undefined }
      this.settings=settings
      if(!settings||!token){
        this.client=null; this.link=settings?'signed_out':'connecting'; this.publish()
        await this.filesChanged(stamp); continue
      }
      const client=this.client=new RakazoClient(settings,token)
      const stream=new AbortController(), stop=()=>stream.abort()
      this.life.signal.addEventListener('abort',stop,{once:true})
      const changed=setInterval(()=>{ if(filesStamp(this.dir)!==stamp)stream.abort() },5000)
      // Read state changes elsewhere are not on the conversation's stream.
      const poll=setInterval(()=>void this.refreshBot(client).catch(()=>{}),30_000)
      try {
        await this.read(client)
        this.version=await client.version()
        await this.readModels(client)
        if(this.link==='signed_out'||this.link!=='live')this.set('live'); else this.publish()
        failures=0
        for await(const e of client.follow(this.thread!.cursor,stream.signal))this.take(client,e)
      } catch(e){
        if(e instanceof RakazoError&&e.status===401){
          console.warn('agent: Rakazo needs a new sign-in')
          this.set('signed_out')
          clearInterval(changed); clearInterval(poll)
          await this.filesChanged(stamp); continue
        }
        // A stream that merely ended is reopened at once; only failing to get back in is news.
        if(failures++>0)this.set('unreachable')
      } finally { clearInterval(changed); clearInterval(poll); this.life.signal.removeEventListener('abort',stop); stream.abort() }
      if(!this.life.signal.aborted&&filesStamp(this.dir)===stamp)
        await this.sleep(Math.min(this.retryMs*2**Math.min(failures,5),30_000)*(0.75+Math.random()/2))
    }
  }

  // -------------------------------------------------------------- reading

  private async refreshBot(client:RakazoClient){
    const bot=await client.bot()
    if(client!==this.client)return
    void this.teach(client,bot)
    void this.readModels(client).then(()=>this.settle(client)).then(()=>this.alone(()=>this.checkAlong(client,true)))
    const own=ownModelOf(bot), changed=bot.unread!==this.unread||bot.name!==this.name||own!==this.ownModel
    this.ownModel=own
    this.unread=bot.unread; this.name=bot.name
    if(changed)this.publish()
  }
  /** Keeps him able to answer with cards (openspec agent-rich-replies). Never more than one write in ten minutes. */
  private async teach(client:RakazoClient,bot:RakazoBot){
    if(Date.now()<this.teachAgain||bot.canEdit===false)return
    const next=withCards(bot.instructions)
    if(next.text===null){
      if(next.noRoom){ this.teachAgain=Date.now()+3_600_000; console.warn('agent: no room for the cards in his instructions') }
      return
    }
    this.teachAgain=Date.now()+TEACH_AGAIN_MS
    try { await client.instruct(bot.instructions,next.text); console.info('agent: his instructions now include the cards') }
    catch(e){ console.warn('agent: cards not added,',(e as Error).message) }
  }
  /** Reads the conversation. Calls that arrive while one is running share a second read after it. */
  private read(client:RakazoClient):Promise<void>{
    if(this.reading){ this.readAgain=true; return this.reading }
    this.reading=(async()=>{
      try {
        do {
          this.readAgain=false
          const [raw,bot]=await Promise.all([client.thread(),client.bot()])
          const thread=reduceThread(raw)
          const shown=new Set(thread.messages.map(m=>m.id))
          const missing=thread.waitingRuns.some(r=>!thread.messages.some(m=>m.runId===r&&waits(m)))
          const waiting=missing?await client.waiting(shown,thread.waitingRuns):[]
          if(client!==this.client)return
          this.adopt(thread)
          void this.teach(client,bot)
          this.waiting=waiting; this.unread=bot.unread; this.name=bot.name; this.ownModel=ownModelOf(bot); this.once=readOnce(this.dir)
          this.publish()
          void this.settle(client).then(()=>this.alone(()=>this.checkAlong(client)))
        } while(this.readAgain)
      } finally { this.reading=null }
    })()
    return this.reading
  }
  // -------------------------------------------------------------- what he thinks with

  /** The names change with a release or a new account, so once an hour is enough. */
  private async readModels(client:RakazoClient){
    if(Date.now()-this.modelsRead<3_600_000)return
    this.modelsRead=Date.now()
    try { const models=offered(this.dir,await client.models()); if(client===this.client){ this.models=models; this.publish(); void this.alone(()=>this.checkAlong(client)) } }
    catch(e){ this.modelsRead=Date.now()-3_570_000; console.warn('agent models:',(e as Error).message.slice(0,200)) }
  }
  private alone<T>(work:()=>Promise<T>):Promise<T>{
    const next=this.modelTurn.then(work,work)
    this.modelTurn=next.catch(()=>{})
    return next
  }
  /** Back to the Mac once the reply has ended. Tried again at every snapshot until Rakazo has done it. */
  private settle(client:RakazoClient):Promise<void>{
    if(!this.once)return Promise.resolve()
    return this.alone(async()=>{
      const once=this.once=readOnce(this.dir)
      if(!once||!this.thread||client!==this.client||!isOver(once,this.thread,Date.now()))return
      await this.back(client,once)
    }).catch(e=>{ console.warn('agent: still on the cloud model,',(e as Error).message) })
  }
  /**
   * Keeps the model that checks his actions where his own model is (openspec checker-follows-model). Never
   * throws: without it Rakazo checks with this Mac's model or asks the owner. [again]: also look if it changed.
   */
  private async checkAlong(client:RakazoClient,again=false){
    if(!this.models||client!==this.client)return
    const want=checkerFor(this.ownModel)
    if(!again&&want===this.checker)return
    try {
      const at=await client.checker(), now=at&&modelKey(at), own=readCheckers(this.dir)
      // Somebody chose another one in Rakazo.
      if(now!==want&&(now===null||own.includes(now))){
        // On disk first, so that a daemon that stops in between still knows it as its own.
        if(want)writeCheckers(this.dir,now?[now,want]:[want])
        await client.setChecker(want?splitKey(want):null)
        writeCheckers(this.dir,want?[want]:[])
      }
      this.checker=want
    } catch(e){ this.checker=undefined; console.warn('agent: the checker did not follow his model,',(e as Error).message) }
  }
  /** Leaves a model alone that somebody chose in Rakazo meanwhile. */
  private async back(client:RakazoClient,once:Once){
    if(ownModelOf(await client.bot())===once.choice)await client.setModel(null)
    writeOnce(this.dir,null); this.once=null
    this.ownModel=ownModelOf(await client.bot())
    await this.checkAlong(client)
    this.publish()
  }
  private pick(key:string){
    if(!this.models?.choices.some(c=>c.id===key))throw new RakazoError(422,'model')
    return splitKey(key)
  }
  /** Sends one message with a cloud model. Never with another one: what cannot be set is not sent. */
  private sendWith(client:RakazoClient,threadId:string,nonce:string,text:string,key:string){ return this.alone(async()=>{
    const model=this.pick(key)
    await this.read(client)
    // The same message again, because the answer to the first try was lost.
    const again=this.once?.nonce===nonce?this.once:null
    // It joins the reply he is writing, whose model is settled, or the owner stays in the cloud anyway.
    if(this.thread?.working||(this.ownModel&&!this.once)){
      const sent=await client.send(threadId,nonce,text)
      if(again)this.heard(again,sent)
      return {...sent,joined:this.ownModel!==key}
    }
    const once:Once={choice:key,nonce,at:Date.now(),runId:null,seq:null}
    writeOnce(this.dir,once); this.once=once
    try { await client.setModel(model); this.ownModel=key; this.publish() }
    catch(e){ await this.undo(client,once,e); throw e }
    await this.checkAlong(client)
    try {
      const sent=await client.send(threadId,nonce,text)
      this.heard(once,sent)
      return {...sent,joined:false}
    } catch(e){ await this.undo(client,once,e); throw e }
  }) }
  private heard(once:Once,sent:{seq:number,runId?:string}){
    this.once={...once,seq:sent.seq,runId:sent.runId??null}
    writeOnce(this.dir,this.once)
  }
  /** After an answer that was a refusal. Without any answer the message may have arrived: `isOver` decides later. */
  private async undo(client:RakazoClient,once:Once,e:unknown){
    if(!(e instanceof RakazoError)||![400,404,409,413,422].includes(e.status))return
    await this.back(client,once).catch(()=>{})
  }
  /** Uses a cloud model until the owner switches back, or the Mac's again. */
  use(key:string|null){ return this.act(client=>this.alone(async()=>{
    const model=key===null?null:this.pick(key)
    await client.setModel(model)
    writeOnce(this.dir,null); this.once=null; this.ownModel=key
    await this.checkAlong(client)
    this.publish()
  })) }
  private model():AgentModel|null{
    if(!this.models)return null
    const {here,choices}=this.models, key=this.ownModel
    // A model of this Mac that was chosen for him by name is still this Mac.
    const now=key&&!key.startsWith('local/')?choices.find(c=>c.id===key)??{id:key,name:splitKey(key).id,by:splitKey(key).provider}:null
    return {here,now,once:!!now&&this.once?.choice===key,choices}
  }

  private adopt(next:AgentThread){
    const before=this.thread?.working
    if(before&&before.runId!==next.working?.runId)this.finished(before.runId,before.since,next)
    if(next.working?.trigger)this.triggers.set(next.working.runId,next.working.trigger)
    if(next.working?.running)this.atWork.add(next.working.runId)
    this.thread=next
    this.activity=next.activity; this.writing=next.writing
    this.recent=next.working?this.recent.filter(e=>e.seq>next.cursor):[]
    for(const e of this.recent)this.progress(e)
    if(!next.working)this.stopping=false
  }
  private finished(runId:string,since:number,next:AgentThread){
    if(next.failed?.runId===runId||this.state.stopped.some(s=>s.runId===runId)||next.waitingRuns.includes(runId))return
    if(Date.now()-since>=LONG_WORK_MS)this.finishedLongAt=Date.now()
  }

  private progress(e:RakazoEvent){
    const live=reduceProgress(e)
    if(!live)return false
    if(live.activity!==undefined)this.activity=live.activity||null
    if(live.replace!==undefined)this.writing=live.replace
    if(live.append!==undefined)this.writing=(this.writing+live.append).slice(0,100_000)
    return true
  }
  private take(client:RakazoClient,e:RakazoEvent){
    if(e.runId&&drives(e))this.drive(e.runId,Date.parse(e.createdAt??'')||Date.now())
    // The snapshot already holds everything up to its cursor.
    if(e.seq<=(this.thread?.cursor??-1))return
    if(this.progress(e)){
      if(this.recent.push(e)>2000)this.recent.shift()
      this.liveTimer??=setTimeout(()=>{ this.liveTimer=undefined; this.out.live({kind:'live',activity:this.activity,writing:this.writing}) },50)
      return
    }
    if(e.type==='run.started'&&e.runId){
      if(this.triggers.size>500){ this.triggers.clear(); this.atWork.clear() }
      this.atWork.add(e.runId)
      if(typeof e.payload.trigger==='string')this.triggers.set(e.runId,e.payload.trigger)
    }
    // The lines about stopped runs belong to the conversation that is gone.
    if(e.type==='thread.cleared'){ this.finishedLongAt=null; this.drove=null; if(this.state.stopped.length)this.keep({...this.state,stopped:[]}) }
    if(e.type==='run.cancelled'&&e.runId)this.noteStopped(e.runId,Date.parse(e.createdAt??'')||Date.now())
    if(/^(thread\.(message\.|cleared|ask|choice)|run\.|computer\.)/.test(e.type))
      void this.read(client).catch(error=>{ if(!(error instanceof RakazoError))console.warn('agent read:',(error as Error).message) })
  }
  private drive(runId:string,at:number){
    const before=this.driving()
    this.drove={runId,at}
    if(this.driving()!==before)this.publish()
  }
  /** Says so again when his screen is no longer worth showing. */
  private driving():string|null{
    clearTimeout(this.driveTimer)
    const {drove}=this
    if(!drove)return null
    if(this.thread?.working?.runId===drove.runId)return drove.runId
    const left=drove.at+(this.needs().length?DRIVE_WAIT_MS:this.lingerMs)-Date.now()
    if(left<=0)return null
    this.driveTimer=setTimeout(()=>this.publish(),left+50).unref()
    return drove.runId
  }
  private noteStopped(runId:string,at:number){
    if(this.state.stopped.some(s=>s.runId===runId))return
    const own=this.thread?.messages??[]
    // A question the owner answered by typing also ends its run as cancelled; nothing was stopped then.
    if(!this.stopping&&(!this.atWork.has(runId)||own.some(m=>m.runId===runId&&m.blocks.some(b=>b.kind==='question'))))return
    this.keep({...this.state,stopped:[...this.state.stopped,{runId,afterSeq:own.at(-1)?.seq??0,at}]})
  }
  private keep(state:AgentState){
    this.state=state
    try { writeState(this.dir,state) } catch(e){ console.warn('agent state:',(e as Error).message) }
  }

  // -------------------------------------------------------------- what the phone sees

  /** Messages with the lines Rakazo does not keep: a run that was stopped or failed. */
  private withNotes(messages:AgentMessage[],newest:boolean):AgentMessage[]{
    if(!messages.length)return messages
    const first=messages[0].seq, last=messages.at(-1)!.seq
    // Stopping ends every run at once; one line says it.
    const notes:AgentMessage[]=this.state.stopped.filter((s,i,all)=>s.afterSeq>=first&&s.afterSeq<=last&&all.findIndex(o=>o.afterSeq===s.afterSeq)===i)
      .map(s=>({id:'stopped:'+s.runId,seq:s.afterSeq+0.5,role:'agent',at:s.at,blocks:[{kind:'note',note:'stopped'}]}))
    const failed=newest?this.thread?.failed:null
    if(failed)notes.push({id:'failed:'+failed.runId,seq:last+0.75,role:'agent',at:failed.at,blocks:[{kind:'note',note:'failed',...(failed.error?{text:failed.error}:{})}]})
    return [...messages,...notes].sort((a,b)=>a.seq-b.seq)
  }
  private needs(){ return [...this.waiting,...(this.thread?.messages??[])].filter(waits) }
  private mood():AgentMood{
    if(this.needs().length)return 'needs_you'
    if(this.thread?.working)return 'working'
    return this.thread?.failed&&this.thread.failed.runId!==this.state.seenFailure?'failed':'idle'
  }
  private isUnprompted(m:AgentMessage){
    const trigger=m.runId&&this.triggers.get(m.runId)
    if(trigger)return !['user','follow_up','reaction'].includes(trigger)
    return !this.thread!.messages.some(o=>o.role==='user'&&o.runId===m.runId&&!!m.runId)
  }
  private newest(){ return this.thread?.messages.findLast(m=>m.role==='agent') }

  private attention():AgentAttention|null{
    const card=this.needs().at(-1)
    if(card)return {kind:'question',at:card.at,text:clip(words(card),240),unprompted:true}
    const failed=this.thread?.failed
    if(failed&&failed.runId!==this.state.seenFailure)return {kind:'failed',at:failed.at,text:clip(failed.error,240),unprompted:true}
    const last=this.newest()
    // While he still works, more is coming: one notification at the end, not one per message.
    if(this.unread&&last&&!this.thread?.working){
      const {kind}=judgeReply(said(last))
      return {kind,at:last.at,text:clip(words(last),240),unprompted:this.isUnprompted(last)}
    }
    return null
  }
  summary():AgentSummary|null{
    if(!this.settings)return null
    const last=this.thread?.messages.at(-1)
    return {id:this.settings.botId,name:this.name,link:this.link,mood:this.mood(),preview:last?clip(words(last),160):'',at:last?.at??0,seq:last?.seq??0,
      unread:this.unread,artwork:this.artwork(),attention:this.attention()}
  }
  view():AgentView|null{
    if(!this.settings)return null
    const last=this.newest()
    return {kind:'agent',now:Date.now(),id:this.settings.botId,name:this.name,link:this.link,mood:this.mood(),version:this.version,
      openUrl:this.settings.webUrl+'/app/'+encodeURIComponent(this.settings.botId),
      activity:this.activity,writing:this.writing,unread:this.unread,unprompted:this.unread&&!!last&&this.isUnprompted(last),
      finishedLongAt:this.finishedLongAt,stopping:this.stopping,messages:this.withNotes(this.thread?.messages??[],true),waiting:this.waiting,
      olderCursor:this.thread?.olderCursor??null,artwork:this.artwork(),canClear:true,screen:true,driving:this.driving(),model:this.model()}
  }
  private publish(){
    const view=this.view()
    if(view)this.out.view(view)
    this.out.summary()
  }

  // -------------------------------------------------------------- what the owner does

  /** Runs one of the owner's actions. A session Rakazo rejects here is one the loop has to learn about. */
  private async act<T>(work:(client:RakazoClient,thread:AgentThread)=>Promise<T>):Promise<T>{
    if(!this.client||!this.thread||this.link==='signed_out')throw new RakazoError(0,'offline')
    return work(this.client,this.thread)
  }
  older(before:number){ return this.act(async client=>{
    const page=await client.older(before)
    return {messages:this.withNotes(page.messages,false),olderCursor:page.olderCursor}
  }) }
  /** [model]: a cloud model for this message only. `joined`: he was already writing, so it was not used. */
  send(nonce:string,text:string,model?:string){ return this.act(async(client,thread)=>{
    const sent=model?await this.sendWith(client,thread.threadId,nonce,text,model):{...await client.send(thread.threadId,nonce,text),joined:false}
    await this.read(client).catch(()=>{})
    return {seq:sent.seq,...(sent.joined?{joined:true}:{})}
  }) }
  /** The owner's answer to a card, which he reads as a message. */
  cardAnswer(answer:CardAnswer){ return this.send('pi-studio-'+answer.id,answerText(answer)) }
  /** Rakazo has no functions a card could call. */
  async cardCall(call:CardCall):Promise<CardResult>{ return {error:'function not registered: '+call.name,code:'not_found'} }
  cardFailed(id:string,surfaceId:string|null,errors:string[]){ return this.send('pi-studio-'+id,errorText(surfaceId,errors)) }
  stop(){ return this.act(async client=>{
    this.stopping=true; this.publish()
    try { await client.stop() } catch(e){ this.stopping=false; this.publish(); throw e }
    await this.read(client).catch(()=>{})
  }) }
  // His screen. Its address holds a pass: it goes to the phone that asked and nowhere else (design D1).
  computer(){ return this.act(client=>client.computer()) }
  wake(){ return this.act(client=>client.wake()) }
  screen(leaseId?:string){ return this.act(async client=>({url:await client.screen(leaseId)})) }
  takeScreen(){ return this.act(async client=>({leaseId:await client.takeScreen()})) }
  keepScreen(leaseId?:string,used?:boolean){ return this.act(client=>client.keepScreen(leaseId,used)) }
  giveScreen(leaseId?:string,answer?:{reason:'done'|'skipped',runId:string}){ return this.act(async client=>{
    await client.giveScreen(leaseId,answer)
    if(answer)await this.read(client).catch(()=>{})
  }) }
  /** Deletes the conversation in Rakazo. Repeating it is harmless. */
  clear(){ return this.act(async(client,thread)=>{
    await client.clear()
    this.finishedLongAt=null; this.drove=null
    // Rakazo can go on naming the last failed run, whose message is gone.
    this.keep({...this.state,stopped:[],seenFailure:thread.failed?.runId??this.state.seenFailure})
    await this.read(client).catch(()=>{})
  }) }
  /** Answers one card. Returns the card as it is afterwards; `accepted` is false when nothing was applied. */
  answer(card:{messageId:string,runId:string,effectId?:string,answer:string}){ return this.act(async(client,thread)=>{
    const find=()=>[...this.waiting,...(this.thread?.messages??[])].find(m=>m.id===card.messageId)??null
    const block=find()?.blocks.find(b=>(b.kind==='approval'||b.kind==='question')&&b.runId===card.runId)
    let accepted=false
    const fits=block?.kind==='approval'
      ?block.effectId===card.effectId&&(card.answer==='allow'||card.answer==='deny'||(card.answer==='always'&&!!block.standing))
      :block?.kind==='question'&&!card.effectId
    if(fits&&(block as {state:string}).state==='pending'){
      try { await client.answer(thread.threadId,card); accepted=true }
      catch(e){ if(!(e instanceof RakazoError&&e.status===409))throw e }
    }
    await this.read(client)
    return {accepted,message:find()}
  }) }
  /** The owner has seen everything up to [seq]. Cards that wait stay waiting. */
  seen(seq:number){ return this.act(async(client,thread)=>{
    if(thread.failed&&thread.failed.runId!==this.state.seenFailure){ this.keep({...this.state,seenFailure:thread.failed.runId}); this.publish() }
    if(!this.unread)return
    await client.markRead(Math.floor(seq))
    await this.refreshBot(client)
  }) }
  async page():Promise<AgentPage&{version:RakazoVersion|null,computer:string|null,waiting:AgentMessage[]}>{
    return this.act(async(client,thread)=>({...await client.page(),version:this.version,computer:thread.computer,waiting:this.needs()}))
  }
}
