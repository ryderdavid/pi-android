import { test } from 'node:test'
import assert from 'node:assert/strict'
import { appendFile, mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { chatWork, specChats, workOf } from '../src/spec-chats.ts'
import type { PlanChange, PlanIssue } from '../src/plan-progress.ts'

// openspec bench-jump-and-gutter D1 to D3.
const change=(name:string,...issues:string[])=>({name,issues,completedTasks:0,totalTasks:1}) as unknown as PlanChange
const spec=(name:string,file='tasks.md')=>`openspec/changes/${name}/${file}`

test('1.1 work is an edit, a writing command or a claim, never a bulk command or a look',()=>{
  const bash=(command:string)=>workOf('bash',{command})
  assert.deepEqual(workOf('edit',{path:'/r/'+spec('add-store')}),{changes:['add-store'],issues:[]})
  assert.equal(workOf('read',{path:spec('add-store')}),undefined)
  assert.equal(workOf('edit',{path:spec('archive/2026-01-01-old')}),undefined)
  assert.equal(bash('cat '+spec('add-store')+' 2>/dev/null'),undefined)
  assert.deepEqual(bash(`sed -i '' s/a/b/ `+spec('add-store'))?.changes,['add-store'])
  assert.equal(bash(`python3 x > /tmp/y; cat ${spec('add-store')} ${spec('fix-dock')}`),undefined)
  assert.deepEqual(bash('bd close demo-1 demo-2 --reason "see demo-9"')?.issues,['demo-1','demo-2'])
  assert.deepEqual(workOf('codemode',{code:`await tools.edit({path:'${spec('add-store')}'})`})?.changes,['add-store'])
})

test('1.1 lists chats per change, newest work first, by folder, and follows files as they grow',async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-spec-chats-'))
  t.after(()=>rm(root,{recursive:true,force:true}))
  await mkdir(join(root,'sub'))
  let n=0
  const call=(at:string,name:string,args:object,isError=false)=>{
    const id='c'+(++n)
    return JSON.stringify({type:'message',timestamp:at,message:{role:'assistant',content:[{type:'toolCall',id,name,arguments:args}]}})+'\n'
      +JSON.stringify({type:'message',timestamp:at,message:{role:'toolResult',toolCallId:id,isError,content:[]}})+'\n'
  }
  const chat=(file:string,cwd:string,...lines:string[])=>writeFile(join(root,file),JSON.stringify({type:'session',cwd})+'\n'
    +JSON.stringify({type:'message',message:{role:'user',content:[{type:'text',text:'First  words'}]}})+'\n'+lines.join(''))
  await chat('a_1.jsonl','/code/reader',call('2026-01-01T00:00:00Z','edit',{path:spec('add-store')}),JSON.stringify({type:'session_info',name:'Store work'})+'\n')
  await chat('sub/b_2.jsonl','/code/reader/.worktrees/x',call('2026-01-02T00:00:00Z','bash',{command:'bd update demo-1 --claim'}))
  await chat('c_3.jsonl','/elsewhere',call('2026-01-03T00:00:00Z','edit',{path:spec('add-store')}))
  await chat('d_4.jsonl','/code/reader',call('2026-01-04T00:00:00Z','edit',{path:spec('add-store')},true),call('2026-01-04T00:00:00Z','bash',{command:'bd close demo-1 demo-7'}))
  const folders=new Map([['/code/reader','repo:reader'],['/code/reader/.worktrees/x','worktree:reader:x']])
  const list=async()=>(await specChats([root],folders,{changes:[change('add-store','demo-1'),change('fix-dock','demo-7')],claimed:[]})).chats
  let chats=await list()
  assert.deepEqual(chats['add-store'].map(c=>[c.name,c.firstMessage,c.workspaceId]),[[null,'First words','worktree:reader:x'],['Store work','First words','repo:reader']])
  assert.deepEqual(chats['fix-dock'],[],'issues of two changes in one command count for neither')
  // Half a line is left for the next read.
  const more=call('2026-01-05T00:00:00Z','write',{path:spec('fix-dock','design.md')})
  await appendFile(join(root,'a_1.jsonl'),more.slice(0,40))
  assert.deepEqual((await list())['fix-dock'],[])
  await appendFile(join(root,'a_1.jsonl'),more.slice(40))
  chats=await list()
  assert.deepEqual(chats['fix-dock'].map(c=>[c.name,c.workedAt]),[['Store work',Date.parse('2026-01-05T00:00:00Z')]])
  await rm(join(root,'a_1.jsonl'))
  assert.equal((await list())['add-store'].length,1)
})

// openspec show-session-work D1, D2.
test('1.1 a claim is a bd update that claims; the output names an id behind a variable',()=>{
  const bash=(command:string)=>workOf('bash',{command})
  assert.deepEqual(bash('bd update demo-1 --claim')?.claimed,['demo-1'])
  assert.deepEqual(bash('bd update demo-1 demo-2 --status=in_progress; bd close demo-3')?.claimed,['demo-1','demo-2'])
  assert.deepEqual(bash('bd update demo-1 -s in_progress')?.claimed,['demo-1'])
  for(const other of ['bd close demo-1','bd update demo-1 --notes "--x"','bd update demo-1 --status open'])assert.equal(bash(other)?.claimed,undefined,other)
  assert.equal(bash('bd update $E.1 --claim | head -1')?.unnamed,true)
  assert.equal(bash('bd update $E.1 --claim; bd update demo-2 --notes x')?.unnamed,undefined,'the output would name both')
})

test('1.2 the bead a chat holds and the change it worked on last',async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-chat-work-'))
  t.after(()=>rm(root,{recursive:true,force:true}))
  let n=0
  const day=(d:number)=>`2026-01-0${d}T00:00:00Z`
  const call=(d:number,command:string,out='')=>{
    const id='c'+(++n)
    return JSON.stringify({type:'message',timestamp:day(d),message:{role:'assistant',content:[{type:'toolCall',id,name:'bash',arguments:{command}}]}})+'\n'
      +JSON.stringify({type:'message',timestamp:day(d),message:{role:'toolResult',toolCallId:id,content:[{type:'text',text:out}]}})+'\n'
  }
  const touch=(d:number,name:string)=>call(d,'git add '+spec(name))
  const chat=(file:string,started:number,...lines:string[])=>writeFile(join(root,file+'.jsonl'),JSON.stringify({type:'session',timestamp:day(started),cwd:'/code/reader'})+'\n'+lines.join(''))
  const claim=call(2,'bd update demo-1 --claim')
  await chat('a',1,claim)
  await chat('fork',3,claim)
  await chat('b',1,call(2,'bd update demo-2 --claim'))
  await chat('c',1,call(4,'bd update $I --claim','✓ Updated issue: demo-2 — Later'))
  await chat('d',1,touch(2,'add-store'),touch(3,'fix-dock'))
  await chat('e',1,touch(2,'add-store'),touch(3,'done-one'))
  await chat('f',1,call(2,'bd update demo-3 --claim'),call(3,'bd close demo-1'))
  await chat('g',1,'')
  const issue=(id:string,claimedAt?:string)=>({id,title:'T '+id,status:'in_progress',priority:2,type:'task',...(claimedAt?{claimedAt:Date.parse(claimedAt)}:{})}) as PlanIssue
  const done={...change('done-one'),completedTasks:1}
  const plan={changes:[change('add-store','demo-1'),change('fix-dock'),done],claimed:[issue('demo-1',day(2)),issue('demo-2'),issue('demo-3',day(5))]}
  let reads=0
  const project={folders:new Set(['/code/reader']),read:async()=>{reads++;return plan}}
  const idle={folders:new Set(['/code/idle']),read:async()=>{throw Error('a board nobody worked on is not read')}}
  const work=await chatWork([root],[project,idle])
  const at=(f:string)=>work[join(root,f+'.jsonl')]
  assert.deepEqual(at('a'),{change:'add-store',issue:{id:'demo-1',title:'T demo-1'}})
  assert.deepEqual(at('fork'),{change:'add-store',issue:null},'the fork worked on it, its parent holds the bead')
  assert.equal(at('b'),undefined,'claimed again by another chat')
  assert.deepEqual(at('c'),{change:null,issue:{id:'demo-2',title:'T demo-2'}})
  assert.deepEqual(at('d'),{change:'fix-dock',issue:null})
  assert.equal(at('e'),undefined,'its latest change is finished, and an older one is not shown instead')
  assert.deepEqual(at('f'),{change:'add-store',issue:null},'demo-3 was claimed again after this chat had it')
  assert.equal(at('g'),undefined)
  assert.equal(reads,1)
  const {chats,claims}=await specChats([root],new Map([['/code/reader','repo:reader']]),plan)
  assert.deepEqual(Object.keys(claims).sort(),['demo-1','demo-2'])
  assert.equal(claims['demo-1'].file,join(root,'a.jsonl'))
  assert.equal(chats['add-store'].find(c=>c.file===join(root,'d.jsonl'))?.current,false,'it has moved on')
  assert.equal(chats['fix-dock'][0].current,true)
})
