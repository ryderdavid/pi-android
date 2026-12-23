import { test } from 'node:test'
import assert from 'node:assert/strict'
import { appendFile, mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { specChats, workOf } from '../src/spec-chats.ts'
import type { PlanChange } from '../src/plan-progress.ts'

// openspec bench-jump-and-gutter D1 to D3.
const change=(name:string,...issues:string[])=>({name,issues}) as unknown as PlanChange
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
  const list=()=>specChats([root],folders,[change('add-store','demo-1'),change('fix-dock','demo-7')])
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
