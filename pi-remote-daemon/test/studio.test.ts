import { test } from 'node:test'
import assert from 'node:assert/strict'
import { WebSocket } from 'ws'
import { randomBytes,randomUUID } from 'node:crypto'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { mkdtemp,mkdir,writeFile,symlink,rm } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'
import { schema } from '../src/config.ts'
import { Replay } from '../src/session.ts'
import { buildServer } from '../src/server.ts'

test('cursor at eviction boundary, byte budget and invalid future cursor',()=>{
  const replay=new Replay(2)
  const first=replay.push({payload:'a'})
  assert.deepEqual(replay.after(0),[first])
  const second=replay.push({payload:'b'})
  const third=replay.push({payload:'c'})
  assert.equal(replay.after(0),null)
  assert.deepEqual(replay.after(1),[second,third])
  assert.deepEqual(replay.after(3),[])
  assert.equal(replay.after(4),null)
  const bounded=new Replay(2000,70)
  bounded.push({payload:'π'.repeat(50)})
  assert.equal(bounded.bytes,0)
  assert.equal(bounded.after(0),null)
})

test('real SDK host and PTY over authenticated loopback, reconnect and eviction',{timeout:60000},async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-studio-test-'))
  const codeRoot=join(root,'code'), agentDir=join(root,'agent'), knowledgeRoot=join(root,'knowledge')
  const cwd=join(codeRoot,'sample')
  for(const path of [cwd,agentDir,knowledgeRoot]) await mkdir(path,{recursive:true})
  await writeFile(join(cwd,'test.txt'),'ABCDEF')
  await mkdir(join(agentDir,'extensions'),{recursive:true})
  await writeFile(join(agentDir,'extensions','studio-check.ts'),`
    export default function(pi) {
      pi.on("session_start",(_event,ctx)=>{
        ctx.ui.setWidget("studio-check",(tui)=>{
          let key = "initial"
          return {
            render:width=>["studio-check "+width+" "+key],
            handleInput:data=>{key=data; tui.requestRender()},
            invalidate:()=>{}
          }
        })
      })
    }`)
  await symlink(agentDir,join(cwd,'outside'))
  const config=schema.parse({codeRoot,agentDir,knowledgeRoot,bearerToken:randomBytes(32).toString('hex'),ringBufferSize:24})
  const app=await buildServer(config)
  const sockets:WebSocket[]=[]
  t.after(async()=>{for(const s of sockets)s.terminate();await app.close();await rm(root,{recursive:true,force:true})})
  const base=await app.listen({host:'127.0.0.1',port:0})
  const headers={authorization:'Bearer '+config.bearerToken}
  const api=(path:string,body?:object)=>fetch(base+'/api/v1/'+path,{headers:{...headers,'content-type':'application/json'},method:body?'POST':'GET',body:body?JSON.stringify(body):undefined})
  assert.equal((await fetch(base+'/api/v1/health')).status,401)
  const upgrade=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/unknown',{headers:{authorization:'Bearer bad'}})
  upgrade.on('error',()=>{})
  assert.equal(await new Promise<number>((resolve,reject)=>{
    upgrade.once('open',()=>reject(Error('Unexpected connection')))
    upgrade.once('unexpected-response',(_,response)=>{response.resume();resolve(response.statusCode!);upgrade.terminate()})
  }),401)
  assert.equal((await (await api('health')).json() as any).sessions,0)
  assert.equal((await api('workspaces/repo:sample/files?path=outside')).status,403)
  assert.equal((await api('workspaces/repo:sample/files?path=..%2F')).status,403)
  // The phone's board viewer reads design boards this way (openspec add-design-board-viewer).
  await mkdir(join(config.codeRoot,'sample','design/boards/tide/.renders/1'),{recursive:true})
  await writeFile(join(config.codeRoot,'sample','design/boards/tide/.renders/1/a-home.png'),Buffer.alloc(300000,7))
  const piece=async(offset:number)=>Buffer.from((await (await api('workspaces/repo:sample/files?path=design/boards/tide/.renders/1/a-home.png&length=262144&offset='+offset)).json() as any).base64,'base64').length
  assert.deepEqual([await piece(0),await piece(262144)],[262144,300000-262144])
  assert.equal((await api('workspaces/repo:sample/files?path=design/boards/gone/.renders/manifest.json')).status,404)
  const data=await (await api('workspaces/repo:sample/files?path=test.txt&offset=1&length=3')).json() as any
  assert.equal(Buffer.from(data.base64,'base64').toString(),'BCD')
  const workspaceId='repo:sample'
  const {sessionId}=await (await api('sessions',{workspaceId})).json() as any
  assert.ok(sessionId)
  const connect=(afterSeq:number)=>{
    const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq='+afterSeq,{headers})
    sockets.push(ws)
    const received:any[]=[]
    let error:Error|undefined
    ws.on('error',e=>{error=e})
    ws.on('message',raw=>{
      const envelope=JSON.parse(raw.toString())
      if (envelope.kind==='pi_frame') envelope.frame=JSON.parse(envelope.payload)
      received.push(envelope)
    })
    async function wait(predicate:(msg:any)=>boolean) {
      for(let i=0;i<1000;i++) {
        const message=received.find(predicate)
        if(message)return message
        if(error)throw error
        await delay(20)
      }
      throw Error('Timed out, observed '+received.map(m=>m.frame?.name??m.frame?.id??m.kind).join(','))
    }
    const send=(frame:object)=>ws.send(JSON.stringify(frame))
    const cmd=(id:string,cmd:string,args={})=>send({kind:'pi_frame',payload:JSON.stringify({id,cmd,args})})
    return {ws,wait,cmd,send,received}
  }
  const a=connect(0)
  const ready=await a.wait(m=>m.frame?.name==='host.ready')
  assert.equal(ready.frame.data.engine,'coding-agent')
  a.cmd('open','session.open')
  const opened=await a.wait(m=>m.frame?.id==='open')
  assert.equal(opened.frame.ok,true,JSON.stringify(opened.frame.error))
  const sdkSessionId=opened.frame.data.sessionId
  const surface=(await a.wait(m=>m.frame?.name==='ui.surface' &&
    m.frame.data.lines[0]?.startsWith('studio-check '))).frame.data
  a.cmd('input','ui.input',{surfaceId:surface.surfaceId,data:'Z'})
  assert.equal((await a.wait(m=>m.frame?.id==='input')).frame.data.handled,true)
  await a.wait(m=>m.frame?.name==='ui.surface' && m.frame.data.rev>surface.rev &&
    m.frame.data.lines[0].endsWith(' Z'))
  const tab=randomUUID()
  a.send({kind:'pty_open',tab})
  a.send({kind:'pty_resize',tab,rows:32,cols:96})
  a.send({kind:'pty_input',tab,payload:"printf 'CHECK-%s\\n' 2468; stty size\r"})
  await a.wait(m=>m.kind==='pty_output'&&m.payload.includes('CHECK-2468'))
  const size=await a.wait(m=>m.kind==='pty_output'&&m.payload.includes('32 96'))
  a.cmd('ping','host.ping')
  const pong=await a.wait(m=>m.frame?.id==='ping')
  a.ws.terminate()
  const b=connect(size.seq)
  await b.wait(m=>m.kind==='caught_up')
  assert.equal(b.received.filter(m=>m.seq===pong.seq).length,1)
  assert.equal(b.received[0].seq,size.seq+1)
  for(let i=0;i<30;i++) b.cmd('p'+i,'host.ping')
  await b.wait(m=>m.frame?.id==='p29')
  const c=connect(0)
  await c.wait(m=>m.kind==='resync_required')
  const snapshot=await (await api('sessions/'+sessionId+'/history')).json() as any
  assert.equal(snapshot.state.sessionId,sdkSessionId)
  assert.ok(Array.isArray(snapshot.history))
  const light=await (await api('sessions/'+sessionId+'/history?messages=0')).json() as any
  assert.equal(light.state.sessionId,sdkSessionId)
  assert.ok(light.headSeq>=snapshot.headSeq&&light.ready)
  assert.ok(!('history' in light)&&!('messages' in light.state),'attaching does not transfer the conversation')
  const d=connect(snapshot.headSeq)
  await d.wait(m=>m.kind==='caught_up')
  d.cmd('again','host.ping')
  assert.ok((await d.wait(m=>m.frame?.id==='again')).frame.ok)
  d.send({kind:'pty_close',tab})
  await d.wait(m=>m.kind==='pty_exit')
  assert.equal((await api('sessions',{workspaceId:'knowledge',sessionId})).status,409)
  assert.equal((await fetch(base+'/api/v1/sessions/'+sessionId,{method:'DELETE',headers})).status,204)
})
