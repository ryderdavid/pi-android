import type { PreviousSessions } from './previous-sessions.ts'
import Fastify from 'fastify'
import websocket from '@fastify/websocket'
import { registerHandoff, worktreeRoot, preparedProjects, projectRecord } from './handoff.ts'
import { ContinueHandoffs, listChanges, changesSchema } from './continue.ts'
import { chatExtensions } from './chat-switch.ts'
import { timingSafeEqual, randomUUID } from 'node:crypto'
import { open, readdir, realpath, stat, readFile, writeFile, mkdir, rename } from 'node:fs/promises'
import { constants } from 'node:fs'
import { resolve, relative, isAbsolute, join, sep } from 'node:path'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { z } from 'zod'
import type { Config } from './config.ts'
import { Session } from './session.ts'
import { inspectProject } from './project.ts'
import { registerControl } from './heartbeat.ts'

const run = promisify(execFile)
const idSchema = z.object({id:z.string().min(1).max(255)})
const fileSchema = z.object({
  path:z.string().max(4096).default(''),
  offset:z.coerce.number().int().nonnegative().safe().default(0),
  length:z.coerce.number().int().min(1).max(262144).default(65536)
})
const fail = (statusCode:number)=>Object.assign(new Error('Request rejected'),{statusCode})

export async function confined(root:string, path:string) {
  const base = await realpath(root)
  if (isAbsolute(path) || path.includes('\0') || path.split(sep).includes('..')) throw fail(403)
  const target = await realpath(resolve(base,path))
  const rel = relative(base,target)
  if (rel==='..'||rel.startsWith('..'+sep)||isAbsolute(rel)) throw fail(403)
  return target
}

// The Chat folder the owner chose in the app, relative to codeRoot. While one is set, Chat is an
// ordinary Pi session there; with none, Chat stays the read-only knowledge session.
const chatFolders=new WeakMap<Config,string>()
const chatFolderFile=(config:Config)=>join(config.agentDir,'pi-studio-chat.json')
const chatFolderSchema=z.string().max(512).regex(/^[A-Za-z0-9_-][A-Za-z0-9 _.-]*(\/[A-Za-z0-9_-][A-Za-z0-9 _.-]*)*$/)
async function loadChatFolder(config:Config) {
  try {
    const folder=chatFolderSchema.parse(JSON.parse(await readFile(chatFolderFile(config),'utf8')).folder)
    await confined(config.codeRoot,folder)
    chatFolders.set(config,folder)
  } catch { chatFolders.delete(config) }
}
async function saveChatFolder(config:Config,folder:string) {
  if(folder) {
    chatFolderSchema.parse(folder)
    const base=await realpath(config.codeRoot)
    await mkdir(resolve(base,folder),{recursive:true})
    // A symlink on the way must not lead outside codeRoot.
    await confined(config.codeRoot,folder)
    chatFolders.set(config,folder)
  } else chatFolders.delete(config)
  const file=chatFolderFile(config)
  await writeFile(file+'.tmp',JSON.stringify({folder}),{mode:0o600})
  await rename(file+'.tmp',file)
}

async function workspace(config:Config,id:string) {
  if(id.startsWith('worktree:'))return worktreeRoot(config,id)
  if(id==='knowledge') {
    const folder=chatFolders.get(config)
    return folder?confined(config.codeRoot,folder):realpath(config.knowledgeRoot)
  }
  if(!id.startsWith('repo:') || !id.slice(5) || id.slice(5).startsWith('.') || id.includes('/')) throw fail(404)
  const path = await confined(config.codeRoot,id.slice(5))
  if (!(await stat(path)).isDirectory()) throw fail(404)
  return path
}
async function gitIn(cwd:string,...args:string[]) {
  return (await run('/usr/bin/git',
    ['--no-optional-locks','-c','core.fsmonitor=false','-C',cwd,...args],
    {timeout:10000,maxBuffer:4*1024*1024})).stdout
}

async function changes(cwd:string) {
  const git = (...args:string[]) => gitIn(cwd,...args)
  const status = await git('status','--porcelain=v1','-z','--no-renames','--untracked-files=normal')
  const files = status.split('\0').filter(Boolean).map(line=>({file:line.slice(3),status:line.slice(0,2)}))
  const branch = (await git('branch','--show-current')).trim()
  const diff = await git('diff','--no-ext-diff','--no-textconv','--no-color','HEAD','--')
  return {branch,files,diff}
}

export async function buildServer(config:Config,previous?:PreviousSessions) {
  const version = JSON.parse(await readFile(join(config.piDir,'package.json'),'utf8')).version
  if (version!=='1.10.0') throw Error('Expected Pi SDK 1.10.0')
  const app = Fastify({logger:false,bodyLimit:65536})
  await loadChatFolder(config)
  const sessions = new Map<string,Session>()
  // Session IDs reserved by a handoff, per workspace, in the order they were confirmed.
  const reservations = new Map<string,string[]>()
  const expected=Buffer.from('Bearer '+config.bearerToken)
  await app.register(websocket,{options:{maxPayload:16*1024*1024}})
  app.addHook('onRequest',async (req,reply)=>{
    reply.header('Cache-Control','no-store')
    const provided=Buffer.from(req.headers.authorization ?? '')
    const login=req.headers['tailscale-user-login']
    if(provided.length!==expected.length || !timingSafeEqual(provided,expected) ||
      (config.allowedTailscaleUsers.length && (typeof login!=='string'||!config.allowedTailscaleUsers.includes(login))))
      return reply.code(401).send({error:'Unauthorized'})
  })
  app.setErrorHandler((err:any,_request,reply)=>{
    const status = err instanceof z.ZodError ? 400 : err.code==='ENOENT' ? 404 : err.statusCode ?? 500
    reply.code(status).send({error:status<500?'Request rejected':'Service error'})
  })
  app.addHook('preClose',async()=>{for(const session of sessions.values())session.stop()})
  app.get('/api/v1/health',async()=>({status:'ok',version:'1.0.0',piVersion:version,uptime:process.uptime(),sessions:sessions.size,
    capabilities:{handoff:['new_change','continue_change']}}))
  app.get('/api/v1/workspaces',async()=>{
    const dirs=await readdir(config.codeRoot,{withFileTypes:true})
    const workspaces=dirs.filter(d=>d.isDirectory()&&!d.name.startsWith('.')).map(d=>({
      name:d.name,id:'repo:'+d.name,path:join(config.codeRoot,d.name)
    }))
    workspaces.unshift({name:'Knowledge',id:'knowledge',path:config.knowledgeRoot})
    workspaces.push(...await preparedProjects(config))
    return {workspaces}
  })
  app.get('/api/v1/workspaces/:id/files',async req=>{
    const {id}=idSchema.parse(req.params)
    const {path,offset,length}=fileSchema.parse(req.query)
    const target=await confined(await workspace(config,id),path)
    const info=await stat(target)
    if(info.isDirectory()){
      const entries=await readdir(target,{withFileTypes:true})
      return {files:entries.filter(entry=>entry.isDirectory()||entry.isFile()).map(entry=>({
        path:join(path,entry.name),type:entry.isDirectory()?'directory':'file'
      }))}
    }
    if(!info.isFile()) throw fail(403)
    const handle=await open(target,constants.O_RDONLY|constants.O_NOFOLLOW|constants.O_NONBLOCK)
    try {
      const meta=await handle.stat()
      if(!meta.isFile()||meta.ino!==info.ino||meta.dev!==info.dev)throw fail(409)
      const chunk=Buffer.alloc(length)
      const {bytesRead}=await handle.read(chunk,0,length,offset)
      return {path,offset,size:meta.size,base64:chunk.subarray(0,bytesRead).toString('base64')}
    } finally { await handle.close() }
  })
  app.get('/api/v1/workspaces/:id/branch',async req=>{
    const cwd = await workspace(config,idSchema.parse(req.params).id)
    return {branch:(await gitIn(cwd,'branch','--show-current')).trim()}
  })
  app.get('/api/v1/workspaces/:id/changes',async req=>changes(await workspace(config,idSchema.parse(req.params).id)))
  function requireSession(id:string) {
    const session=sessions.get(id)
    if (!session || session.closed) throw fail(404)
    return session
  }
  app.post('/api/v1/sessions',async req=>{
    const {workspaceId,sessionId}=z.object({workspaceId:z.string(),sessionId:z.string().optional()}).strict().parse(req.body)
    const cwd=await workspace(config,workspaceId)
    let session: Session
    const queue=reservations.get(workspaceId)??[]
    // A client opening a reserved session names it, so two handoffs into one workspace never swap.
    const reserved=sessionId&&!sessions.has(sessionId)&&queue.includes(sessionId)?sessionId:undefined
    if(sessionId&&!reserved){
      if(previous&&!sessions.has(sessionId))return previous.request(sessionId,'POST',workspaceId)
      session=requireSession(sessionId)
      if(session.cwd!==cwd || session.workspace!==workspaceId)throw fail(409)
    } else {
      if(sessions.size>=config.maxConcurrentSessions)throw fail(429)
      // Refuse before spawning when Chat would load twice or has no usable package.
      if(workspaceId==='knowledge')chatExtensions(config,chatFolders.has(config))
      session=new Session(config,workspaceId,cwd,()=>sessions.delete(session.id),workspaceId==='knowledge'&&chatFolders.has(config))
      // Older clients open without a session ID and get the earliest reservation.
      const id=reserved??queue[0]
      if(id){ session.id=id; queue.splice(queue.indexOf(id),1); if(!queue.length)reservations.delete(workspaceId) }
      sessions.set(session.id,session)
    }
    return {sessionId:session.id,active:true,headSeq:session.replay.head}
  })
  app.get('/api/v1/sessions/:id/history',async req=>{
    const {id}=idSchema.parse(req.params)
    if(previous&&!sessions.has(id))return previous.request(id,'GET')
    return requireSession(id).snapshot()
  })
  app.delete('/api/v1/sessions/:id',async (req,reply)=>{
    const {id}=idSchema.parse(req.params)
    if(previous&&!sessions.has(id))await previous.request(id,'DELETE')
    else requireSession(id).stop()
    return reply.code(204).send()
  })
  app.get('/ws/v1/sessions/:id',{websocket:true},(socket,req)=>{
    const parsed=z.object({afterSeq:z.coerce.number().int().safe().nonnegative().default(0)}).safeParse(req.query)
    const {id}=req.params as {id:string}
    const session=sessions.get(id)
    if(!session&&previous&&parsed.success){
      void previous.attach(id,parsed.data.afterSeq,socket).catch(()=>socket.terminate())
      return
    }
    if(!session || session.closed) return socket.close(4004,'Session unavailable')
    if(!parsed.success) return socket.close(1008,'Invalid cursor')
    session.attach(socket,parsed.data.afterSeq)
  })
  app.post('/api/v1/control/project',async req=>{
    const {id}=idSchema.strict().parse(req.body)
    if(!id.startsWith('repo:')&&!id.startsWith('worktree:'))throw fail(400)
    if(id.startsWith('worktree:')){
      const item=await projectRecord(config,id)
      return inspectProject(config,item.cwd,item)
    }
    return inspectProject(config,await workspace(config,id))
  })
  const reserve=(workspaceId:string)=>{
    // Preparation does not start an SDK host or run a prompt. Reserve the ID for
    // the explicit transition into the new project on the paired handset.
    const id='sess_'+randomUUID()
    reservations.set(workspaceId,[...(reservations.get(workspaceId)??[]),id])
    return id
  }
  const continued=new ContinueHandoffs({
    lookup:id=>{const s=sessions.get(id);return s&&!s.closed?s:undefined},
    ownedElsewhere:async id=>!!previous&&await previous.owns(id),
    workspace:async id=>{
      if(!id.startsWith('repo:')&&!id.startsWith('worktree:'))throw fail(403)
      const cwd=await workspace(config,id)
      if(!(await stat(cwd)).isDirectory())throw fail(404)
      return cwd
    },
    reserve,
    openspecCli:config.openspecCli,
  })
  registerHandoff(app,config,requireSession,workspace=>reserve(workspace),continued)
  app.post('/api/v1/control/changes',async req=>{
    const {workspaceId}=changesSchema.parse(req.body)
    return listChanges({lookup:()=>undefined,ownedElsewhere:async()=>false,reserve,openspecCli:config.openspecCli,
      workspace:async id=>{if(!id.startsWith('repo:')&&!id.startsWith('worktree:'))throw fail(403);return workspace(config,id)}},workspaceId)
  })
  app.get('/api/v1/control/chat',async()=>({folder:chatFolders.get(config)??''}))
  app.post('/api/v1/control/chat',async req=>{
    const parsed=z.object({folder:z.union([z.literal(''),chatFolderSchema])}).strict().safeParse(req.body)
    if(!parsed.success)throw fail(400)
    try { await saveChatFolder(config,parsed.data.folder) } catch { throw fail(400) }
    // The live Chat host was started for the old folder and tool set; the next attach starts a new one.
    for(const session of [...sessions.values()]) if(session.workspace==='knowledge'){session.stop();sessions.delete(session.id)}
    return {folder:chatFolders.get(config)??''}
  })
  registerControl(app,config)
  app.all('/api/v1/control/*',async(_,reply)=>reply.code(501).send({error:'Reserved'}))
  return app
}
