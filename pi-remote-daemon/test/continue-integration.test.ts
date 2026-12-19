import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { createHash, randomBytes } from 'node:crypto'
import { cp, mkdtemp, mkdir, readFile, readdir, realpath, rm, stat, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { WebSocket } from 'ws'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'

// bridge-handoffs-across-workspaces 6.1: the acceptance example end to end against an isolated
// daemon on loopback, from a Code session and from a Chat session. Nothing in the destination changes.
const run=promisify(execFile)
const CHANGE='redesign-sessions-bottom-dock'
// The real change, as archived after it shipped: its 13 tasks are a fixed, realistic fixture.
const source=resolve(import.meta.dirname,'../../openspec/changes/archive/2026-12-19-'+CHANGE)
const git=async(cwd:string,...args:string[])=>(await run('/usr/bin/git',['-c','core.hooksPath=/dev/null','-c','user.name=Lab','-c','user.email=lab@localhost','-c','commit.gpgsign=false',...args],{cwd,env:{...process.env,GIT_CONFIG_GLOBAL:'/dev/null'}})).stdout.trim()

async function snapshot(repo:string){
  const files:string[]=[]
  const walk=async(dir:string)=>{for(const e of (await readdir(dir,{withFileTypes:true})).sort((a,b)=>a.name.localeCompare(b.name))){
    const p=join(dir,e.name)
    if(e.isDirectory()){files.push(p+'/');await walk(p)}else files.push(p+' '+(await stat(p)).mtimeMs+' '+createHash('sha256').update(await readFile(p)).digest('hex'))}}
  await walk(repo)
  const g=(...a:string[])=>git(repo,'--no-optional-locks',...a)
  return [files.join('\n'),await g('for-each-ref'),await g('status','--porcelain=v1','--untracked-files=all','--ignored'),await g('stash','list'),await g('worktree','list','--porcelain')].join('\n---\n')
}

test('continue redesign-sessions-bottom-dock from a project and from Scratch on an isolated daemon',{timeout:180000},async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-continue-it-')))
  const code=join(root,'code'), repo=join(code,'pi-android'), remote=join(root,'remote.git')
  const agentDir=join(root,'agent'), knowledgeRoot=join(root,'knowledge'), sessionRoot=join(root,'sessions')
  for(const d of [repo,agentDir,knowledgeRoot,sessionRoot])await mkdir(d,{recursive:true})
  await writeFile(join(repo,'README.md'),'fixture\n')
  await mkdir(join(repo,'openspec','changes'),{recursive:true})
  await writeFile(join(repo,'openspec','config.yaml'),'schema: spec-driven\n')
  await git(root,'init','-q','--bare','-b','main',remote)
  await git(root,'init','-q','-b','main',repo)
  await git(repo,'add','-A');await git(repo,'commit','-qm','Base')
  await git(repo,'remote','add','origin',remote);await git(repo,'push','-q','-u','origin','main')
  // Like the checkout at handover: the change exists in one local commit that is not on the upstream.
  await cp(source,join(repo,'openspec','changes',CHANGE),{recursive:true})
  // As it was at handover: planned, nothing done yet.
  const tasks=join(repo,'openspec','changes',CHANGE,'tasks.md')
  await writeFile(tasks,(await readFile(tasks,'utf8')).replaceAll('- [x] ','- [ ] '))
  await git(repo,'add','-A');await git(repo,'commit','-qm','Specify a native bottom search and new-session dock for Sessions')
  const head=await git(repo,'rev-parse','HEAD')
  const config=schema.parse({codeRoot:code,agentDir,knowledgeRoot,sessionRoot,watchedProjects:[],bearerToken:randomBytes(32).toString('hex')})
  const app=await buildServer(config)
  const sockets:WebSocket[]=[]
  t.after(async()=>{for(const s of sockets)s.terminate();await app.close();await rm(root,{recursive:true,force:true})})
  const base=await app.listen({host:'127.0.0.1',port:0})
  const headers={authorization:'Bearer '+config.bearerToken}
  const api=async(path:string,payload?:object)=>{
    const r=await fetch(base+'/api/v1/'+path,{method:payload?'POST':'GET',headers:{...headers,'content-type':'application/json'},body:payload?JSON.stringify(payload):undefined})
    return {status:r.status,json:r.ok?await r.json() as any:undefined}
  }
  const open=async(workspaceId:string,sessionId?:string)=>{
    const id=(await api('sessions',{workspaceId,...(sessionId?{sessionId}:{})})).json.sessionId
    const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+id+'?afterSeq=0',{headers})
    sockets.push(ws)
    const ok=new Promise<void>((done,fail)=>{
      ws.on('message',raw=>{const m=JSON.parse(raw.toString());if(m.kind==='pi_frame'){const f=JSON.parse(m.payload);if(f.t==='res'&&f.id==='open')f.ok?done():fail(Error(JSON.stringify(f.error)))}})
      setTimeout(()=>fail(Error('open timed out')),60000)
    })
    await new Promise(done=>ws.once('open',done))
    ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id:'open',cmd:'session.open',args:{}})}))
    await ok
    return id
  }
  assert.deepEqual((await api('health')).json.capabilities.handoff,['new_change','continue_change'])
  const before=await snapshot(repo)
  const codeSource=await open('repo:pi-android')
  const chatSource=await open('knowledge')
  assert.match(chatSource,/^sess_knowledge_/)
  const listed=await api('control/changes',{workspaceId:'repo:pi-android'})
  assert.deepEqual(listed.json.changes.map((c:any)=>[c.name,c.completedTasks,c.totalTasks]),[[CHANGE,0,13]])
  for(const src of [codeSource,chatSource]){
    const p=await api('control/handoff/preview',{intent:'continue_change',sourceSessionId:src,targetWorkspace:'repo:pi-android',change:CHANGE})
    assert.equal(p.status,200,JSON.stringify(p))
    assert.equal(p.json.completedTasks,0); assert.equal(p.json.totalTasks,13); assert.equal(p.json.pending.length,13)
    assert.equal(p.json.head,head); assert.equal(p.json.branch,'main'); assert.equal(p.json.upstream,'origin/main')
    assert.ok(p.json.warnings.includes('1 commit(s) on main exist only locally (not on origin/main)'))
    assert.deepEqual(p.json.creates,[])
    const c=await api('control/handoff',{intent:'continue_change',nonce:p.json.nonce,approveOpen:true})
    assert.equal(c.json.prepared,true); assert.equal(c.json.started,false)
    const again=await api('control/handoff',{intent:'continue_change',nonce:p.json.nonce,approveOpen:true})
    assert.equal(again.json.sessionId,c.json.sessionId,'a retried confirmation returns the same session')
    assert.equal(await open('repo:pi-android',c.json.sessionId),c.json.sessionId,'the client opens exactly the reserved session')
  }
  // Both sources are still live sessions on the daemon.
  assert.equal((await api('sessions/'+codeSource+'/history')).status,200)
  assert.equal((await api('sessions/'+chatSource+'/history')).status,200)
  assert.equal(await snapshot(repo),before,'change files, Git state and worktrees are unchanged')
  assert.deepEqual(await readdir(join(repo,'openspec','changes')),[CHANGE],'no new change was created')
})
