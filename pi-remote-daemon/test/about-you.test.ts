import test from 'node:test'
import assert from 'node:assert/strict'
import {mkdtempSync,rmSync,writeFileSync,readFileSync,readdirSync,statSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {AboutYou} from '../src/about-you.ts'
import type {CardCall} from '../src/agent-cards.ts'

test('text batches never travel as chat or survive the owner call',async t=>{
  const root=mkdtempSync(join(tmpdir(),'about-'))
  t.after(()=>rmSync(root,{force:true,recursive:true}))
  const about=new AboutYou(root),files=[{name:'sample.md',text:'long '.repeat(45000)},{name:'two.txt',text:'short'}]
  const link={cardCall:async (call:CardCall)=>{
    assert.equal(call.name,'ownerProfile')
    assert.ok(!JSON.stringify(call).includes('long'))
    const f=join(root,'about-'+call.args.upload+'.json')
    assert.equal(statSync(f).mode&0o777,0o600)
    assert.deepEqual(JSON.parse(readFileSync(f,'utf8')),files)
    return {value:true}
  }}
  assert.deepEqual(await about.call(link,{op:'import',files}),{value:true})
  await assert.rejects(about.call({cardCall:async()=>{throw Error('offline')}},{op:'import',files}))
  assert.deepEqual(readdirSync(root),[])
  for(const name of ['../pi.txt','x.png'])assert.deepEqual(await about.call(link,{op:'import',files:[{name,text:'x'}]}),{error:'invalid'})
  assert.deepEqual(await about.call(link,{op:'load',upload:'some-path'}),{error:'invalid'})
})

test('explicit source choices, expiry, secret and action exclusion',t=>{
  const root=mkdtempSync(join(tmpdir(),'about-'))
  t.after(()=>rmSync(root,{force:true,recursive:true}))
  const about=new AboutYou(root),allow=(research:boolean)=>writeFileSync(join(root,'about-you.json'),JSON.stringify({version:1,sharing:{research}}))
  about.note('research','not opted in')
  allow(true)
  about.note('research','A2UI action: {}')
  about.note('research','password: hidden')
  about.note('conversations','not shared')
  about.note('research','Building a sailboat')
  assert.equal(about.read('research').length,1)
  assert.deepEqual(about.read('conversations'),[])
  allow(false);assert.deepEqual(about.read('research'),[])
  allow(true);assert.deepEqual(about.read('research'),[])
  about.note('research','An old question',0)
  assert.deepEqual(about.read('research'),[])
})
