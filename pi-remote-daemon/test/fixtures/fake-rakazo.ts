// A small stand-in for the Rakazo 0.41.0 calls the daemon uses, with made-up data. The shapes were recorded
// from a disposable server; contract/rakazo.contract.ts checks the daemon against the real one.
import { createServer, type IncomingMessage, type ServerResponse } from 'node:http'
import type { AddressInfo } from 'node:net'

type Any=Record<string,any>
export const TOKEN='fixture-session-0123456789.fixture-signature'
export const PASSWORD='fixture password'
const REVISION='a581d7f9c894f74652ae522080fdf0af654a5c8c'

export class FakeRakazo {
  messages:Any[]=[]; events:Any[]=[]; runs:Any[]=[]; nonces=new Map<string,Any>(); calls:{path:string,input:any}[]=[]
  unread=false; instructions='Be brief.\nProactive messages only between 09:00 and 21:30, unless asked.'
  revision:string|undefined=REVISION; build='20261223052205'
  valid=true; down=false; pageSize=50; broken=new Set<string>(); dropAfterSend=false;
  /** Message times follow the clock instead of a fixed day. */
  live=false; applied:Any[]=[]
  /** His own model, what is refused, and whether a message starts a run, which then reads the model as Rakazo does. */
  model:{provider:string,id:string}|null=null; main={provider:'local',modelId:'Qwen4-35B'}; refusedModel=''; startOnSend=false
  /** Who checks his actions; null: the first local model. */
  checker:{provider:string,modelId:string}|null=null
  /** His computer. `lease`: the owner's; `other`: somebody else holds it. */
  computer={state:'suspended',lease:null as string|null,other:false,screenPath:'/novnc/session/KIND/1766700000000.SCREENPASS/embed.html'}
  private streams=new Set<{res:ServerResponse,cursor:number}>()
  private server=createServer((req,res)=>void this.handle(req,res))
  private clock=Date.parse('2026-12-24T16:00:00Z'); private ids=0; private nextSeq=0
  url=''
  async listen(port=0){ await new Promise<void>(r=>this.server.listen(port,'127.0.0.1',r)); this.url='http://127.0.0.1:'+(this.server.address() as AddressInfo).port; return this }
  async close(){ this.cut(); this.server.closeAllConnections(); await new Promise(r=>this.server.close(r)) }
  get port(){ return Number(new URL(this.url).port) }
  now(){ if(this.live)return new Date().toISOString(); this.clock+=1000; return new Date(this.clock).toISOString() }
  id(p:string){ return p+'_'+ ++this.ids }
  cut(){ for(const s of this.streams)s.res.destroy(); this.streams.clear() }
  get listeners(){ return this.streams.size }

  emit(type:string,payload:Any={},runId?:string){
    const e={id:this.id('evt'),spaceId:'space_1',threadId:'thread_1',botId:'bot_1',seq:this.events.length,type,createdAt:new Date().toISOString(),payload,...(runId?{runId}:{})}
    this.events.push(e)
    for(const s of this.streams)s.res.write('event: message\ndata: '+JSON.stringify({json:e})+'\n\n')
  }
  say(role:'user'|'bot',blocks:Any[],runId?:string){
    const m={id:this.id('msg'),threadId:'thread_1',seq:this.nextSeq++,role,blocks,botId:'bot_1',createdAt:this.now(),...(runId?{runId}:{})}
    this.messages.push(m)
    if(role==='bot')this.unread=true
    // Rakazo leaves the position out for bot messages.
    this.emit('thread.message.created',{messageId:m.id,role,blocks,...(role==='user'?{seq:m.seq}:{})},runId)
    return m
  }
  text(role:'user'|'bot',text:string,runId?:string){ return this.say(role,[{kind:'text',text}],runId) }
  run(trigger='user',status='running'){
    const r={id:this.id('run'),botId:'bot_1',status,trigger,error:null,startedAt:new Date().toISOString(),completedAt:null,createdAt:new Date().toISOString()}
    this.runs.push(r); if(status==='running')this.emit('run.started',{trigger},r.id); return r
  }
  end(r:Any,status='completed',error:string|null=null){ r.status=status; r.error=error; r.completedAt=new Date().toISOString(); this.emit('run.'+status,error?{error}:{},r.id) }
  ask(block:Any,trigger='user'){ const r=this.run(trigger); const m=this.say('bot',[{kind:'ask',status:'pending',...block}],r.id); r.status='waiting_input'; this.emit('run.waiting_input',{},r.id); return {r,m} }

  /** He asks the owner to act on his screen. */
  takeover(reason:string){ const r=this.run(); const m=this.say('bot',[{kind:'computer',state:'Needs you',text:reason}],r.id); r.status='waiting_takeover'; this.emit('run.waiting_takeover',{},r.id); return {r,m} }
  private computerStatus(){ const c=this.computer; return {botId:'bot_1',computerId:'pc_1',mode:'team',kind:'docker',state:c.state,controlHolder:c.lease||c.other?'user':'none',controlBotId:null,
    takeoverRequested:false,screenAvailable:c.state==='running',screenWidth:1280,screenHeight:800,homeRevision:null,busyBotName:null,...(c.lease?{controlLeaseId:c.lease}:{})} }

  private async handle(req:IncomingMessage,res:ServerResponse){
    if(this.down)return void res.destroy()
    let raw=''; for await(const c of req)raw+=c
    const send=(status:number,json:unknown)=>{ res.writeHead(status,{'content-type':'application/json','x-rakazo-build':this.build}); res.end(JSON.stringify(json)) }
    const path=req.url!
    if(path==='/internal/health')return this.revision?send(200,{ok:true,revision:this.revision}):send(404,{})
    if(path==='/api/auth/sign-in/email'){
      if(!req.headers.origin)return send(403,{code:'MISSING_OR_NULL_ORIGIN'})
      return JSON.parse(raw).password===PASSWORD?send(200,{token:TOKEN,user:{}}):send(401,{code:'INVALID_EMAIL_OR_PASSWORD'})
    }
    const refuse=(status:number,code:string)=>send(status,{json:{defined:false,code,status,message:code}})
    if(!this.valid||req.headers.authorization!=='Bearer '+TOKEN)return refuse(401,'UNAUTHORIZED')
    const call=path.replace('/rpc/',''), input=raw?JSON.parse(raw).json:undefined, ok=(json:unknown)=>send(200,{json})
    this.calls.push({path:call,input})
    if(this.broken.has(call))return refuse(500,'INTERNAL_SERVER_ERROR')
    const active=this.runs.filter(r=>/^(queued|running|waiting_input|waiting_takeover)$/.test(r.status))
    switch(call){
      case 'spaces/list': return ok({current:{},spaces:[{id:'space_1',bots:[{id:'bot_1',name:'Test Agent'}]}]})
      case 'bots/get': return ok({id:'bot_1',spaceId:'space_1',name:'Test Agent',threadId:'thread_1',unread:this.unread,instructions:this.instructions,archivedAt:null,secretField:TOKEN,modelProvider:this.model?.provider??null,modelId:this.model?.id??null})
      case 'models/setRole': this.checker=input.primary; return ok({primary:this.checker,backups:[]})
      case 'models/role': return ok({primary:input.role==='approval'?this.checker:null,backups:[],deploymentPrimary:this.main})
      case 'models/credentials': return ok([{id:'c1',provider:'anthropic',label:'Anthropic',modelId:'claude-opus-5-6'},{id:'c2',provider:'openai-codex',label:'owner@example.test',modelId:'gpt-6.2-sol'}])
      case 'models/list': return ok([['local','Qwen4-35B','Qwen 4 (Mac Studio)'],['anthropic','claude-opus-5-6','Claude Opus 5.6'],['openai-codex','gpt-6.2-sol','GPT-6.2 Sol'],['openai-codex','gpt-6.2-astra','GPT-6.2 Astra'],['xai','grok-9','Grok 9']].map(([provider,id,label])=>({provider,id,label})))
      case 'bots/update':
        if('modelProvider' in input){
          if(input.modelId&&input.modelId===this.refusedModel)return refuse(400,'BAD_REQUEST')
          this.model=input.modelId?{provider:input.modelProvider,id:input.modelId}:null; return ok({})
        }
        if(input.expectedInstructions!==this.instructions)return refuse(409,'CONFLICT')
        this.instructions=input.instructions; return ok({})
      case 'threads/get': {
        const page=this.messages.slice(-this.pageSize), newest=this.runs.findLast(r=>/^(failed|completed|cancelled)$/.test(r.status))
        // Work in progress is part of the snapshot, up to its cursor.
        const live=active.filter(r=>r.status==='running').flatMap(r=>{
          const said=this.events.filter(e=>e.type==='thread.progress'&&e.runId===r.id&&e.payload.thinkingDelta===undefined)
          const text=said.map(e=>e.payload.delta??'').join(''), status=said.findLast(e=>e.payload.activity)?.payload.text
          const blocks=[...(text?[{kind:'progress',text}]:[]),...(status?[{kind:'progress',text:status,activity:true}]:[])]
          return blocks.length?[{id:'progress:'+r.id,threadId:'thread_1',seq:said.at(-1)!.seq,role:'bot',blocks,runId:r.id,createdAt:r.createdAt}]:[]
        })
        return ok({threadId:'thread_1',spaceId:'space_1',cursor:this.events.length-1,messages:[...page,...live],olderCursor:page.length<this.messages.length?page[0].seq:null,
          run:active[0]??(newest?.status==='failed'?newest:null),activeRuns:active,computer:{state:'suspended',homeRevision:'x'}})
      }
      case 'threads/messages': {
        if(input.around){ const m=this.messages.find(x=>x.id===input.around.messageId); return ok({threadId:'thread_1',messages:m?[m]:[],olderCursor:null}) }
        const older=this.messages.filter(m=>m.seq<input.before), page=older.slice(-this.pageSize)
        return ok({threadId:'thread_1',messages:page,olderCursor:page.length<older.length?page[0].seq:null})
      }
      case 'threads/subscribe': {
        res.writeHead(200,{'content-type':'text/event-stream','x-rakazo-build':this.build}); res.write(': \n\n')
        for(const e of this.events.filter(e=>e.seq>input.cursor))res.write('event: message\ndata: '+JSON.stringify({json:e})+'\n\n')
        const s={res,cursor:input.cursor}; this.streams.add(s); res.on('close',()=>this.streams.delete(s)); return
      }
      case 'threads/send': {
        const known=this.nonces.get(input.clientNonce)
        // Like Rakazo: a message joins the run at work, or starts one that reads the model.
        const busy=active.find(r=>r.status==='running'), run=this.startOnSend&&!known?busy??Object.assign(this.run(),{model:this.model?.id??null,checker:this.checker?.modelId??null}):undefined
        const m=known??this.text('user',input.text,run?.id??this.id('run'))
        this.nonces.set(input.clientNonce,m)
        // The message is saved but its answer never arrives.
        if(this.dropAfterSend){ this.dropAfterSend=false; return void res.destroy() }
        return ok({seq:m.seq,runId:m.runId})
      }
      case 'threads/stop': for(const r of active)this.end(r,'cancelled'); return ok({ok:true})
      case 'computer/status': return ok(this.computerStatus())
      case 'computer/boot': this.computer.state='running'; return ok(this.computerStatus())
      case 'computer/screenUrl': {
        if(input.controlLeaseId&&input.controlLeaseId!==this.computer.lease)return refuse(409,'CONFLICT')
        const kind=input.controlLeaseId&&!input.viewOnly?'control':'view'
        return ok({url:this.computer.state==='running'?'https://internal.example.test'+this.computer.screenPath.replace('KIND',kind)+'?view_only='+(kind==='view'):null})
      }
      case 'computer/takeover':
        if(this.computer.state!=='running')return refuse(400,'BAD_REQUEST')
        if(this.computer.other)return refuse(409,'CONFLICT')
        this.computer.lease??=this.id('lease'); return ok({leaseId:this.computer.lease,expiresAt:new Date(Date.now()+90_000).toISOString()})
      case 'computer/heartbeat':
        if(input.controlLeaseId&&input.controlLeaseId!==this.computer.lease)return refuse(409,'CONFLICT')
        return ok({ok:true})
      case 'computer/release': {
        if(input.runId){
          const r=this.runs.find(x=>x.id===input.runId)
          if(r?.status!=='waiting_takeover')return refuse(409,'CONFLICT')
          this.applied.push(input); this.end(r,'completed')
        }
        if(!input.leaseId||input.leaseId===this.computer.lease)this.computer.lease=null
        return ok({ok:true})
      }
      case 'threads/clear':
        for(const r of active)this.end(r,'cancelled')
        this.messages=[]; this.emit('thread.cleared'); return ok({ok:true})
      case 'threads/answer': {
        const m=this.messages.find(x=>x.id===input.messageId), b=m?.blocks.find((x:Any)=>x.kind==='ask'), r=this.runs.find(x=>x.id===input.runId)
        if(!b||b.status==='answered'||r?.status!=='waiting_input'||(b.approvalEffectId&&b.approvalEffectId!==input.approvalEffectId))return refuse(409,'CONFLICT')
        this.applied.push(input)
        m!.blocks=m!.blocks.map((x:Any)=>x===b?{...b,status:'answered',answer:input.answer}:x); r!.status='running'
        this.emit('thread.message.updated',{messageId:m!.id,role:'bot',blocks:m!.blocks},r!.id); return ok({ok:true})
      }
      case 'threads/markRead': this.unread=false; return ok({ok:true,unreadAfterSeq:null,unread:false})
      case 'runs/list': return ok({runs:active.filter(r=>r.status==='waiting_input').map(r=>({runId:r.id,botId:'bot_1',waitingMessageId:this.messages.find(m=>m.runId===r.id&&m.role==='bot')?.id}))})
      case 'routines/list': return ok([{id:'r1',name:'Evening',active:true,nextRunAt:'2026-12-25T02:00:00.000Z'},{id:'r2',name:'Noon',active:true,nextRunAt:'2026-12-24T19:00:00.000Z'},{id:'r3',name:'Off',active:false,nextRunAt:null}])
      case 'scratchpad/list': return ok([{id:'s1',title:'Get a quote',notes:'Waiting for a reply',status:'open'},{id:'s2',title:'Old',notes:'',status:'done'}])
      case 'memory/list': return ok([{id:'m1',path:'MEMORY.md',content:'# Test Agent\n\n',updatedAt:'2026-12-24T07:36:19.020Z'},{id:'m2',path:'places.md',content:'# Places\n\nLikes quiet ones.',updatedAt:'2026-12-24T07:36:19.020Z'}])
      case 'artifacts/listSpace': return ok({items:[{id:'a1'}],nextCursor:null})
      case 'autoReview/get': return ok({mode:'ask',enabled:false,checkerAvailable:false,skipApprovals:false})
      default: return refuse(404,'NOT_FOUND')
    }
  }
}
export const TESTED_REVISION=REVISION
