import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { createHash, randomBytes } from 'node:crypto'
import { mkdtemp, mkdir, writeFile, readFile, readdir, realpath, rm, stat, symlink, chmod } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { WebSocket } from 'ws'
import { join } from 'node:path'
import { ContinueHandoffs, continuePreviewSchema, type ContinueDeps } from '../src/continue.ts'
import { planSchema } from '../src/handoff.ts'
import { buildServer } from '../src/server.ts'
import { schema } from '../src/config.ts'

// bridge-handoffs-across-workspaces group 2: continue an existing change; nothing is created.
const run=promisify(execFile)
const cli=process.env.OPENSPEC_CLI
const git=async(cwd:string,...args:string[])=>(await run('/usr/bin/git',['-c','core.hooksPath=/dev/null','-c','user.name=Lab','-c','user.email=lab@localhost','-c','commit.gpgsign=false',...args],{cwd,env:{...process.env,GIT_CONFIG_GLOBAL:'/dev/null'}})).stdout.trim()
const tasks=(done:number,open:number)=>['# Tasks','','## 1. Work','',...Array.from({length:done+open},(_,i)=>`- [${i<done?'x':' '}] 1.${i+1} Step ${i+1}`)].join('\n')+'\n'

/** codeRoot/reader: a repository with OpenSpec change add-dock (0 of 3 done), one commit ahead of its upstream. */
async function fixture(){
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-continue-')))
  const code=join(root,'code'), repo=join(code,'reader'), remote=join(root,'remote.git')
  const change=join(repo,'openspec','changes','add-dock')
  await mkdir(join(change,'specs','dock'),{recursive:true})
  await writeFile(join(repo,'openspec','config.yaml'),'schema: spec-driven\n')
  await writeFile(join(change,'.openspec.yaml'),'schema: spec-driven\ncreated: 2026-12-18\n')
  await writeFile(join(change,'proposal.md'),'# Proposal\n\n## Why\n\nDock.\n')
  await writeFile(join(change,'specs','dock','spec.md'),'## ADDED Requirements\n\n### Requirement: Dock\nThe system SHALL dock.\n\n#### Scenario: Dock\n- **WHEN** opened\n- **THEN** docked\n')
  await writeFile(join(change,'tasks.md'),tasks(0,3))
  await git(root,'init','-q','--bare','-b','main',remote)
  await git(root,'init','-q','-b','main',repo)
  await git(repo,'add','-A'); await git(repo,'commit','-qm','Base')
  await git(repo,'remote','add','origin',remote); await git(repo,'push','-q','-u','origin','main')
  await writeFile(join(repo,'README.md'),'local\n'); await git(repo,'add','-A'); await git(repo,'commit','-qm','Local only')
  return {root,code,repo,change}
}

/** Files with hashes, refs, index status, stash and worktrees: anything a mutation would show. */
async function snapshot(repo:string){
  const files:string[]=[]
  const walk=async(dir:string)=>{for(const e of (await readdir(dir,{withFileTypes:true})).sort((a,b)=>a.name.localeCompare(b.name))){
    const p=join(dir,e.name)
    if(e.isDirectory()){files.push(p+'/');await walk(p)}else files.push(p+' '+(await stat(p)).mtimeMs+' '+createHash('sha256').update(await readFile(p)).digest('hex'))}}
  await walk(repo)
  const g=(...a:string[])=>git(repo,'--no-optional-locks',...a)
  return [files.join('\n'),await g('for-each-ref'),await g('status','--porcelain=v1','--untracked-files=all','--ignored'),await g('stash','list'),await g('worktree','list','--porcelain')].join('\n---\n')
}

function deps(code:string,extra:Partial<ContinueDeps>={}){
  const reserved:string[]=[]
  const sessions=new Map<string,{snapshot():Promise<object>}>([
    ['sess_code_1',{snapshot:async()=>({state:{isStreaming:false,isCompacting:false}})}],
    ['sess_knowledge_1',{snapshot:async()=>({state:{isStreaming:false,isCompacting:false}})}],
    ['sess_busy',{snapshot:async()=>({state:{isStreaming:true,isCompacting:false}})}],
  ])
  const d:ContinueDeps={
    lookup:id=>sessions.get(id),
    ownedElsewhere:async id=>id==='sess_previous',
    workspace:async id=>{if(id!=='repo:reader')throw Object.assign(Error('no'),{statusCode:404});return join(code,'reader')},
    reserve:w=>{const id='sess_reserved_'+(reserved.length+1);reserved.push(w);return id},
    openspecCli:cli,
    ...extra,
  }
  return {d,reserved}
}
const status=async(p:Promise<unknown>)=>{try{await p;return 200}catch(e:any){return e.statusCode??(e.name==='ZodError'?400:500)}}
const body=(source='sess_code_1',change='add-dock')=>({intent:'continue_change',sourceSessionId:source,targetWorkspace:'repo:reader',change})

test('2.1 each request schema rejects the other one',()=>{
  const newChange={sourceSessionId:'sess_knowledge_x',targetMode:'existing_repo',targetRepo:'reader',branchOrWorktree:'add-dock',createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false}
  assert.equal(continuePreviewSchema.safeParse(newChange).success,false)
  assert.equal(continuePreviewSchema.safeParse({...newChange,intent:'continue_change'}).success,false)
  assert.equal(planSchema.safeParse(body()).success,false,'a continue request can never satisfy the creation schema')
  assert.equal(planSchema.safeParse({...newChange,intent:'continue_change'}).success,false)
})

test('2.2 sources: owned Code and Chat sessions pass; busy, unknown and previous-daemon sessions are refused distinctly',async t=>{
  const f=await fixture(); t.after(()=>rm(f.root,{recursive:true,force:true}))
  const h=new ContinueHandoffs(deps(f.code).d)
  assert.equal(await status(h.preview(body('sess_code_1'))),200)
  assert.equal(await status(h.preview(body('sess_knowledge_1'))),200)
  assert.equal(await status(h.preview(body('sess_busy'))),423)
  assert.equal(await status(h.preview(body('sess_unknown'))),404)
  assert.equal(await status(h.preview(body('sess_previous'))),410)
})

test('2.3 destination and change: missing change, linked change and silent tooling are refused',async t=>{
  const f=await fixture(); t.after(()=>rm(f.root,{recursive:true,force:true}))
  const h=new ContinueHandoffs(deps(f.code).d)
  assert.equal(await status(h.preview(body('sess_code_1','add-nothing'))),422)
  const outside=join(f.root,'outside'); await mkdir(outside)
  await symlink(outside,join(f.repo,'openspec','changes','linked'))
  assert.equal(await status(h.preview(body('sess_code_1','linked'))),403)
  const silent=join(f.root,'silent.sh'); await writeFile(silent,'#!/bin/sh\nexit 0\n'); await chmod(silent,0o755)
  assert.equal(await status(new ContinueHandoffs(deps(f.code,{openspecCli:silent}).d).preview(body())),503,'empty output is unavailable, never "no change"')
  assert.equal(await status(new ContinueHandoffs(deps(f.code,{openspecCli:join(f.root,'missing-cli')}).d).preview(body())),503)
})

test('2.4 the preview shows identity, progress and warnings, creates nothing and changes nothing',async t=>{
  const f=await fixture(); t.after(()=>rm(f.root,{recursive:true,force:true}))
  const before=await snapshot(f.repo)
  const p:any=await new ContinueHandoffs(deps(f.code).d).preview(body())
  assert.equal(p.change,'add-dock'); assert.equal(p.workspaceId,'repo:reader'); assert.equal(p.path,f.repo)
  assert.equal(p.branch,'main'); assert.equal(p.head,await git(f.repo,'rev-parse','HEAD')); assert.equal(p.upstream,'origin/main')
  assert.equal(p.completedTasks,0); assert.equal(p.totalTasks,3); assert.equal(p.pending.length,3)
  assert.deepEqual(p.creates,[])
  assert.ok(p.warnings.includes('1 commit(s) on main exist only locally (not on origin/main)'))
  assert.ok(p.artifacts.includes('openspec/changes/add-dock/tasks.md'))
  assert.equal(p.objective,'Dock.')
  assert.deepEqual(p.documents.map((d:any)=>d.id),['proposal','specs','tasks'])
  assert.deepEqual(p.verify,['openspec validate add-dock --strict'])
  assert.ok(!JSON.stringify(p).includes('Owner said'),'no conversation text')
  assert.equal(await snapshot(f.repo),before)
})

test('2.5 confirmation: stale and expired previews are refused; repeats and double taps give one session',async t=>{
  const f=await fixture(); t.after(()=>rm(f.root,{recursive:true,force:true}))
  let now=Date.now()
  const {d,reserved}=deps(f.code,{now:()=>now})
  const h=new ContinueHandoffs(d)
  const stale:any=await h.preview(body())
  await writeFile(join(f.change,'tasks.md'),tasks(1,2))
  assert.equal(await status(h.confirm({intent:'continue_change',nonce:stale.nonce,approveOpen:true})),409)
  const expired:any=await h.preview(body())
  now+=601000
  assert.equal(await status(h.confirm({intent:'continue_change',nonce:expired.nonce,approveOpen:true})),409)
  const fresh:any=await h.preview(body())
  const c={intent:'continue_change',nonce:fresh.nonce,approveOpen:true}
  const [a,b]=await Promise.all([h.confirm(c),h.confirm(c)])
  const again=await h.confirm(c)
  assert.equal(a.sessionId,b.sessionId); assert.equal(a.sessionId,again.sessionId)
  assert.equal(reserved.length,1,'one reservation for a double tap and a retry')
  assert.equal(a.prepared,true); assert.equal(a.started,false)
  const second:any=await h.preview(body())
  const other=await h.confirm({intent:'continue_change',nonce:second.nonce,approveOpen:true})
  assert.notEqual(other.sessionId,a.sessionId,'two handoffs into one workspace get two sessions')
  assert.equal(await status(h.confirm({intent:'continue_change',nonce:fresh.nonce,approveOpen:false})),400)
})

test('2.6 a full continue handoff leaves the destination unchanged',async t=>{
  const f=await fixture(); t.after(()=>rm(f.root,{recursive:true,force:true}))
  const before=await snapshot(f.repo)
  const h=new ContinueHandoffs(deps(f.code).d)
  const p:any=await h.preview(body())
  await h.confirm({intent:'continue_change',nonce:p.nonce,approveOpen:true})
  assert.equal(await snapshot(f.repo),before)
})

test('2.7, 2.8 server: capabilities, change listing, wrong workspaces, collision and reserved sessions',{timeout:120000},async t=>{
  const f=await fixture()
  const agentDir=join(f.root,'agent'), knowledgeRoot=join(f.root,'knowledge')
  for(const d of [agentDir,knowledgeRoot,join(f.root,'elsewhere')])await mkdir(d,{recursive:true})
  await symlink(join(f.root,'elsewhere'),join(f.code,'link'))
  const config=schema.parse({codeRoot:f.code,agentDir,knowledgeRoot,watchedProjects:[],bearerToken:randomBytes(32).toString('hex'),...(cli?{openspecCli:cli}:{})})
  const app=await buildServer(config)
  t.after(async()=>{await app.close();await rm(f.root,{recursive:true,force:true})})
  const api=async(path:string,payload?:object)=>{const r=await app.inject({url:'/api/v1/'+path,method:payload?'POST':'GET',headers:{authorization:'Bearer '+config.bearerToken},payload});return {status:r.statusCode,json:r.statusCode<300?r.json():undefined}}
  assert.deepEqual((await api('health')).json.capabilities,{handoff:['new_change','continue_change'],brief:1,library:1,plan:1,attention:1,agent:1})
  const listed=await api('control/changes',{workspaceId:'repo:reader'})
  assert.equal(listed.status,200); assert.deepEqual(listed.json.changes.map((c:any)=>[c.name,c.completedTasks,c.totalTasks]),[['add-dock',0,3]])
  assert.equal((await api('control/changes',{workspaceId:'knowledge'})).status,400)
  const before=await snapshot(f.repo)
  const src=(await api('sessions',{workspaceId:'repo:reader'})).json.sessionId
  assert.equal((await api('control/handoff/preview',body(src))).status,423,'a session that has not opened yet counts as busy')
  // Open the source as the app does, so it can report that it is idle.
  const base=await app.listen({host:'127.0.0.1',port:0})
  const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+src+'?afterSeq=0',{headers:{authorization:'Bearer '+config.bearerToken}})
  t.after(()=>ws.terminate())
  const opened=new Promise<void>((done,fail)=>{
    ws.on('message',raw=>{const m=JSON.parse(raw.toString());if(m.kind==='pi_frame'){const f=JSON.parse(m.payload);if(f.t==='res'&&f.id==='open')f.ok?done():fail(Error(JSON.stringify(f.error)))}})
    setTimeout(()=>fail(Error('session.open timed out')),30000)
  })
  await new Promise(done=>ws.once('open',done))
  ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id:'open',cmd:'session.open',args:{}})}))
  await opened
  assert.equal((await api('control/handoff/preview',{...body(src),targetWorkspace:'repo:.hidden'})).status,400)
  assert.equal((await api('control/handoff/preview',{...body(src),targetWorkspace:'repo:link'})).status,403)
  // Creation colliding with an existing change is distinct, and creates nothing.
  const create={sourceSessionId:'sess_knowledge_'+'0'.repeat(8),targetMode:'existing_repo',targetRepo:'reader',branchOrWorktree:'add-dock',createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false}
  assert.equal((await api('control/handoff/preview',create)).status,412)
  const p=await api('control/handoff/preview',body(src)); assert.equal(p.status,200,JSON.stringify(p))
  const p2=await api('control/handoff/preview',body(src))
  const c1=(await api('control/handoff',{intent:'continue_change',nonce:p.json.nonce,approveOpen:true})).json
  const c2=(await api('control/handoff',{intent:'continue_change',nonce:p2.json.nonce,approveOpen:true})).json
  assert.notEqual(c1.sessionId,c2.sessionId)
  // Each client opens the session it was given, in either order.
  assert.equal((await api('sessions',{workspaceId:'repo:reader',sessionId:c2.sessionId})).json.sessionId,c2.sessionId)
  assert.equal((await api('sessions',{workspaceId:'repo:reader',sessionId:c1.sessionId})).json.sessionId,c1.sessionId)
  assert.equal(await snapshot(f.repo),before,'the destination is unchanged after previews, confirmations and opening')
})
