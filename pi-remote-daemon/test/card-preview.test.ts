import assert from 'node:assert/strict'
import {test} from 'node:test'
import {setTimeout as delay} from 'node:timers/promises'
import {CardPreview} from '../src/card-preview.ts'
import {AssistantLink} from '../src/assistant-link.ts'

const request={surface:{surfaceId:'test',components:[{}]}}
const signal=new AbortController().signal
const worker=`
require('node:readline').createInterface({input:process.stdin}).on('line',line=>{
  const id=JSON.parse(line).surface.surfaceId
  if(id==='hang')return
  if(id==='bad')return console.log('PI_CARD:{}')
  console.log('PI_CARD:'+JSON.stringify({error:'refused',message:process.pid+':'+id}))
})`

test('serialize, reuse and idle out; a malformed reply or cancellation cannot answer the next request',async t=>{
  const preview=new CardPreview([process.execPath,'-e',worker],80)
  t.after(()=>preview.close())
  const draw=async(surfaceId:string,s=signal)=>{
    const value=await preview.draw({surface:{...request.surface,surfaceId}},s)
    return value&&'error' in value?value.message:null
  }
  const [one,two]=await Promise.all([draw('one'),draw('two')])
  assert.match(one!,/^\d+:one$/)
  assert.equal(two,one!.replace('one','two'))
  await delay(180)
  assert.notEqual(await draw('one'),one)
  assert.equal(await draw('bad'),null)
  const stop=new AbortController()
  const hung=draw('hang',stop.signal)
  await delay(30)
  stop.abort()
  assert.equal(await hung,null)
  assert.match((await draw('ok'))!,/:ok$/)
  preview.close()
  assert.equal(await draw('late'),null)
})

test('local success goes to the drawer, failure falls back, invalid requests never spawn',async()=>{
  const value={pictures:[],faults:[]}
  let calls=0, fallback=0
  const o={preview:{draw:async()=>++calls===1?value:null},out:{ask:()=>{fallback++;return false}}}
  const link=Object.assign(Object.create(AssistantLink.prototype),{drawings:new Map(),o}) as AssistantLink
  await link.draw({},signal)
  assert.equal(calls,0)
  assert.deepEqual(await link.draw(request,signal),{...value,by:'drawer'})
  assert.equal(fallback,0)
  assert.equal((await link.draw(request,signal) as any).error,'phone_away')
  assert.equal(fallback,1)
})
