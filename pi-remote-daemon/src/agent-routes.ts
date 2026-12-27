// The phone's side of the owner's agent (openspec add-agent-chat): routes and one live socket. The phone
// never talks to Rakazo and never receives its session.
import type { FastifyInstance } from 'fastify'
import type { WebSocket } from 'ws'
import { readFile } from 'node:fs/promises'
import { z } from 'zod'
import type { Config } from './config.ts'
import { agentDir, readArtwork } from './agent-config.ts'
import { AgentLink, type AgentSummary } from './agent-link.ts'
import { RakazoError } from './rakazo.ts'
import { ScreenRefused, type AssistantScreen } from './assistant-screen.ts'

const nonce=z.string().regex(/^[A-Za-z0-9-]{8,64}$/)
const key=z.string().min(1).max(200)
/** A phone that cannot keep up is dropped; it reconnects and starts from the current state. */
const MAX_BUFFERED=8*1024*1024

/** The assistant as a Pi chat (openspec run-assistant-on-pi). Where there is one, it has the agent's place in the app. */
export type OwnAssistant={summary(artwork:string|null):AgentSummary,screen:AssistantScreen|null}
/** [changed] is called when the attention list may have a new answer. */
export function registerAgent(app:FastifyInstance,config:Config,changed:()=>void,own:OwnAssistant|null=null){
  const dir=agentDir(config)
  const phones=new Set<WebSocket>()
  const send=(line:string)=>{
    for(const p of phones){
      if(p.readyState!==p.OPEN)continue
      if(p.bufferedAmount>MAX_BUFFERED)p.terminate(); else p.send(line)
    }
  }
  let last=''
  const link=new AgentLink(dir,{
    view:frame=>{ if(phones.size)send(JSON.stringify(frame)) },
    live:frame=>{ if(phones.size)send(JSON.stringify(frame)) },
    summary:()=>{ const next=JSON.stringify(link.summary()); if(next!==last){ last=next; changed() } },
  },()=>readArtwork(dir)?.version??null,config.agentRetryMs,config.agentLingerMs)
  // With an assistant of its own the daemon leaves Rakazo alone. It goes on by itself, in its own app.
  if(!own)app.addHook('onReady',async()=>link.start())
  app.addHook('preClose',async()=>{ link.close(); for(const p of phones)p.close(1001,'Closing') })

  const fail=(status:number,reason:string)=>Object.assign(new Error('Request rejected'),{statusCode:status,reason})
  /** Rakazo's answers in the phone's terms. 503: try again later, nothing is lost. */
  const through=async<T>(work:()=>Promise<T>):Promise<T>=>{
    if(own||!link.configured)throw fail(404,'no_agent')
    try { return await work() }
    catch(e){
      if(!(e instanceof RakazoError))throw e
      // A refusal of the request itself. Repeating it would only be refused again.
      if([400,404,409,413,422].includes(e.status))throw fail(422,'refused')
      throw fail(503,e.status===401?'signed_out':'unreachable')
    }
  }
  const guarded=<T>(work:(req:any)=>Promise<T>)=>async(req:any,reply:any)=>{
    try { return await through(()=>work(req)) }
    catch(e:any){ if(e.reason)return reply.code(e.statusCode).send({error:e.reason}); throw e }
  }

  const summary=()=>own?own.summary(readArtwork(dir)?.version??null):link.summary()
  app.get('/api/v1/agent',async()=>({agent:summary()}))
  app.get('/api/v1/agent/view',guarded(async()=>link.view()))
  app.get('/api/v1/agent/messages',guarded(async req=>link.older(z.object({before:z.coerce.number().int().min(0).max(1e12)}).parse(req.query).before)))
  app.get('/api/v1/agent/page',guarded(async()=>link.page()))
  app.post('/api/v1/agent/send',guarded(async req=>{
    const {id,text,model}=z.object({id:nonce,text:z.string().trim().min(1).max(50_000),model:key.optional()}).strict().parse(req.body)
    return link.send('pi-studio-'+id,text,model)
  }))
  app.post('/api/v1/agent/model',guarded(async req=>{
    await link.use(z.object({model:key.nullable()}).strict().parse(req.body).model); return {}
  }))
  // Within the limits the app applies to every surface (protocol A2uiActions).
  app.post('/api/v1/agent/card',guarded(async req=>link.cardAnswer(z.object({
    id:nonce,name:z.string().min(1).max(128),surfaceId:z.string().min(1).max(256),sourceComponentId:z.string().max(256),
    context:z.record(z.string(),z.unknown()).refine(c=>Buffer.byteLength(JSON.stringify(c))<=16*1024),
    summary:z.string().max(160),supersedes:z.string().max(256).optional(),userMessage:z.string().max(2048).optional(),
  }).strict().parse(req.body))))
  app.post('/api/v1/agent/card/failed',guarded(async req=>{
    const {id,surfaceId,errors}=z.object({id:nonce,surfaceId:z.string().max(256).nullable(),errors:z.array(z.string().max(400)).min(1).max(8)}).strict().parse(req.body)
    return link.cardFailed(id,surfaceId,errors)
  }))
  app.post('/api/v1/agent/stop',guarded(async()=>{ await link.stop(); return {} }))
  const lease=z.object({leaseId:key.optional()}).strict()
  /** The same calls for whichever computer the agent has. */
  const desk=<T>(work:(req:any,screen:AssistantScreen)=>Promise<T>|T,rakazo:(req:any)=>Promise<T>)=>async(req:any,reply:any)=>{
    if(!own)return guarded(rakazo)(req,reply)
    if(!own.screen)return reply.code(404).send({error:'no_agent'})
    try { return await work(req,own.screen) }
    catch(e:any){
      if(e instanceof z.ZodError)throw e
      return e instanceof ScreenRefused?reply.code(422).send({error:'refused'}):reply.code(503).send({error:'unreachable'})
    }
  }
  const kept=lease.extend({used:z.boolean().optional()}).strict()
  /** The address the phone itself has just used for the daemon. Tailscale passes it on. */
  const address=(req:any)=>(req.headers['x-forwarded-proto']==='https'?'https':'http')+'://'+req.headers.host
  app.get('/api/v1/agent/computer',desk<unknown>((_req,screen)=>screen.status(),async()=>link.computer()))
  app.post('/api/v1/agent/computer/wake',desk<unknown>((_req,screen)=>screen.wake(),async()=>link.wake()))
  app.post('/api/v1/agent/computer/screen',desk<unknown>(async(req,screen)=>({url:address(req)+await screen.screen(lease.parse(req.body).leaseId)}),
    async req=>link.screen(lease.parse(req.body).leaseId)))
  app.post('/api/v1/agent/computer/take',desk<unknown>(async(_req,screen)=>({leaseId:await screen.take()}),async()=>link.takeScreen()))
  app.post('/api/v1/agent/computer/keep',desk<unknown>((req,screen)=>{ screen.keep(kept.parse(req.body).leaseId); return {} },async req=>{
    const {leaseId,used}=kept.parse(req.body)
    await link.keepScreen(leaseId,used); return {}
  }))
  app.post('/api/v1/agent/computer/give',desk<unknown>(async(req,screen)=>{ await screen.give(lease.parse(req.body).leaseId); return {} },async req=>{
    const {leaseId,answer}=lease.extend({answer:z.object({reason:z.enum(['done','skipped']),runId:key}).strict().optional()}).strict().parse(req.body)
    await link.giveScreen(leaseId,answer); return {}
  }))
  app.post('/api/v1/agent/clear',guarded(async()=>{ await link.clear(); return {} }))
  app.post('/api/v1/agent/answer',guarded(async req=>link.answer(
    z.object({messageId:key,runId:key,effectId:key.optional(),answer:z.string().trim().min(1).max(20_000)}).strict().parse(req.body))))
  app.post('/api/v1/agent/seen',guarded(async req=>{
    await link.seen(z.object({seq:z.number().min(0).max(1e12)}).strict().parse(req.body).seq); return {}
  }))
  app.get('/api/v1/agent/artwork',async(_req,reply)=>{
    const art=readArtwork(dir)
    if(!art)return reply.code(404).send({error:'no_artwork'})
    const {file:_file,...rules}=art
    return rules
  })
  app.get('/api/v1/agent/artwork/sheet',async(_req,reply)=>{
    const art=readArtwork(dir)
    if(!art)return reply.code(404).send({error:'no_artwork'})
    return reply.type(art.sheet.endsWith('.webp')?'image/webp':'image/png').header('x-artwork-version',art.version).send(await readFile(art.file))
  })
  app.get('/ws/v1/agent',{websocket:true},socket=>{
    socket.on('error',()=>socket.terminate())
    socket.on('close',()=>phones.delete(socket))
    if(own||!link.configured)return socket.close(4004,'No agent')
    phones.add(socket)
    const view=link.view()
    if(view)socket.send(JSON.stringify(view))
  })
  return {summary:():AgentSummary|null=>summary()}
}
