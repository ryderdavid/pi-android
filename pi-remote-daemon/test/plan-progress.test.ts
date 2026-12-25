import { test } from 'node:test'
import assert from 'node:assert/strict'
import { chmod, mkdir, mkdtemp, realpath, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { linkChange, parseTasks, readPlan, readWork } from '../src/plan-progress.ts'

// openspec add-live-bench D7, D9: progress on changes and issues, read only.
const issue=(id:string,title:string,status='open',extra:object={})=>({id,title,status,priority:2,issue_type:'task',...extra})
const md=`# Tasks
## 1. Store
- [x] 1.1 Add \`Store.kt\`
- [X] 1.2 Test it
## 5A. Single-line clipping (demo-1.7)
- [ ] 5A.1 Reproduce it
- [x] 5A.2 Fix it
\`\`\`
- [ ] not a task
\`\`\`
## Notes
Nothing here.
`

test('2.1 parses sections and tasks, without numbers, code marks or fenced examples',()=>{
  const s=parseTasks(md)
  assert.deepEqual(s.map(x=>[x.number,x.heading,x.tasks.length]),[['1','Store',2],['5A','Single-line clipping (demo-1.7)',2]])
  assert.deepEqual(s[0].tasks,[{done:true,text:'Add Store.kt'},{done:true,text:'Test it'}])
  assert.deepEqual(parseTasks('- [ ] Loose task\n').map(x=>x.number),[null])
})

test('2.1 links issues by id, by section number and through the epic, and never by a similar name',()=>{
  const board=[issue('demo-1','Everything about storage','open',{issue_type:'epic'}),issue('demo-1.7','Clipping','in_progress',{parent:'demo-1'}),
    issue('demo-1.8','Other work','closed',{parent:'demo-1'}),issue('demo-2','add-store §1 Store','closed'),
    issue('demo-3','add-store §11 Later','closed'),issue('demo-4','add-store-two §1 Not this change')]
  const c=linkChange('add-store',md,board)
  assert.deepEqual(c.sections.map(s=>[s.title,s.issues]),[['Store',['demo-2']],['Single-line clipping',['demo-1.7']]])
  assert.deepEqual([...c.issues].sort(),['demo-1.7','demo-1.8','demo-2','demo-3'])
  assert.deepEqual([c.completedTasks,c.totalTasks,c.openIssues,c.disagreement],[3,4,1,null])
})

test('2.1 says when the spec and the issues disagree, and only when issues are linked',()=>{
  assert.equal(linkChange('add-store',md,[issue('demo-2','add-store §1 Store','closed')]).disagreement,'tasks_open')
  assert.equal(linkChange('add-store','- [x] Done\n',[issue('demo-2','add-store: store')]).disagreement,'issues_open')
  assert.equal(linkChange('add-store',md,[]).disagreement,null)
  assert.equal(linkChange('add-store','',[issue('demo-2','add-store: store','closed')]).disagreement,null)
})

test('2.1 each tool fails alone and bd is only ever run read only',async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-plan-')))
  t.after(()=>rm(root,{recursive:true,force:true}))
  await mkdir(join(root,'openspec','changes','add-store'),{recursive:true})
  await writeFile(join(root,'openspec','changes','add-store','tasks.md'),md)
  const spec=join(root,'openspec.js'), bd=join(root,'bd'), log=join(root,'log')
  await writeFile(spec,`console.log(JSON.stringify({root:{path:'.'},changes:[{name:'add-store'},{name:'../escape'}]}))`)
  await writeFile(bd,`#!/bin/sh\necho "$@" >> ${log}\ncase "$*" in *ready*) echo '[{"id":"demo-9","title":"Next","status":"open"}]';; *) echo '[{"id":"demo-2","title":"add-store §1","status":"closed"}]';; esac\n`)
  await chmod(bd,0o755)
  // No board: bd is not run at all, so it cannot pick up one from a parent folder.
  let plan=await readPlan(root,{openspecCli:spec,bd})
  assert.deepEqual([plan.openspec,plan.beads,plan.changes.length],[true,false,1])
  const { readFile }=await import('node:fs/promises')
  await assert.rejects(readFile(log))
  await mkdir(join(root,'.beads')); await writeFile(join(root,'.beads','metadata.json'),'{}')
  plan=await readPlan(root,{openspecCli:spec,bd})
  assert.deepEqual([plan.beads,plan.readyTotal,plan.ready[0].id,plan.changes[0].disagreement],[true,1,'demo-9','tasks_open'])
  assert.ok((await readFile(log,'utf8')).trim().split('\n').every(l=>l.startsWith('--readonly ')))
  // Broken OpenSpec: ready issues still come through.
  plan=await readPlan(root,{openspecCli:join(root,'missing.js'),bd})
  assert.deepEqual([plan.openspec,plan.beads,plan.changes.length,plan.readyTotal],[false,true,0,1])
  await writeFile(bd,'#!/bin/sh\nexit 1\n')
  plan=await readPlan(root,{openspecCli:spec,bd})
  assert.deepEqual([plan.openspec,plan.beads,plan.changes[0].disagreement],[true,false,null])
})

// openspec show-session-work D3 to D5.
test('1.2 a change is read where it is worked on, never once archived, and claims leave out epics',async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-work-')))
  t.after(()=>rm(root,{recursive:true,force:true}))
  const put=async(at:string,name:string,tasks:string)=>{
    await mkdir(join(at,'openspec','changes',name),{recursive:true})
    await writeFile(join(at,'openspec','changes',name,'tasks.md'),tasks)
  }
  const tree=join(root,'.worktrees','add-store'), other=join(root,'.worktrees','other')
  await put(root,'add-store','- [ ] A\n'); await put(tree,'add-store','- [x] A\n- [ ] B\n')
  await put(root,'fix-dock','- [ ] A\n'); await put(other,'fix-dock','- [x] A\n')
  await put(other,'only-there','- [ ] A\n'); await put(other,'old-one','- [ ] A\n')
  await mkdir(join(root,'openspec','changes','archive','2026-01-01-old-one'),{recursive:true})
  await mkdir(join(root,'.beads')); await writeFile(join(root,'.beads','metadata.json'),'{}')
  const bd=join(root,'bd')
  const row=(id:string,status:string,type:string,at?:string)=>({id,title:id,status,issue_type:type,started_at:at})
  await writeFile(bd,`#!/bin/sh\necho '${JSON.stringify([row('demo-1','in_progress','epic'),row('demo-2','in_progress','task','2026-01-01T00:00:00Z'),row('demo-3','in_progress','task','2026-01-02T00:00:00Z'),row('demo-4','open','task')])}'\n`)
  await chmod(bd,0o755)
  const work=await readWork(root,[other,tree],{bd})
  assert.deepEqual(Object.fromEntries(work.changes.map(c=>[c.name,[c.completedTasks,c.totalTasks]])),{'add-store':[1,2],'fix-dock':[0,1],'only-there':[0,1]})
  assert.deepEqual(work.claimed.map(i=>[i.id,i.claimedAt]),[['demo-3',Date.parse('2026-01-02T00:00:00Z')],['demo-2',Date.parse('2026-01-01T00:00:00Z')]])
})
