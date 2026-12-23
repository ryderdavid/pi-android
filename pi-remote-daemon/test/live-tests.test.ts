import { test } from 'node:test'
import assert from 'node:assert/strict'
import { appendFile, mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { LiveTests } from '../src/live-tests.ts'

// openspec add-live-bench D12.
test('10.1 counts the newest Gradle test task as its events arrive',async t=>{
  const dir=await mkdtemp(join(tmpdir(),'pi-tests-'))
  t.after(()=>rm(dir,{recursive:true,force:true}))
  const tests=new LiveTests(dir)
  assert.equal(await tests.latest(),null)
  const w=(...e:object[])=>appendFile(tests.file,e.map(x=>JSON.stringify(x)+'\n').join(''))
  await w({e:'start',task:':a:test',at:1000},{e:'test',task:':a:test',r:'SUCCESS'},{e:'test',task:':a:test',r:'FAILURE'})
  await appendFile(tests.file,'{"e":"test","task":":a:te')
  assert.deepEqual(await tests.latest(3000),{task:':a:test',passed:1,failed:1,skipped:0,total:null,finished:false,startedMsAgo:2000})
  await appendFile(tests.file,'st","r":"SKIPPED"}\nnot json\n')
  await w({e:'end',task:':a:test',at:2000})
  assert.deepEqual((({skipped,finished})=>({skipped,finished}))((await tests.latest(3000))!),{skipped:1,finished:true})
  await w({e:'start',task:':b:test',at:4000,total:63},{e:'test',task:':a:test',r:'SUCCESS'},{e:'test',task:':b:test',r:'SUCCESS'})
  const run=(await tests.latest(4000))!
  assert.deepEqual([run.task,run.passed,run.total,run.finished],[':b:test',1,63,false])
})
