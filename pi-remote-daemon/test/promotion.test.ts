import { piInstall } from '../src/pi-install.ts'
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { randomBytes } from 'node:crypto'
import { mkdtemp, mkdir, realpath, readFile, writeFile, rm, symlink, readdir } from 'node:fs/promises'
import { join } from 'node:path'
import { tmpdir } from 'node:os'
import { WebSocket } from 'ws'
import { on } from 'node:events'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { fingerprint } from '../src/handoff-spec.ts'

const card={
  type:'brief',title:'Library',repo:'reader',change:'add-library',
  why:'Keep reading history offline.',summary:'Show recent articles in the library.',impact:'Local storage only.',
  decisions:['Use a local index to avoid network requests.'],
  requirements:[{name:'Offline history',behavior:'show saved history offline.',when:'the reader is offline',then:'recent articles are listed.'}],
  tasks:['Index opened articles locally.','Test offline history.']
}
const fence=(data:object)=>'\x60\x60\x60pi-ui\n'+JSON.stringify(data)+'\n\x60\x60\x60'

const run=promisify(execFile)

test('SDK Knowledge conversation → approved isolated worktree → dependent Beads → explicit session',
  {timeout:180000},async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'studio-promotion-')))
  const repo=join(root,'reader'),agentDir=join(root,'.agent'),knowledgeRoot=join(root,'.knowledge')
  const config=schema.parse({codeRoot:root,agentDir,knowledgeRoot,watchedProjects:[],bearerToken:randomBytes(32).toString('hex')})
  for(const path of [repo,agentDir,knowledgeRoot])await mkdir(path)
  const app=await buildServer(config)
  const sockets:WebSocket[]=[]
  t.after(async()=>{for(const socket of sockets)socket.terminate();await app.close();await rm(root,{recursive:true,force:true})})
  const git=async(...args:string[])=>(await run('/usr/bin/git',['-c','core.hooksPath=/dev/null','-c','user.name=Studio Lab','-c','user.email=studio@localhost',...args],{cwd:repo})).stdout.trim()
  await git('init','-q','-b','main')
  await writeFile(join(repo,'README.md'),'Original')
  await git('add','README.md')
  await git('commit','-qm','Initial')
  await writeFile(join(repo,'README.md'),'Owner edits')
  const bdEnv={...process.env,BEADS_DIR:join(repo,'.beads')}
  await run('bd',['init','--non-interactive','--skip-hooks','--skip-agents','--prefix','lab'],{cwd:repo,env:bdEnv})
  // Use the installed SDK to persist a known conversation, then resume it over a real socket.
  const {SessionManager}=await import(join(piInstall(config).dir,'dist/core/session-manager.js'))
  const manager=SessionManager.create(knowledgeRoot,join(agentDir,'knowledge-sessions'))
  manager.appendMessage({role:'user',content:'Keep reading history offline. See [[Library]].',timestamp:Date.now()})
  manager.appendMessage({role:'assistant',content:[{type:'text',text:'Plan:\n'+fence(card)}],timestamp:Date.now(),stopReason:'stop'})
  const base=await app.listen({host:'127.0.0.1',port:0})
  const headers={authorization:'Bearer '+config.bearerToken}
  const api=async(path:string,payload?:object,status=200)=>{
    const response=await app.inject({url:'/api/v1/'+path,method:payload?'POST':'GET',headers,payload})
    assert.equal(response.statusCode,status,path+' '+response.body.slice(0,180))
    return response.json()
  }
  const open=async(id:string)=>{
    const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+id,{headers})
    sockets.push(ws)
    const frames=on(ws,'message')
    const next=async(predicate:(frame:any)=>boolean)=>{
      while(true){
        const [raw]=(await frames.next()).value!
        const envelope=JSON.parse(raw.toString())
        if(envelope.kind!=='pi_frame')continue
        const frame=JSON.parse(envelope.payload)
        if(predicate(frame))return frame
      }
    }
    await next(f=>f.name==='host.ready')
    ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({cmd:'session.open',id:'open',args:{}})}))
    assert.equal((await next(f=>f.id==='open')).ok,true)
  }
  const {sessionId}=await api('sessions',{workspaceId:'knowledge'})
  await open(sessionId)
  const input={sourceSessionId:sessionId,targetRepo:'reader',targetMode:'existing_repo',branchOrWorktree:'add-library',
    briefFingerprint:fingerprint(JSON.stringify(card)),createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false}
  const preview='control/handoff/preview',prepare='control/handoff'
  const approve=(nonce:string,accepted?:object)=>({nonce,approvePreparation:true,autoStartGoalLoop:false,...(accepted?{accepted}:{})})
  const stale=await api(preview,input)
  assert.match(stale.brief,/Keep reading history offline/)
  assert.match(stale.brief,/1\.2 Test offline history/)
  assert.doesNotMatch(stale.brief,/\[\[Library\]\]/)
  assert.equal(stale.planning,'complete')
  assert.deepEqual(stale.corrections,[])
  assert.deepEqual(stale.files,[...stale.artifacts.map((a:any)=>a.path),'openspec/changes/add-library/handoff.json'])
  assert.equal(stale.files.length,5)
  assert.ok(!(await readdir(repo)).includes('.worktrees'))
  await git('commit','--allow-empty','-qm','New base')
  await api(prepare,approve(stale.nonce),409)
  assert.ok(!(await readdir(repo)).includes('.worktrees'))
  const plan=await api(preview,input)
  const done=await api(prepare,approve(plan.nonce))
  assert.equal(done.started,false)
  assert.deepEqual(done.readiness,{state:'ready',diagnostics:[]},'the real OpenSpec command accepts the change')
  assert.equal(done.cwd,join(repo,'.worktrees','add-library'))
  assert.equal(await git('-C',done.cwd,'branch','--show-current'),'feat/add-library')
  assert.equal(await readFile(join(repo,'README.md'),'utf8'),'Owner edits')
  assert.equal(await readFile(join(done.cwd,'README.md'),'utf8'),'Original')
  assert.equal((await api('health')).sessions,1)
  await api(prepare,approve(plan.nonce),409)
  const doc=await api('control/project',{id:done.workspaceId})
  assert.equal(doc.git.branch,'feat/add-library')
  assert.equal(doc.git.progress.base,'main')
  assert.equal(doc.git.progress.ahead,0)
  assert.equal(doc.proposals[0].name,'add-library')
  assert.deepEqual(doc.work.find((i:any)=>i.id===done.implementation).blockers,[done.review])
  assert.deepEqual(doc.work.find((i:any)=>i.id===done.review).blockers,[])
  const dir=join(done.cwd,'openspec/changes/add-library')
  assert.match(await readFile(join(dir,'design.md'),'utf8'),/Use a local index/)
  assert.match(await readFile(join(dir,'specs/add-library/spec.md'),'utf8'),/The system SHALL show saved history offline/)
  const tasks=await readFile(join(dir,'tasks.md'),'utf8')
  assert.match(tasks,/- \[ \] 1\.1 Index opened articles locally\./)
  assert.ok(tasks.includes(done.review))
  // Exactly what was previewed, apart from the tracking note.
  for(const {path,body} of plan.artifacts){
    const written=await readFile(join(done.cwd,path),'utf8')
    assert.ok(path.endsWith('tasks.md')?written.startsWith(body):written===body,path)
  }
  assert.ok((await api('workspaces')).workspaces.some((w:any)=>w.id===done.workspaceId))
  const project=await api('sessions',{workspaceId:done.workspaceId})
  assert.equal(project.sessionId,done.sessionId)
  await open(project.sessionId)
  assert.equal((await api('sessions/'+project.sessionId+'/history')).history.length,0)
  assert.equal((await api('sessions/'+sessionId+'/history')).history.length,2)
  // The personal board is never used: calling it fails the setup.
  const bin=join(root,'.bin')
  await mkdir(bin)
  await writeFile(join(bin,'bdg'),'#!/bin/sh\nexit 1\n',{mode:0o700})
  const oldPath=process.env.PATH
  process.env.PATH=bin+':'+oldPath
  try{
    const elsewhere={...input,targetRepo:'new-reader',targetMode:'new_repo'}
    // Another repository than the brief names: shown, and refused until the owner accepts it.
    const {briefFingerprint,...older}=elsewhere
    await api(preview,older,400)
    const refused=await api(preview,elsewhere)
    assert.deepEqual(refused.corrections,[{field:'repo',from:'reader',to:'new-reader',accept:true}])
    await api(prepare,approve(refused.nonce),428)
    await api(prepare,approve(refused.nonce,{repo:'new-reader'}),409)
    assert.ok(!(await readdir(root)).includes('new-reader'))
    const fresh=await api(preview,elsewhere)
    assert.deepEqual([fresh.board,fresh.createsBoard],['local',true])
    const created=await api(prepare,approve(fresh.nonce,{repo:'new-reader'}))
    assert.equal(created.readiness.state,'ready')
    assert.equal(created.cwd,join(root,'new-reader','.worktrees','add-library'))
    const folder=join(created.cwd,'openspec/changes/add-library')
    assert.deepEqual((await readdir(folder)).sort(),['design.md','handoff.json','proposal.md','specs','tasks.md'])
    assert.equal(JSON.parse(await readFile(join(folder,'handoff.json'),'utf8')).board,'bd')
    assert.ok(created.epic.startsWith('nr-'),'issues are on the new repository\'s own board')
    const next=await api('control/project',{id:created.workspaceId})
    assert.equal(next.work.length,2)
    assert.deepEqual(next.work.find((i:any)=>i.id===created.implementation).blockers,[created.review])
    assert.equal((await api('health')).sessions,2)
    assert.equal(await git('-C',join(root,'new-reader'),'branch','--show-current'),'main')
    // Duplicate destination must never modify the new checkout.
    await api(preview,{...input,targetRepo:'new-reader',targetMode:'new_repo'},409)
  }finally{process.env.PATH=oldPath}
  await symlink(knowledgeRoot,join(repo,'openspec'))
  await git('add','openspec')
  await git('commit','-qm','Symlink fixture')
  const unsafe=await api(preview,{...input,branchOrWorktree:'unsafe-seed'})
  await api(prepare,approve(unsafe.nonce,{change:'unsafe-seed'}),403)
  assert.deepEqual(await readdir(join(repo,'.worktrees')),['add-library'])
  assert.equal(await git('branch','--list','feat/unsafe-seed'),'')
  assert.deepEqual(await readdir(knowledgeRoot),[])
})
