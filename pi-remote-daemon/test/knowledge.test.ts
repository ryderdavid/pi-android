import { test } from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { mkdir, mkdtemp, rm } from 'node:fs/promises'
import { join } from 'node:path'
import { tmpdir } from 'node:os'
import { setTimeout as delay } from 'node:timers/promises'
import { WebSocket } from 'ws'
import { buildServer } from '../src/server.ts'
import { schema } from '../src/config.ts'
import { knowledgeRequest } from '../src/knowledge-policy.ts'

test('only scoped read tools and literal chat prompts in Knowledge',()=>{
  const payload=JSON.parse(knowledgeRequest({cmd:'session.open',id:'a',args:{cwd:'/',tools:['bash']}}))
  assert.deepEqual(payload.args.tools,['knowledge_search'])
  assert.ok(!payload.args.cwd)
  for(const message of ['!id',' /reload','!!pwd']) {
    assert.throws(()=>knowledgeRequest({cmd:'chat.send',id:'b',args:{message}}))
  }
  assert.throws(()=>knowledgeRequest({cmd:'tools.set',id:'c'}))
})

test('real SDK opens a dedicated read-only session and rejects coding requests',{timeout:60000},async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-knowledge-'))
  const knowledgeRoot=join(root,'knowledge'),agentDir=join(root,'agent')
  await mkdir(knowledgeRoot)
  await mkdir(agentDir)
  const config=schema.parse({knowledgeRoot,agentDir,codeRoot:root,bearerToken:randomBytes(32).toString('hex')})
  const app=await buildServer(config)
  t.after(async()=>{await app.close();await rm(root,{recursive:true,force:true})})
  const base=await app.listen({host:'127.0.0.1',port:0})
  const headers={authorization:'Bearer '+config.bearerToken}
  const reply=await app.inject({url:'/api/v1/sessions',method:'POST',headers,payload:{workspaceId:'knowledge'}})
  const {sessionId}=reply.json()
  assert.match(sessionId,/^sess_knowledge_/)
  const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId,{headers})
  t.after(()=>ws.terminate())
  const frames:any[]=[]
  ws.on('message',raw=>{
    const msg=JSON.parse(raw.toString())
    if(msg.kind==='pi_frame')frames.push(JSON.parse(msg.payload))
  })
  const wait=async (predicate:(f:any)=>boolean)=>{
    for(let i=0;i<900;i++){
      const frame=frames.find(predicate)
      if(frame)return frame
      await delay(30)
    }
    throw Error('SDK response timed out')
  }
  const request=async(cmd:string,args={})=>{
    ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({cmd,id:cmd,args})}))
    return wait(f=>f.id===cmd)
  }
  await wait(f=>f.name==='host.ready')
  const opened=await request('session.open',{tools:['bash']})
  assert.equal(opened.ok,true,opened.error?.message)
  const denied=await request('chat.send',{message:'!pwd'})
  assert.equal(denied.ok,false)
  assert.equal(denied.error.code,'DENIED')
  const state=await request('session.snapshot')
  assert.equal(state.ok,true)
  assert.deepEqual(state.data.tools.active,['knowledge_search'])
  assert.ok(!frames.some(f=>f.name==='host.log' && f.data.level==='error'))
})
