import test from 'node:test'
import assert from 'node:assert/strict'
import { setTimeout as delay } from 'node:timers/promises'
import { studio } from './studio-harness.ts'

// Test double on the resident SDK bus. No local files, models, settings or other packages are needed.
const fixture=`export default pi=>{
  pi.on("session_start",(_e,ctx)=>{ctx.ui.setStatus("computer","test computer");ctx.ui.setStatus("about","1")})
  pi.events.on("a2ui:call", async q=>{
    if(q.name!=="ownerProfile")return
    q.claimed=true
    const sources=new Map()
    pi.events.emit("feed:sources",{reply:(k,v)=>sources.set(k,v)})
    const n=(await sources.get("research")("research", new AbortController().signal)).length
    pi.events.emit("a2ui:result",{callId:q.callId,value:{surface:q.surfaceId,n}})
  })
}`

test('only a paired owner targeting this assistant reaches settings and receives enabled owner evidence',async t=>{
  const times={pauses:[0,50],steadyMs:60000,readyMs:15000,lockMs:100}
  const lab=await studio(t,{assistant:{times,extension:fixture}})
  const call=(path:string,body:object,extra:Record<string,string>={})=>lab.api('agent/'+path,body,'POST',extra)
  assert.equal((await call('about',{op:'load'},{authorization:''})).status,401)
  assert.equal((await call('about',{op:'load'},{'x-pi-agent':'not-this-assistant'})).status,409)
  for(let i=0;i<120;i++){
    if((await lab.api('agent/view')).json?.link==='live')break
    await delay(50)
  }
  assert.equal((await lab.api('agent/view')).json.link,'live')
  const blocked=await call('card/call',{name:'ownerProfile',surfaceId:'owner-settings',callId:'c',args:{op:'load'}})
  assert.notEqual(blocked.status,200)
  const load=async()=> (await call('about',{op:'load'})).json.value
  assert.deepEqual(await load(),{surface:'owner-settings',n:0})
  const {writeFile,mkdir}=await import('node:fs/promises')
  const {join}=await import('node:path')
  const dir=join(lab.assistantDir,'about')
  await mkdir(dir,{recursive:true,mode:0o700})
  const allow=(research:boolean)=>writeFile(join(dir,'about-you.json'),JSON.stringify({version:1,sharing:{research}}))
  const research=await lab.open('knowledge')
  await research.turn('An early unshared question')
  await allow(true)
  await research.turn('A fresh shared question')
  assert.equal((await load()).n,1)
  await allow(false)
  assert.equal((await load()).n,0)
})
