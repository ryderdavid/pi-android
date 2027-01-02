// The phone's side of the owner's agent (openspec add-agent-chat): routes and one live socket. The phone
// never talks to Rakazo and never receives its session.
import type { FastifyInstance } from 'fastify'
import type { WebSocket } from 'ws'
import { readFile } from 'node:fs/promises'
import { randomUUID } from 'node:crypto'
import { join } from 'node:path'
import { z } from 'zod'
import type { Config } from './config.ts'
import { agentDir, artworkDir, artworkName, readArtwork } from './agent-config.ts'
import type { Crew } from './crew.ts'
import type { RoomTalk } from './room-talk.ts'
import { TeamMoved, TeamRefused, wordsShape, type Team } from './crew-team.ts'
import { CardPictures, kindOf } from './card-pictures.ts'
import { AgentLink, type AgentSummary } from './agent-link.ts'
import { attachmentId, attachmentsRoot, findAttachment, nameFiles } from './attachments.ts'
import type { AgentRelay } from './agent-relay.ts'
import { isCommand } from './assistant.ts'
import type { AboutYou } from './about-you.ts'
import type { AssistantLink } from './assistant-link.ts'
import { drawn } from './element-draw.ts'
import { Made } from './made.ts'
import { RakazoError } from './rakazo.ts'
import { PLACES, type Place, type PlaceKind } from './coding-sessions.ts'
import { answerText, errorText } from './agent-cards.ts'
import { ScreenRefused, type AssistantScreen } from './assistant-screen.ts'

const nonce=z.string().regex(/^[A-Za-z0-9-]{8,64}$/)
const key=z.string().min(1).max(200)
// Within the limits the app applies to every surface (protocol A2uiActions).
const cardShape=z.object({
    id:nonce,name:z.string().min(1).max(128),surfaceId:z.string().min(1).max(256),sourceComponentId:z.string().max(256),
    context:z.record(z.string(),z.unknown()).refine(c=>Buffer.byteLength(JSON.stringify(c))<=16*1024),
    summary:z.string().max(160),supersedes:z.string().max(256).optional(),userMessage:z.string().max(2048).optional(),
  }).strict()
const failedShape=z.object({id:nonce,surfaceId:z.string().max(256).nullable(),errors:z.array(z.string().max(400)).min(1).max(8)}).strict()
const answerShape=z.object({messageId:key,runId:key,effectId:key.optional(),answer:z.string().trim().min(1).max(20_000),/** Calls of the card that he left out. */ left:z.array(key).max(20).optional()}).strict()
/** A phone that cannot keep up is dropped; it reconnects and starts from the current state. */
const MAX_BUFFERED=8*1024*1024

/** The assistant that is a Pi session (openspec run-assistant-on-pi D12). Where there is one, it answers these calls instead of Rakazo. */
export type OwnAssistant={about?:AboutYou,aboutReady?():boolean,link():AssistantLink,screen:AssistantScreen|null,relay:AgentRelay|null,crew():Crew|null,room():RoomTalk|null,team:Team,made:Made,/** Where a coding session has something. Null: nowhere any more. */ place(id:string,kind:PlaceKind):Promise<Place|null>,/** Lets him and a coding session talk, or not. */ connect(id:string,link:'on'|'paused'|'off'):boolean}
/** [changed] is called when the attention list may have a new answer. */
export function registerAgent(app:FastifyInstance,config:Config,changed:()=>void,own:OwnAssistant|null=null){
  const dir=agentDir(config)
  const phones=new Set<WebSocket>(), threads=new Set<WebSocket>()
  /** The app where it only draws his cards (openspec draw-cards-without-the-phone). It is told nothing else and counts for nothing else. */
  const drawers=new Set<WebSocket>()
  const there=(all:Set<WebSocket>)=>[...all].filter(p=>p.readyState===p.OPEN)
  const send=(line:string)=>{
    for(const p of phones){
      if(p.readyState!==p.OPEN)continue
      if(p.bufferedAmount>MAX_BUFFERED)p.terminate(); else p.send(line)
    }
  }
  let last=''
  const out={
    view:(frame:object)=>{ if(phones.size)send(JSON.stringify(own?.room()?.view(frame as any)??frame)) },
    live:(frame:object)=>{ if(phones.size)send(JSON.stringify(own?.room()?.live(frame)??frame)) },
    /** Something only a phone knows. False when none has his page open. */
    ask:(frame:object)=>{ send(JSON.stringify(frame)); return [...phones].some(p=>p.readyState===p.OPEN) },
    // The one on the Mac first: it is always the same, and it can open tabs and Folds, which an older phone cannot.
    draw:(frame:object)=>{
      const line=JSON.stringify(frame), mac=there(drawers)
      if(mac.length){ for(const d of mac)d.send(line); return 'drawer' as const }
      send(line); return there(phones).length?'phone' as const:null
    },
    crew:(frame:object)=>{ if(phones.size)send(JSON.stringify({kind:'crew',...frame})) },
    summary:()=>{ const next=JSON.stringify(summary()); if(next!==last){ last=next; changed() } },
  }
  const rakazo=new AgentLink(dir,out,()=>readArtwork(dir)?.version??null,config.agentRetryMs,config.agentLingerMs)
  // With an assistant of its own the daemon leaves Rakazo alone. It goes on by itself, in its own app.
  if(!own)app.addHook('onReady',async()=>rakazo.start())
  app.addHook('preClose',async()=>{ rakazo.close(); for(const p of [...phones,...threads,...drawers])p.close(1001,'Closing') })

  /** Whoever stands behind his screen. */
  const agent=()=>own?own.link():rakazo
  const summary=():AgentSummary|null=>own?.relay?.held?own.relay.summary:agent().summary()
  const fail=(status:number,reason:string)=>Object.assign(new Error('Request rejected'),{statusCode:status,reason})
  /** Rakazo's answers in the phone's terms. 503: try again later, nothing is lost. */
  const through=async<T>(work:()=>Promise<T>):Promise<T>=>{
    if(!own&&!rakazo.configured)throw fail(404,'no_agent')
    try { return await work() }
    catch(e){
      // Whatever his process says instead of an answer, the message is kept and can be sent again.
      if(!(e instanceof RakazoError)){ if(own&&!(e instanceof z.ZodError))throw fail(503,'unreachable'); throw e }
      // A refusal of the request itself. Repeating it would only be refused again.
      if([400,404,409,413,422].includes(e.status))throw fail(422,'refused')
      throw fail(503,e.status===401?'signed_out':'unreachable')
    }
  }
  /** Whether an earlier daemon still has him. */
  const elsewhere=async()=>{ await own?.relay?.known; return own?.relay?.held?own.relay:null }
  /**
   * What was written to one agent is not for the one that has taken his place meanwhile. An app that does not say whom
   * it means is from before there was more than one, and means the one in Rakazo.
   */
  const strayed=(req:any)=>{
    const meant=req.headers['x-pi-agent'], now=summary()?.id
    return meant?!!now&&meant!==now:!!own&&req.method==='POST'
  }
  const guarded=<T>(work:(req:any)=>Promise<T>)=>async(req:any,reply:any)=>{
    const there=await elsewhere()
    if(strayed(req))return reply.code(409).send({error:'another_agent'})
    if(there)return there.forward(req,reply).catch(()=>reply.code(503).send({error:'unreachable'}))
    try { return await through(()=>work(req)) }
    catch(e:any){ if(e.reason)return reply.code(e.statusCode).send({error:e.reason}); throw e }
  }

  app.get('/api/v1/agent',async()=>({agent:summary()}))
  /** An app says that it can show who has the word (openspec one-room D11). */
  const knows=(req:any)=>{ if(req.headers['x-pi-agent'])own?.room()?.room.knows(req.headers['x-pi-room']==='1') }
  app.get('/api/v1/agent/view',guarded(async req=>{ knows(req); return own?own.room()?.view(own.link().view())??own.link().view():agent().view() }))
  app.get('/api/v1/agent/messages',guarded(async req=>{
    const {before}=z.object({before:z.coerce.number().int().min(0).max(1e12)}).parse(req.query), r=await agent().older(before)
    return own?.room()?.older(before,r as any)??r
  }))
  app.post('/api/v1/agent/room',guarded(async req=>{
    const {to}=z.object({to:z.string().max(40)}).strict().parse(req.body), room=own?.room()
    if(!room)throw new RakazoError(404,'gone')
    await room.tap(to); return {}
  }))
  app.post('/api/v1/agent/room/keep',guarded(async()=>{ const r=await own?.room()?.keep(); return r??{} }))
  // Where a button of a card leads (openspec coding-sessions-card D8). Gone is an answer, not an error.
  app.get('/api/v1/agent/place',guarded(async req=>{
    const q=z.object({session:z.string().max(20),kind:z.string().max(20)}).parse(req.query), kind=PLACES.find(k=>k===q.kind)
    return {place:kind&&own?await own.place(q.session,kind):null}
  }))
  app.post('/api/v1/agent/coding',guarded(async req=>{
    const {session,link}=z.object({session:z.string().max(20),link:z.enum(['on','paused','off'])}).strict().parse(req.body)
    if(!own?.connect(session,link))throw new RakazoError(404,'session')
    return {done:true}
  }))
  app.get('/api/v1/agent/page',guarded(async()=>{
    const page=await agent().page()
    return own?.aboutReady?.()?{...page,about:true}:page
  }))
  app.post('/api/v1/agent/send',guarded(async req=>{
    const {id,text,model,answers,files,to}=z.object({to:z.string().max(40).optional(),id:nonce,text:z.string().trim().max(50_000),model:key.optional(),answers:key.optional(),files:z.array(attachmentId).max(20).default([])}).strict()
      .refine(m=>m.text||m.files.length).parse(req.body)
    const elsewhere=await own?.room()?.send({id:'pi-studio-'+id,text,to,plain:!files.length&&!answers})
    if(elsewhere)return elsewhere
    if(files.length){
      // A field and a command take words only (openspec assistant-attachments D6).
      if(!own||answers||isCommand(text))throw new RakazoError(422,'files')
      // He may be starting. The phone keeps the message.
      if(!own.link().takesFiles)throw new RakazoError(0,'offline')
      const found=await Promise.all([...new Set(files)].map(f=>findAttachment(attachmentsRoot(config),f)))
      if(found.some(f=>!f))throw new RakazoError(422,'files')
      return own.link().send('pi-studio-'+id,nameFiles(text,found.flatMap(f=>f??[])),model)
    }
    const result=await (own?own.link().send('pi-studio-'+id,text,model,answers):rakazo.send('pi-studio-'+id,text,model))
    if(!answers&&!to)own?.about?.note('conversations',text)
    return result
  }))
  app.post('/api/v1/agent/model',guarded(async req=>{
    await agent().use(z.object({model:key.nullable()}).strict().parse(req.body).model); return {}
  }))
  app.post('/api/v1/agent/card',guarded(async req=>{ const a=cardShape.parse(req.body); return await own?.room()?.cardAnswer(a)?{}:agent().cardAnswer(a) }))
  app.post('/api/v1/agent/card/failed',guarded(async req=>{
    const {id,surfaceId,errors}=failedShape.parse(req.body)
    return await own?.room()?.cardFailed(id,surfaceId,errors)?{}:agent().cardFailed(id,surfaceId,errors)
  }))
  app.post('/api/v1/agent/about',{bodyLimit:7*1024*1024},guarded(async req=>{
    if(!own?.about||!own.aboutReady?.())throw fail(404,'gone')
    return own.about.call(own.link(),req.body)
  }))
  // What a card loads and saves by itself (openspec assistant-live-cards). The host has the same limits.
  app.post('/api/v1/agent/card/call',guarded(async req=>agent().cardCall(z.object({
    surfaceId:z.string().min(1).max(256),callId:z.string().min(1).max(256),name:z.string().min(1).max(128).refine(n=>n.trim()!=='ownerProfile'),
    args:z.record(z.string(),z.unknown()).refine(a=>Buffer.byteLength(JSON.stringify(a))<=4*1024),
  }).strict().parse(req.body))))
  // What he made for the owner (openspec made-things-gallery D4). Only the assistant on this Mac has it.
  const made=<T>(work:(all:Made,req:any)=>T)=>guarded(async req=>{ if(!own)throw new RakazoError(404,'gone'); return work(own.made,req) })
  const madeKey=z.string().min(1).max(300)
  app.get('/api/v1/agent/made',made((all,req)=>all.list(z.object({q:z.string().max(200).optional()}).parse(req.query).q)))
  app.get('/api/v1/agent/made/text',made((all,req)=>all.text(z.object({key:madeKey}).parse(req.query).key)))
  app.post('/api/v1/agent/made',made((all,req)=>{
    const {key,...change}=z.object({key:madeKey,name:z.string().max(40).optional(),pinned:z.boolean().optional(),archived:z.boolean().optional()}).strict().parse(req.body)
    return all.mark(key,change)
  }))
  app.post('/api/v1/agent/stop',guarded(async()=>{ if(!await own?.room()?.stop())await agent().stop(); return {} }))
  const lease=z.object({leaseId:key.optional()}).strict()
  /** The same calls for whichever computer the agent has. */
  const desk=<T>(work:(req:any,screen:AssistantScreen,reply:any)=>Promise<T>|T,rakazo:(req:any)=>Promise<T>)=>async(req:any,reply:any)=>{
    if(!own)return guarded(rakazo)(req,reply)
    await elsewhere()
    if(strayed(req))return reply.code(409).send({error:'another_agent'})
    if(!own.screen)return reply.code(404).send({error:'no_agent'})
    try { return await work(req,own.screen,reply) }
    catch(e:any){
      if(e instanceof z.ZodError)throw e
      return e instanceof ScreenRefused||(e instanceof RakazoError&&e.status===422)?reply.code(422).send({error:'refused'}):reply.code(503).send({error:'unreachable'})
    }
  }
  const given=lease.extend({answer:z.object({reason:z.enum(['done','skipped']),runId:key}).strict().optional()}).strict()
  const kept=lease.extend({used:z.boolean().optional()}).strict()
  /** The address the phone itself has just used for the daemon. Tailscale passes it on. */
  const address=(req:any)=>(req.headers['x-forwarded-proto']==='https'?'https':'http')+'://'+req.headers.host
  app.get('/api/v1/agent/computer',desk<unknown>((_req,screen)=>screen.status(),async()=>rakazo.computer()))
  app.post('/api/v1/agent/computer/wake',desk<unknown>((_req,screen)=>screen.wake(),async()=>rakazo.wake()))
  app.post('/api/v1/agent/computer/screen',desk<unknown>(async(req,screen)=>({url:address(req)+await screen.screen(lease.parse(req.body).leaseId)}),
    async req=>rakazo.screen(lease.parse(req.body).leaseId)))
  app.post('/api/v1/agent/computer/take',desk<unknown>(async(_req,screen)=>({leaseId:await screen.take()}),async()=>rakazo.takeScreen()))
  app.post('/api/v1/agent/computer/keep',desk<unknown>((req,screen)=>{ screen.keep(kept.parse(req.body).leaseId); return {} },async req=>{
    const {leaseId,used}=kept.parse(req.body)
    await rakazo.keepScreen(leaseId,used); return {}
  }))
  app.post('/api/v1/agent/computer/give',desk<unknown>(async(req,screen,reply)=>{
    const {leaseId,answer}=given.parse(req.body)
    // Without an answer it was only closed: his request goes on waiting.
    if(leaseId||!answer)await screen.give(leaseId)
    const there=answer&&await elsewhere()
    // The screen is the same from here; his question is where he is.
    if(there)return there.forward(req,reply,{answer})
    if(answer)await own!.link().helped(answer.runId,answer.reason==='done')
    return {}
  },async req=>{
    const {leaseId,answer}=given.parse(req.body)
    await rakazo.giveScreen(leaseId,answer); return {}
  }))
  app.post('/api/v1/agent/clear',guarded(async()=>{ await agent().clear(); return {} }))
  app.post('/api/v1/agent/answer',guarded(async req=>{ const a=answerShape.parse(req.body); return await own?.room()?.answer(a)??agent().answer(a) }))
  app.post('/api/v1/agent/location',guarded(async req=>{
    const {id,value}=z.object({id:key,value:z.record(z.string(),z.unknown()).refine(v=>Buffer.byteLength(JSON.stringify(v))<=16*1024).nullable()}).strict().parse(req.body)
    return {accepted:own?await own.link().located(id,value):false}
  }))
  app.post('/api/v1/agent/drawn',{bodyLimit:6*1024*1024},guarded(async req=>{
    const {id,value}=z.object({id:key,value:drawn}).strict().parse(req.body)
    return {accepted:own?own.link().drew(id,value):false}
  }))
  app.post('/api/v1/agent/seen',guarded(async req=>{
    await agent().seen(z.object({seq:z.number().min(0).max(1e12)}).strict().parse(req.body).seq); return {}
  }))
  const pictures=new CardPictures(join(config.agentDir,'studio-pictures'))
  // What may load without a tap is said with the message; here a tap and a card ask alike.
  app.get('/api/v1/agent/picture',async(req,reply)=>{
    const {url}=z.object({url:z.string().max(4000).regex(/^https:\/\//i)}).parse(req.query)
    const body=await pictures.get(url).catch(()=>null), type=body&&kindOf(body)
    if(!type)return reply.code(422).send({error:'no_picture'})
    return reply.type(type).header('x-content-type-options','nosniff').header('cache-control','private').send(body)
  })
  const wanted=(req:any)=>{ const {who}=z.object({who:artworkName.optional()}).parse(req.query); return readArtwork(dir,artworkDir(dir,who)) }
  app.get('/api/v1/agent/artwork',async(req,reply)=>{
    const art=wanted(req)
    if(!art)return reply.code(404).send({error:'no_artwork'})
    const {file:_file,...rules}=art
    return rules
  })
  app.get('/api/v1/agent/artwork/sheet',async(req,reply)=>{
    const art=wanted(req)
    if(!art)return reply.code(404).send({error:'no_artwork'})
    return reply.type(art.sheet.endsWith('.webp')?'image/webp':'image/png').header('x-artwork-version',art.version).send(await readFile(art.file))
  })
  app.get('/ws/v1/agent',{websocket:true},async(socket,req)=>{
    socket.on('error',()=>socket.terminate())
    socket.on('close',()=>phones.delete(socket))
    const there=await elsewhere()
    if(there)return there.attach(socket).catch(()=>socket.terminate())
    if(socket.readyState!==socket.OPEN)return
    // The owner looks at him: try again even after giving up.
    own?.link().wake()
    if(!own&&!rakazo.configured)return socket.close(4004,'No agent')
    phones.add(socket); knows(req)
    const view=own?own.room()?.view(own.link().view())??own.link().view():agent().view()
    if(view)socket.send(JSON.stringify(view))
  })
  // It draws, and answers on the same socket. Nothing of the conversation goes there, and the owner is not taken to be looking.
  app.get('/ws/v1/agent/drawer',{websocket:true},async socket=>{
    socket.on('error',()=>socket.terminate())
    socket.on('close',()=>drawers.delete(socket))
    // An earlier daemon that still has him knows no such client. It asks again, and by then he is here.
    if(!own||await elsewhere())return socket.close(4004,'No agent')
    if(socket.readyState!==socket.OPEN)return
    socket.on('message',raw=>{
      try {
        const {id,value}=z.object({kind:z.literal('drawn'),id:key,value:drawn}).strict().parse(JSON.parse(String(raw)))
        own.link().drew(id,value)
      } catch { /* What is no answer is not answered. */ }
    })
    drawers.add(socket)
  })
  // The team, and the owner's changes to it (openspec assistant-team). What was refused is an answer: the phone shows why.
  const memberId=z.string().regex(/^[a-z][a-z0-9-]{0,30}$/), words=wordsShape.shape
  const team=(work:(team:Team,req:any)=>Promise<object|void>|object|void)=>guarded(async req=>{
    if(!own)throw new RakazoError(404,'gone')
    let more:object|void
    try { more=await work(own.team,req) } catch(e){
      if(e instanceof TeamRefused)return {...own.team.view(),refused:e.message,...(e instanceof TeamMoved?{moved:true}:{})}
      throw e
    }
    return {...own.team.view(),models:own.link().models(),...more}
  })
  app.get('/api/v1/agent/team',team(()=>{}))
  app.post('/api/v1/agent/team/settings',team((t,req)=>t.settings(z.object({suggest:z.boolean().optional(),atOnce:z.int().min(1).max(8).optional()}).strict().parse(req.body))))
  app.post('/api/v1/agent/team/set',team((t,req)=>{
    const {id,...to}=z.object({id:memberId,on:z.boolean().optional(),model:key.nullable().optional(),pronouns:z.enum(['he','she','they']).optional()}).strict().parse(req.body)
    if(to.model&&!own!.link().models().some(m=>m.id===to.model))throw new TeamRefused('This model cannot be used.')
    t.set(id,to)
  }))
  app.post('/api/v1/agent/team/reword',team((t,req)=>{
    const {id,base,...to}=z.object({id:memberId,base:z.string().max(40),name:words.name.optional(),role:words.role.optional(),when:words.when.optional(),text:z.string().max(20_000).optional()}).strict().parse(req.body)
    t.reword(id,base,to)
  }))
  app.post('/api/v1/agent/team/undo',team((t,req)=>t.undo(z.object({id:memberId}).strict().parse(req.body).id)))
  app.post('/api/v1/agent/team/remove',team((t,req)=>t.remove(z.object({id:memberId}).strict().parse(req.body).id)))
  app.post('/api/v1/agent/team/forget',team((t,req)=>{ const {id,...note}=z.object({id:memberId,at:z.string().max(40),fact:z.string().max(2000)}).strict().parse(req.body); t.forget(id,note) }))
  app.post('/api/v1/agent/team/add',team((t,req)=>{
    const {look,pronouns,...w}=z.object({look:memberId.nullable(),pronouns:z.enum(['he','she','they']).optional(),name:words.name,role:words.role,when:words.when,text:z.string().max(20_000)}).strict().parse(req.body)
    return {added:t.add(look,w,pronouns)}
  }))
  /** His model writes. Nothing is saved: the phone shows it, and saves it as above when the owner agrees. */
  app.post('/api/v1/agent/team/write',team(async(t,req)=>{
    const asked=z.union([z.object({who:memberId,words:z.string().trim().min(1).max(1500)}).strict(),z.object({name:words.name,job:z.string().trim().min(1).max(1500)}).strict()]).parse(req.body)
    const r=await own!.link().cardCall({surfaceId:'team',callId:'team-'+randomUUID(),name:'crewWrite',args:asked})
    if('error' in r)throw new TeamRefused(r.code==='not_found'?'He has to start again first. Try it in a minute.':r.error)
    const made=r.value as any
    if(made?.cannot)throw new TeamRefused(String(made.cannot))
    return {written:{...t.checked(made),...('who' in asked?{changes:t.compare(asked.who,made)}:{})}}
  }))
  // The side conversations of his specialists (openspec assistant-crew D7), in the same terms as his own.
  const thread=<T>(work:(crew:Crew,id:string,req:any)=>Promise<T>)=>guarded(async req=>{
    const {id}=z.object({id:z.string().regex(/^cr-[0-9a-f]{6}$/)}).parse(req.params), crew=own?.crew()
    if(!crew?.known(id))throw new RakazoError(404,'gone')
    return work(crew,id,req)
  })
  app.get('/api/v1/agent/crew/:id/view',thread((crew,id)=>crew.view(id)))
  app.get('/api/v1/agent/crew/:id/messages',thread((crew,id,req)=>crew.older(id,z.object({before:z.coerce.number().int().min(1).max(1e12)}).parse(req.query).before)))
  app.post('/api/v1/agent/crew/:id/send',thread((crew,id,req)=>{
    const b=z.object({id:nonce,text:z.string().trim().min(1).max(50_000)}).strict().parse(req.body)
    return crew.send(id,b.id,b.text)
  }))
  app.post('/api/v1/agent/crew/:id/card',thread((crew,id,req)=>{ const a=cardShape.parse(req.body); return crew.send(id,a.id,answerText(a)) }))
  app.post('/api/v1/agent/crew/:id/card/failed',thread((crew,id,req)=>{ const f=failedShape.parse(req.body); return crew.send(id,f.id,errorText(f.surfaceId,f.errors)) }))
  app.post('/api/v1/agent/crew/:id/stop',thread(async(crew,id)=>{ await crew.stop(id); return {} }))
  app.post('/api/v1/agent/crew/:id/answer',thread((crew,id,req)=>crew.answer(id,answerShape.parse(req.body))))
  app.get('/ws/v1/agent/crew/:id',{websocket:true},async(socket,req)=>{
    socket.on('error',()=>socket.terminate())
    const {id}=req.params as {id:string}
    const there=await elsewhere()
    if(there)return there.attach(socket,'/ws/v1/agent/crew/'+encodeURIComponent(id)).catch(()=>socket.terminate())
    const crew=own?.crew()
    if(!crew?.known(id))return socket.close(4004,'No such conversation')
    const off=crew.watch(id,frame=>{
      if(socket.readyState!==socket.OPEN)return
      if(socket.bufferedAmount>MAX_BUFFERED)socket.terminate(); else socket.send(JSON.stringify(frame))
    })
    socket.on('close',off); threads.add(socket); socket.on('close',()=>threads.delete(socket))
    const view=await crew.view(id).catch(()=>null)
    if(view&&socket.readyState===socket.OPEN)socket.send(JSON.stringify(view))
  })
  return {summary,out,artwork:()=>readArtwork(dir)?.version??null}
}
