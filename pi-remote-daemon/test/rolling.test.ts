import {test} from 'node:test'
import assert from 'node:assert/strict'
import {once} from 'node:events'
import {randomBytes,randomUUID} from 'node:crypto'
import {mkdtemp,mkdir,rm} from 'node:fs/promises'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {WebSocket} from 'ws'
import {schema} from '../src/config.ts'
import {buildServer} from '../src/server.ts'
import {PreviousSessions} from '../src/previous-sessions.ts'

test('rolling update keeps authenticated old SDK, shell, history and cursor, starts new sessions locally',
  {timeout:60000},async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-roll-'))
  const config=schema.parse({codeRoot:root,knowledgeRoot:join(root,'.knowledge'),agentDir:join(root,'.agent'),
    watchedProjects:[],adoptSessions:false,bearerToken:randomBytes(32).toString('hex')})
  for(const dir of [config.knowledgeRoot,config.agentDir,join(root,'reader')])await mkdir(dir)
  const before=await buildServer(config)
  const old=await before.listen({host:'127.0.0.1',port:0})
  const previous=new PreviousSessions(config,process.pid,Number(new URL(old).port))
  const after=await buildServer(config,previous)
  const next=await after.listen({host:'127.0.0.1',port:0})
  const sockets:WebSocket[]=[]
  t.after(async()=>{
    for(const ws of sockets)ws.terminate()
    await after.close()
    await before.close()
    await rm(root,{recursive:true,force:true})
  })
  const headers={authorization:'Bearer '+config.bearerToken,'content-type':'application/json'}
  const post=(host:string,id?:string)=>fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'repo:reader',sessionId:id})})
  const {sessionId}=await (await post(old)).json() as {sessionId:string}
  const attach=(host:string,seq=0)=>{
    const socket=new WebSocket(host.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq='+seq,{headers})
    sockets.push(socket)
    const events:any[]=[]
    socket.on('message',raw=>events.push(JSON.parse(raw.toString())))
    const send=(msg:object)=>socket.send(JSON.stringify(msg))
    return {socket,send,events,wait:async (predicate:(e:any)=>boolean)=>{
      for(let i=0;i<500;i++){
        const found=events.find(predicate)
        if(found)return found
        await new Promise(resolve=>setTimeout(resolve,30))
      }
      throw Error('No matching session event')
    }}
  }
  const first=attach(old)
  await first.wait(m=>m.kind==='pi_frame'&&JSON.parse(m.payload).name==='host.ready')
  first.send({kind:'pi_frame',payload:JSON.stringify({id:'open',cmd:'session.open',args:{}})})
  const opened=await first.wait(m=>m.kind==='pi_frame'&&JSON.parse(m.payload).id==='open')
  const tab=randomUUID()
  first.send({kind:'pty_open',tab})
  first.send({kind:'pty_input',tab,payload:'export ROLL_TEST=8642; printf "first-%s\\n" "$ROLL_TEST"\r'})
  const event=await first.wait(m=>m.kind==='pty_output'&&m.payload.includes('first-8642'))
  first.socket.close()
  await once(first.socket,'close')
  assert.equal((await fetch(next+'/api/v1/sessions/'+sessionId+'/history')).status,401)
  assert.equal((await post(next,sessionId)).status,200)
  const snap=await (await fetch(next+'/api/v1/sessions/'+sessionId+'/history',{headers})).json() as any
  assert.equal(snap.state.sessionId,JSON.parse(opened.payload).data.sessionId)
  const second=attach(next,event.seq)
  assert.equal((await second.wait(m=>m.kind==='caught_up')).host,snap.host,'the relay names the process that holds the session')
  second.send({kind:'pty_input',tab,payload:'printf "resumed-%s\\n" "$ROLL_TEST"\r'})
  await second.wait(m=>m.kind==='pty_output'&&m.payload.includes('resumed-8642'))
  assert.ok(second.events.every(e=>!e.seq||e.seq>event.seq))
  assert.equal((await post(next)).status,200)
  for(const host of [old,next]){
    const h=await (await fetch(host+'/api/v1/health',{headers})).json() as any
    assert.equal(h.sessions,1)
  }
  const chat=(host:string,sessionId?:string)=>fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'knowledge',sessionId})})
  const priorChat=await (await chat(old)).json() as {sessionId:string}
  assert.match(priorChat.sessionId,/^sess_knowledge_/)
  assert.equal((await chat(next,priorChat.sessionId)).status,200)
  assert.equal((await post(next,priorChat.sessionId)).status,409)
  assert.equal((await post(next,'sess_'+randomUUID())).status,404)
  assert.equal((await fetch(next+'/api/v1/sessions/'+sessionId,{headers:{authorization:headers.authorization},method:'DELETE'})).status,204)
})
