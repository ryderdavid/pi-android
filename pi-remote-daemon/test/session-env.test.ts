import { test } from 'node:test'
import assert from 'node:assert/strict'
import { WebSocket } from 'ws'
import { randomBytes,randomUUID } from 'node:crypto'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { mkdtemp,mkdir,writeFile,rm } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { sessionEnv } from '../src/session.ts'

// pia-ya7: the daemon may run with NODE_ENV=production, but its sessions must not inherit it.
test('sessionEnv drops NODE_ENV and keeps everything else',()=>{
  assert.deepEqual(sessionEnv({NODE_ENV:'production',PATH:'/bin',HOME:'/h'}),{PATH:'/bin',HOME:'/h'})
  const env={NODE_ENV:'production'}
  sessionEnv(env)
  assert.equal(env.NODE_ENV,'production','the daemon keeps its own value')
})

test('a session host and its terminal do not see the daemon NODE_ENV',{timeout:60000},async t=>{
  const before=process.env.NODE_ENV
  process.env.NODE_ENV='production'
  const root=await mkdtemp(join(tmpdir(),'pi-session-env-'))
  const codeRoot=join(root,'code'), agentDir=join(root,'agent'), knowledgeRoot=join(root,'knowledge')
  for(const path of [join(codeRoot,'sample'),join(agentDir,'extensions'),knowledgeRoot]) await mkdir(path,{recursive:true})
  await writeFile(join(agentDir,'extensions','env-check.ts'),`
    export default function(pi) {
      pi.on("session_start",(_event,ctx)=>ctx.ui.notify("NODE_ENV=["+(process.env.NODE_ENV??"unset")+"]","info"))
    }`)
  const config=schema.parse({codeRoot,agentDir,knowledgeRoot,bearerToken:randomBytes(32).toString('hex'),watchedProjects:[]})
  const app=await buildServer(config)
  const sockets:WebSocket[]=[]
  t.after(async()=>{
    for(const s of sockets)s.terminate()
    await app.close()
    await rm(root,{recursive:true,force:true})
    if(before===undefined)delete process.env.NODE_ENV; else process.env.NODE_ENV=before
  })
  const base=await app.listen({host:'127.0.0.1',port:0})
  const headers={authorization:'Bearer '+config.bearerToken}
  const created=await fetch(base+'/api/v1/sessions',{method:'POST',headers:{...headers,'content-type':'application/json'},body:JSON.stringify({workspaceId:'repo:sample'})})
  const {sessionId}=await created.json() as any
  const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq=0',{headers})
  sockets.push(ws)
  const received:any[]=[]
  ws.on('message',raw=>{
    const envelope=JSON.parse(raw.toString())
    if(envelope.kind==='pi_frame')envelope.frame=JSON.parse(envelope.payload)
    received.push(envelope)
  })
  const wait=async(predicate:(m:any)=>boolean)=>{
    for(let i=0;i<1500;i++){const m=received.find(predicate);if(m)return m;await delay(20)}
    throw Error('Timed out, observed '+received.map(m=>m.frame?.name??m.kind).join(','))
  }
  await new Promise(resolve=>ws.once('open',resolve))
  await wait(m=>m.frame?.name==='host.ready')
  ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id:'open',cmd:'session.open',args:{}})}))
  const note=await wait(m=>m.frame?.name==='ui.notify'&&String(m.frame.data.message).startsWith('NODE_ENV='))
  assert.equal(note.frame.data.message,'NODE_ENV=[unset]')
  const tab=randomUUID()
  ws.send(JSON.stringify({kind:'pty_open',tab}))
  ws.send(JSON.stringify({kind:'pty_input',tab,payload:'printf "PTY-ENV-[%s]\\n" "${NODE_ENV-unset}"\r'}))
  await wait(m=>m.kind==='pty_output'&&m.payload.includes('PTY-ENV-[unset]'))
})
