// openspec fix-openspec-brief-handoff: preview, consent, preparation and readiness over HTTP, with a scripted
// conversation, a stub task board and (where noted) a stub OpenSpec command. Nothing outside a temporary folder.
import test, { type TestContext } from 'node:test'
import assert from 'node:assert/strict'
import Fastify from 'fastify'
import { execFile } from 'node:child_process'
import { existsSync, readFileSync } from 'node:fs'
import { mkdir, mkdtemp, readFile, readdir, realpath, rm, writeFile } from 'node:fs/promises'
import { randomBytes } from 'node:crypto'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { schema } from '../src/config.ts'
import { boardPrefix, registerHandoff } from '../src/handoff.ts'
import { issues } from '../src/project.ts'
import { fingerprint } from '../src/handoff-spec.ts'

const run=promisify(execFile)
const {original,reading}=JSON.parse(readFileSync(new URL('./fixtures/handoff-briefs.json',import.meta.url),'utf8'))
const fence=(card:object)=>'```pi-ui\n'+JSON.stringify(card)+'\n```'
const say=(text:string)=>({role:'assistant',content:[{type:'text',text}]})
const ask=(text:string)=>({role:'user',content:text})
const corrected='enable-editorial-visuals-with-shared-spend'

async function lab(t:TestContext,cli?:string){
  const root=await realpath(await mkdtemp(join(tmpdir(),'studio-handoff-')))
  t.after(()=>rm(root,{recursive:true,force:true}))
  const code=join(root,'code'),bin=join(root,'bin'),log=join(root,'board.log')
  await mkdir(bin)
  await writeFile(log,'')
  // A board that hands out lab-1, lab-2, … and logs what it was asked.
  await writeFile(join(bin,'bd'),`#!/bin/sh\necho "$@" >> '${log}'\n[ "$1" = init ] && { [ -e '${root}/init-fails' ] && { mkdir .beads; exit 1; }; mkdir .beads; echo '{}' > .beads/metadata.json; }\n[ "$1" = create ] && echo "lab-$(grep -c '^create' '${log}')"\nexit 0\n`,{mode:0o755})
  const path=process.env.PATH
  process.env.PATH=bin+':'+path
  t.after(()=>{process.env.PATH=path})
  const git=async(repo:string,...args:string[])=>(await run('/usr/bin/git',['-C',join(code,repo),'-c','user.name=Lab','-c','user.email=lab@localhost',...args])).stdout.trim()
  for(const repo of ['reader','thought-journal']){
    await mkdir(join(code,repo,'.beads'),{recursive:true})
    await git(repo,'init','-q','-b','main')
    if(repo==='reader'){
      await mkdir(join(code,repo,'openspec/specs/library'),{recursive:true})
      await writeFile(join(code,repo,'openspec/specs/library/spec.md'),'# library\n\n## Purpose\nThe library screen lists what the owner has saved to read later.\n\n## Requirements\n### Requirement: Lists articles\nThe system SHALL list saved articles.\n\n#### Scenario: Open\n- **WHEN** the library opens\n- **THEN** articles are listed\n')
    }
    await git(repo,'add','-A')
    await git(repo,'commit','-q','--allow-empty','-m','Initial')
  }
  let openspecCli:string|undefined
  if(cli!==undefined){openspecCli=join(root,'openspec.mjs');if(cli)await writeFile(openspecCli,cli)}
  const config=schema.parse({codeRoot:code,agentDir:join(root,'agent'),knowledgeRoot:root,watchedProjects:[],
    bearerToken:randomBytes(32).toString('hex'),...(openspecCli?{openspecCli}:{})})
  const history:any[]=[]
  const state={isStreaming:false,isCompacting:false}
  const provisioned:string[]=[]
  const app=Fastify()
  app.setErrorHandler((e:any,_q,reply)=>{reply.code(e.name==='ZodError'?400:e.statusCode??500).send({})})
  registerHandoff(app,config,()=>({snapshot:async()=>({state,history})}) as any,
    id=>{provisioned.push(id);return 'sess_new'},
    async()=>['reader','thought-journal'].map(name=>({name,path:join(code,name),aliases:['/Volumes/Work/Code/'+name]})))
  t.after(()=>app.close())
  const post=async(path:string,payload:object)=>{
    const r=await app.inject({url:'/api/v1/control/handoff'+path,method:'POST',payload})
    return {status:r.statusCode,json:r.json()}
  }
  const preview=(card:any,over:object={})=>post('/preview',{sourceSessionId:'sess_a',targetMode:'existing_repo',targetRepo:'reader',
    branchOrWorktree:card.change,briefFingerprint:fingerprint(JSON.stringify(card)),createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false,...over})
  const confirm=(nonce:string,accepted?:object)=>post('',{nonce,approvePreparation:true,autoStartGoalLoop:false,...(accepted?{accepted}:{})})
  /** Nothing was created: no checkout, no branch, no issue, no session. */
  const untouched=async()=>{
    for(const repo of ['reader','thought-journal']){
      assert.ok(!existsSync(join(code,repo,'.worktrees')),repo+' has no worktree folder')
      assert.equal(await git(repo,'branch','--list','feat/*'),'')
    }
    assert.equal(await readFile(log,'utf8'),'')
    assert.deepEqual(provisioned,[])
  }
  return {code,log,git,history,state,provisioned,preview,confirm,untouched}
}

test('the original brief: both identifiers are corrected in the open and the whole plan is prepared',{timeout:60000},async t=>{
  const f=await lab(t)
  f.history.push(ask('Pictures for my essays'),say('Agreed:\n'+fence(original)),ask('Thanks'),say('Tap it when you are ready.'))
  const target={targetRepo:'thought-journal',branchOrWorktree:corrected}
  assert.equal((await f.preview(original,{targetRepo:'thought-journal'})).status,400,'49 characters are never accepted, or cut, by the Mac')
  const p=await f.preview(original,target)
  assert.equal(p.status,200)
  assert.equal(p.json.planning,'complete')
  assert.deepEqual(p.json.corrections,[
    {field:'repo',from:original.repo,to:'thought-journal',accept:false},
    {field:'change',from:original.change,to:corrected,accept:true}])
  assert.ok(!p.json.brief.includes('Tap it when'),'no conversation text')
  await f.untouched()
  assert.equal((await f.confirm(p.json.nonce)).status,428,'an unaccepted name creates nothing')
  assert.equal((await f.confirm(p.json.nonce,{change:corrected})).status,409,'and that preview is spent')
  await f.untouched()
  const again=await f.preview(original,target)
  const done=await f.confirm(again.json.nonce,{change:corrected})
  assert.equal(done.status,200)
  assert.deepEqual(done.json.readiness,{state:'ready',diagnostics:[]})
  assert.equal(done.json.started,false)
  const dir=join(done.json.cwd,'openspec/changes',corrected)
  const written=(await Promise.all(['proposal.md','design.md','tasks.md',`specs/${corrected}/spec.md`].map(n=>readFile(join(dir,n),'utf8')))).join('\n')
  for(const text of [original.why,original.summary,...original.decisions,...original.tasks,...original.requirements.map((r:any)=>r.then)])
    assert.ok(written.includes(text),text)
  // Setup is not permission to implement: the review still blocks the work, and nothing ran.
  assert.match(await readFile(f.log,'utf8'),new RegExp(`dep add ${done.json.implementation} --blocked-by ${done.json.review}\n$`))
  assert.deepEqual(f.provisioned,[done.json.workspaceId])
  assert.equal((await f.confirm(again.json.nonce,{change:corrected})).status,409,'a second tap creates nothing')
  assert.equal(f.provisioned.length,1)
})

test('an independent brief: specs per capability, and strict OpenSpec accepts them',{timeout:60000},async t=>{
  const f=await lab(t)
  f.history.push(ask('Offline history'),say(fence(reading)))
  const p=await f.preview(reading)
  assert.deepEqual(p.json.corrections,[])
  assert.match(p.json.artifacts.find((a:any)=>a.path.endsWith('proposal.md')).body,/### Modified Capabilities\n\n- `library`/)
  const done=await f.confirm(p.json.nonce)
  assert.deepEqual(done.json.readiness,{state:'ready',diagnostics:[]})
  assert.deepEqual((await readdir(join(done.json.cwd,'openspec/changes/add-offline-history/specs'))).sort(),['library','reading-history'])
  assert.equal((await f.preview(reading)).status,412,'the change now exists')
})

test('incomplete, stale and replaced briefs are explained and leave nothing to confirm',{timeout:60000},async t=>{
  const f=await lab(t)
  const {when,...open}=reading.requirements[0]
  const partial={...reading,title:'Partial',change:'partial',requirements:[open]}
  f.history.push(ask('Offline history'),say(fence(partial)),say(fence(reading)),say(fence(original)))
  const p=await f.preview(partial)
  assert.deepEqual([p.status,p.json.planning,p.json.nonce,p.json.artifacts,p.json.diagnostics],
    [200,'blocked',null,[],[{code:'missing',field:'requirements[0].when'}]])
  const gone=await f.preview({...reading,title:'Never written'})
  assert.deepEqual([gone.json.planning,gone.json.nonce,gone.json.diagnostics],['blocked',null,[{code:'not_found',field:'brief'}]])
  assert.equal((await f.preview(reading)).json.planning,'complete','a later brief for something else is not used and does not block')
  f.history.push(say(fence({...reading,summary:'Now with sync.'})))
  assert.deepEqual((await f.preview(reading)).json.diagnostics,[{code:'superseded',field:'brief'}])
  // Another repository than the brief names is the owner's to accept.
  const other=await f.preview(original,{targetRepo:'reader',branchOrWorktree:corrected})
  assert.deepEqual(other.json.corrections.map((c:any)=>[c.field,c.accept]),[['repo',true],['change',true]])
  assert.equal((await f.confirm(other.json.nonce,{change:corrected})).status,428)
  await f.untouched()
})

test('a changed conversation, a new commit, a busy session or a late answer needs a new preview',{timeout:60000},async t=>{
  const f=await lab(t)
  f.history.push(ask('Offline history'),say(fence(reading)))
  let p=await f.preview(reading)
  f.history.push(ask('Wait'))
  assert.equal((await f.confirm(p.json.nonce)).status,409)
  p=await f.preview(reading)
  await f.git('reader','commit','--allow-empty','-qm','New base')
  assert.equal((await f.confirm(p.json.nonce)).status,409)
  p=await f.preview(reading)
  f.state.isStreaming=true
  assert.equal((await f.preview(reading)).status,409)
  assert.equal((await f.confirm(p.json.nonce)).status,409)
  f.state.isStreaming=false
  p=await f.preview(reading)
  t.mock.timers.enable({apis:['Date'],now:Date.now()+600001})
  assert.equal((await f.confirm(p.json.nonce)).status,409,'ten minutes have passed')
  t.mock.timers.reset()
  await f.untouched()
})

test('an older phone: one complete, matching brief works; anything else is refused',{timeout:60000},async t=>{
  const f=await lab(t)
  const older=(card:any,over:object={})=>f.preview(card,{briefFingerprint:undefined,...over})
  f.history.push(ask('Offline history'),say(fence(reading)))
  assert.equal((await older(reading)).status,200)
  assert.equal((await older(reading,{branchOrWorktree:'offline'})).status,400)
  f.history.push(say(fence({...reading,tasks:[]})))
  assert.equal((await older(reading)).status,400)
  f.history.push(say('Done.'))
  assert.equal((await older(reading)).status,400)
  await f.untouched()
})

const stub=(validate:string,apply:string)=>`const v=process.argv[2]==='validate'\nconst out=v?${validate}:${apply}\nprocess.stdout.write(typeof out==='string'?out:JSON.stringify(out))\nif(v&&out.items?.[0]?.valid===false)process.exitCode=1\n`
const valid="{items:[{id:'add-offline-history',valid:true,issues:[]}]}"
const cases:[string,string,'ready'|'blocked',RegExp][]=[
  ['ready',stub(valid,"{changeName:'add-offline-history',state:'ready'}"),'ready',/^$/],
  ['invalid',stub("{items:[{id:'add-offline-history',valid:false,issues:[{path:'library/spec.md',message:'No scenario'}]}]}","''"),'blocked',/^library\/spec\.md: No scenario$/],
  ['apply blocked',stub(valid,"{changeName:'add-offline-history',state:'blocked'}"),'blocked',/state: blocked/],
  ['another change',stub(valid,"{changeName:'x',state:'ready'}"),'blocked',/not consider/],
  ['empty output',stub("''","''"),'blocked',/no usable answer/],
  ['not JSON',stub(valid,"'Update available!'"),'blocked',/no usable answer/],
  ['no answer about this change',stub('{items:[]}',"''"),'blocked',/did not confirm/],
  ['missing command','','blocked',/no usable answer/],
]
for(const [name,cli,state,says] of cases)test('readiness, '+name+': reported, kept and never started',{timeout:60000},async t=>{
  const f=await lab(t,cli)
  f.history.push(ask('Offline history'),say(fence(reading)))
  const done=await f.confirm((await f.preview(reading)).json.nonce)
  assert.equal(done.status,200)
  assert.equal(done.json.readiness.state,state)
  assert.match(done.json.readiness.diagnostics.join('\n'),says)
  assert.equal(done.json.started,false)
  assert.ok(existsSync(join(done.json.cwd,'openspec/changes/add-offline-history/tasks.md')))
  assert.match(await readFile(f.log,'utf8'),/dep add .* --blocked-by /)
})

test('a failed setup removes only what it wrote, nested specs included',{timeout:60000},async t=>{
  const f=await lab(t)
  f.history.push(ask('Offline history'),say(fence(reading)))
  const p=await f.preview(reading)
  // The registry folder cannot be created, so preparation fails after every file is written.
  await writeFile(join(f.code,'..','agent'),'in the way')
  assert.equal((await f.confirm(p.json.nonce)).status,500)
  assert.ok(!existsSync(join(f.code,'reader','.worktrees')))
  assert.equal(await f.git('reader','branch','--list','feat/*'),'')
  assert.equal(await f.git('reader','status','--porcelain'),'')
  assert.equal((await readFile(f.log,'utf8')).split('\n').filter(l=>l.startsWith('close ')).length,3)
  assert.deepEqual(f.provisioned,[])
})

/** Like the lab's repositories, without a board and with work in progress. */
async function boardless(f:Awaited<ReturnType<typeof lab>>){
  await rm(join(f.code,'reader/.beads'),{recursive:true,force:true})
  await writeFile(join(f.code,'reader/staged.txt'),'staged')
  await f.git('reader','add','staged.txt')
  await writeFile(join(f.code,'reader/openspec/specs/library/spec.md'),'edited')
  f.history.push(ask('Offline history'),say(fence(reading)))
  return async()=>[await f.git('reader','rev-parse','main'),await f.git('reader','diff','--cached','--name-only'),
    await f.git('reader','diff','--name-only'),await readFile(join(f.code,'reader/.git/config'),'utf8')]
}

test('a repository with a board uses it; the preview says so',{timeout:60000},async t=>{
  const f=await lab(t)
  await mkdir(join(f.code,'reader/.beads'),{recursive:true})
  f.history.push(ask('Offline history'),say(fence(reading)))
  const p=await f.preview(reading)
  assert.deepEqual([p.json.board,p.json.createsBoard],['local',false])
  assert.equal((await f.confirm(p.json.nonce)).status,200)
  assert.doesNotMatch(await readFile(f.log,'utf8'),/^init/m)
})

test('a repository without a board gets its own, and Git is left alone',{timeout:60000},async t=>{
  const f=await lab(t)
  const git=await boardless(f)
  const before=await git()
  const p=await f.preview(reading)
  assert.deepEqual([p.json.board,p.json.createsBoard],['local',true])
  await f.untouched()
  assert.ok(!existsSync(join(f.code,'reader/.beads')),'a preview creates no board')
  const done=await f.confirm(p.json.nonce)
  assert.equal(done.status,200)
  assert.ok(existsSync(join(f.code,'reader/.beads/metadata.json')))
  assert.deepEqual(await readdir(join(f.code,'reader/.worktrees')),['add-offline-history'],'no temporary folder is left')
  assert.deepEqual(await git(),before)
  assert.match(await readFile(f.log,'utf8'),/^init .*--prefix reader\ncreate /)
  const dir=join(done.json.cwd,'openspec/changes/add-offline-history')
  assert.match(await readFile(join(dir,'tasks.md'),'utf8'),/repository's own Beads board \(bd\) for epic lab-1/)
  assert.equal(JSON.parse(await readFile(join(dir,'handoff.json'),'utf8')).board,'bd')
})

test('a board that cannot be created fails the setup and leaves nothing',{timeout:60000},async t=>{
  const f=await lab(t)
  const git=await boardless(f)
  const before=await git()
  await writeFile(join(f.code,'../init-fails'),'')
  assert.equal((await f.confirm((await f.preview(reading)).json.nonce)).status,500)
  assert.ok(!existsSync(join(f.code,'reader/.beads'))&&!existsSync(join(f.code,'reader/.worktrees')))
  assert.equal(await f.git('reader','branch','--list','feat/*'),'')
  assert.deepEqual(await git(),before)
  assert.doesNotMatch(await readFile(f.log,'utf8'),/^create/m)
})

test('a board made after the preview needs a new preview',{timeout:60000},async t=>{
  const f=await lab(t)
  await boardless(f)
  const p=await f.preview(reading)
  await mkdir(join(f.code,'reader/.beads'))
  assert.equal((await f.confirm(p.json.nonce)).status,409)
})

test('a new repository starts with its own board',{timeout:60000},async t=>{
  const f=await lab(t)
  f.history.push(ask('Offline history'),say(fence(reading)))
  const p=await f.preview(reading,{targetMode:'new_repo',targetRepo:'shelf'})
  assert.equal(p.json.createsBoard,true)
  const accepted=Object.fromEntries(p.json.corrections.filter((c:any)=>c.accept).map((c:any)=>[c.field,c.to]))
  assert.equal((await f.confirm(p.json.nonce,accepted)).status,200)
  assert.ok(existsSync(join(f.code,'shelf/.beads/metadata.json')))
})

const realBd=await run('bd',['--version']).then(()=>true,()=>false)
test('the real bd: board, epic and tasks, with Git left alone',{timeout:120000,skip:realBd?false:'bd is not installed'},async t=>{
  const f=await lab(t)
  await rm(join(f.code,'../bin/bd'))
  const git=await boardless(f)
  const before=await git()
  const done=await f.confirm((await f.preview(reading)).json.nonce)
  assert.equal(done.status,200)
  assert.deepEqual(await git(),before)
  const env={...process.env,BEADS_DIR:join(f.code,'reader/.beads')}
  const issues=JSON.parse((await run('bd',['list','--all','--json'],{cwd:done.json.cwd,env})).stdout)
  assert.deepEqual(issues.map((i:any)=>i.id).sort(),[done.json.epic,done.json.implementation,done.json.review].sort())
  assert.match(done.json.epic,/^reader-/)
})

test('issue prefixes for new boards',()=>{
  assert.deepEqual(['obsidian-knowledge-skills','reader','thought_journal','3d-print','visualisation','x','Pi.Studio'].map(boardPrefix),
    ['oks','reader','tj','proj','visualis','proj','ps'])
})

test('a project prepared on the personal board is still read there after its repository gets a board',async t=>{
  const f=await lab(t)
  const cwd=join(f.code,'reader'),bin=join(f.code,'../bin')
  const board=(name:string)=>writeFile(join(bin,name),`#!/bin/sh\necho '[{"id":"${name}-1","title":"T","status":"open","priority":2,"updated_at":"2026-12-24T00:00:00Z"}]'\n`,{mode:0o755})
  await board('bd');await board('bdg')
  const config={projectEpics:{}} as any
  const ids=async(local:boolean)=>(await issues(config,cwd,{epic:'e-1',local,repo:cwd}))?.map(i=>i.id)
  assert.deepEqual(await ids(false),['bdg-1'])
  assert.deepEqual(await ids(true),['bd-1'])
  await rm(join(cwd,'.beads'),{recursive:true})
  assert.deepEqual(await ids(false),['bdg-1'])
  assert.equal(await ids(true),undefined)
})
