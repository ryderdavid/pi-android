import {test} from 'node:test'
import assert from 'node:assert/strict'
import {randomBytes,randomUUID} from 'node:crypto'
import {mkdtemp,mkdir,rm,writeFile,realpath} from 'node:fs/promises'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {WebSocket} from 'ws'
import {schema} from '../src/config.ts'
import {buildServer} from '../src/server.ts'
import {PreviousSessions} from '../src/previous-sessions.ts'
import {Session} from '../src/session.ts'

test('turn state and idleness come from the host events', ()=>{
  const s={running:false,closed:false,terminals:new Map(),lastActivity:0,sessionFile:undefined as string|undefined}
  const track=(frame:object)=>Session.prototype.track.call(s as any,frame)
  track({name:'session.bound',data:{sessionFile:'/a.jsonl'}})
  assert.equal(s.sessionFile,'/a.jsonl')
  track({name:'agent',data:{type:'agent_start'}})
  assert.equal(s.running,true)
  assert.equal(Session.prototype.idle.call(s as any,0,1000),false)
  track({name:'agent',data:{type:'agent_settled'}})
  assert.equal(s.running,false)
  assert.equal(Session.prototype.idle.call(s as any,500,1000),true)
  assert.equal(Session.prototype.idle.call(s as any,500,400),false, 'a frame inside the quiet period keeps it busy')
  s.terminals.set('t',{})
  assert.equal(Session.prototype.idle.call(s as any,0,1000),false, 'an open terminal keeps it busy')
})

async function setup(t:any) {
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-live-')))
  const config=schema.parse({codeRoot:root,knowledgeRoot:join(root,'.knowledge'),agentDir:join(root,'.agent'),
    watchedProjects:[],adoptSessions:false,adoptIntervalMs:100,handoverQuietMs:150,bearerToken:randomBytes(32).toString('hex')})
  for(const dir of [config.knowledgeRoot,join(config.agentDir,'sessions'),join(root,'reader'),join(root,'other')])await mkdir(dir,{recursive:true})
  // A conversation started in `reader`, written the way the SDK writes one.
  const conversation=async(cwd:string)=>{
    const file=join(config.agentDir,'sessions',randomUUID()+'.jsonl')
    const now=new Date().toISOString()
    await writeFile(file,JSON.stringify({type:'session',version:3,id:randomUUID(),timestamp:now,cwd})+'\n'+
      JSON.stringify({type:'message',id:'m1',parentId:null,timestamp:now,message:{role:'user',content:[{type:'text',text:'hello'}],timestamp:Date.now()}})+'\n')
    return file
  }
  const headers={authorization:'Bearer '+config.bearerToken,'content-type':'application/json'}
  const cleanup:(()=>Promise<unknown>|void)[]=[]
  t.after(async()=>{for(const f of cleanup.reverse())await f();await rm(root,{recursive:true,force:true})})
  return {root,config,conversation,headers,cleanup}
}

test('opening a conversation file starts one process for it, and the listing reports it', {timeout:60000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const app=await buildServer(config); cleanup.push(()=>app.close())
  const host=await app.listen({host:'127.0.0.1',port:0})
  const file=await conversation(join(root,'reader'))
  const open=(body:object)=>fetch(host+'/api/v1/sessions',{method:'POST',headers,body:JSON.stringify(body)})
  const first=await open({workspaceId:'repo:reader',sessionFile:file})
  assert.equal(first.status,200)
  const {sessionId}=await first.json() as any
  const again=await (await open({workspaceId:'repo:reader',sessionFile:file})).json() as any
  assert.equal(again.sessionId,sessionId,'a live conversation is attached, never opened twice')
  const listing=await (await fetch(host+'/api/v1/sessions',{headers})).json() as any
  const mine=listing.sessions.find((s:any)=>s.sessionId===sessionId)
  assert.equal(await realpath(mine.sessionFile),file)
  assert.equal(mine.running,false)
  assert.equal(mine.workspaceId,'repo:reader')
  const snap=await (await fetch(host+'/api/v1/sessions/'+sessionId+'/history',{headers})).json() as any
  assert.equal(snap.state.sessionFile && await realpath(snap.state.sessionFile),file)
  // Refusals: outside the session folders, another project's conversation, Chat's kind, unauthenticated.
  assert.equal((await open({workspaceId:'repo:reader',sessionFile:'/etc/hosts'})).status,403)
  assert.equal((await open({workspaceId:'repo:other',sessionFile:file})).status,409)
  assert.equal((await open({workspaceId:'knowledge',sessionFile:file})).status,403)
  assert.equal((await fetch(host+'/api/v1/sessions')).status,401)
})

test('a newer daemon moves idle sessions onto itself and clients follow the same ID', {timeout:90000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const before=await buildServer(config); cleanup.push(()=>before.close())
  const old=await before.listen({host:'127.0.0.1',port:0})
  const open=(host:string,file:string)=>fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'repo:reader',sessionFile:file})}).then(r=>r.json()) as Promise<any>
  const idle=await open(old,await conversation(join(root,'reader')))
  const busy=await open(old,await conversation(join(root,'reader')))
  // A client stays attached to the idle one; an open terminal keeps the other from moving.
  const socket=new WebSocket(old.replace('http:','ws:')+'/ws/v1/sessions/'+idle.sessionId+'?afterSeq=0',{headers})
  const closed=new Promise<number>(resolve=>socket.on('close',code=>resolve(code)))
  const term=new WebSocket(old.replace('http:','ws:')+'/ws/v1/sessions/'+busy.sessionId+'?afterSeq=0',{headers})
  await new Promise(resolve=>term.once('open',resolve))
  const tab=randomUUID()
  term.send(JSON.stringify({kind:'pty_open',tab}))
  cleanup.push(()=>{socket.terminate();term.terminate()})
  const previous=new PreviousSessions(config,process.pid,Number(new URL(old).port))
  const after=await buildServer({...config,adoptSessions:true},previous); cleanup.push(()=>after.close())
  const next=await after.listen({host:'127.0.0.1',port:0})
  const health=async(host:string)=>(await (await fetch(host+'/api/v1/health',{headers})).json() as any).sessions
  const code=await closed
  assert.equal(code,4009,'the idle session moved and its client was told to reconnect')
  assert.equal(await health(next),1,'the idle session moved')
  assert.equal(await health(old),1,'the session with a terminal stayed')
  const moved=await (await fetch(next+'/api/v1/sessions/'+idle.sessionId+'/history',{headers})).json() as any
  assert.ok(moved.state.sessionFile,'the same ID answers on the newer daemon, with its conversation open')
  // Closing the terminal lets the second one move too.
  term.send(JSON.stringify({kind:'pty_close',tab}))
  for(let i=0;i<200&&await health(old)>0;i++)await new Promise(r=>setTimeout(r,100))
  assert.equal(await health(old),0)
  assert.equal(await health(next),2)
  const listing=await (await fetch(next+'/api/v1/sessions',{headers})).json() as any
  assert.deepEqual(listing.sessions.map((s:any)=>s.sessionId).sort(),[idle.sessionId,busy.sessionId].sort())
})

test('frames sent while a session is frozen wait, and are delivered once', {timeout:60000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const app=await buildServer(config); cleanup.push(()=>app.close())
  const host=await app.listen({host:'127.0.0.1',port:0})
  const {sessionId}=await (await fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'repo:reader',sessionFile:await conversation(join(root,'reader'))})})).json() as any
  const step=(name:string)=>fetch(host+'/api/v1/sessions/'+sessionId+'/handover/'+name,{method:'POST',headers,body:'{}'})
  assert.equal((await step('begin')).status,409,'not quiet yet')
  await new Promise(r=>setTimeout(r,300))
  const socket=new WebSocket(host.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq=999999',{headers})
  cleanup.push(()=>socket.terminate())
  // A cursor past the head asks for a snapshot; attach from the current head instead.
  await new Promise(resolve=>socket.once('close',resolve))
  const head=(await (await fetch(host+'/api/v1/sessions/'+sessionId+'/history',{headers})).json() as any).headSeq
  await new Promise(r=>setTimeout(r,300))
  const begun=await step('begin')
  assert.equal(begun.status,200)
  assert.ok((await begun.json() as any).sessionFile)
  const live=new WebSocket(host.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq='+head,{headers})
  cleanup.push(()=>live.terminate())
  const replies:any[]=[]
  live.on('message',raw=>{const m=JSON.parse(raw.toString());if(m.kind==='pi_frame'){const f=JSON.parse(m.payload);if(f.id==='during')replies.push(f)}})
  await new Promise(resolve=>live.once('open',resolve))
  live.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id:'during',cmd:'host.hello',args:{}})}))
  await new Promise(r=>setTimeout(r,500))
  assert.equal(replies.length,0,'held while frozen')
  assert.equal((await step('abort')).status,200)
  for(let i=0;i<100&&!replies.length;i++)await new Promise(r=>setTimeout(r,50))
  await new Promise(r=>setTimeout(r,300))
  assert.equal(replies.length,1,'delivered exactly once after the freeze')
  assert.equal((await step('commit')).status,409,'nothing to commit after an abort')
})

test('a handover passes through a chain of three daemons, and a live ID is never taken twice', {timeout:90000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const listen=async(app:any)=>{cleanup.push(()=>app.close());return await app.listen({host:'127.0.0.1',port:0}) as string}
  const oldest=await listen(await buildServer(config))
  const link=(host:string)=>new PreviousSessions(config,process.pid,Number(new URL(host).port))
  const middle=await listen(await buildServer(config,link(oldest)))
  const open=(host:string,file:string)=>fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'repo:reader',sessionFile:file})}).then(r=>r.json()) as Promise<any>
  const {sessionId}=await open(oldest,await conversation(join(root,'reader')))
  const health=async(host:string)=>(await (await fetch(host+'/api/v1/health',{headers})).json() as any).sessions
  // The middle daemon lists what the oldest one runs, and forwards handover steps for it.
  const viaMiddle=await (await fetch(middle+'/api/v1/sessions',{headers})).json() as any
  assert.deepEqual(viaMiddle.sessions.map((s:any)=>s.sessionId),[sessionId])
  await new Promise(r=>setTimeout(r,300))
  const step=(host:string,name:string)=>fetch(host+'/api/v1/sessions/'+sessionId+'/handover/'+name,{method:'POST',headers,body:'{}'})
  assert.equal((await step(middle,'begin')).status,200,'begin forwarded to the owner')
  assert.equal((await step(middle,'begin')).status,409,'a frozen session cannot be begun twice')
  assert.equal((await step(middle,'abort')).status,200)
  // The newest daemon adopts it through the middle one.
  const newest=await listen(await buildServer({...config,adoptSessions:true},link(middle)))
  for(let i=0;i<200&&await health(newest)<1;i++)await new Promise(r=>setTimeout(r,100))
  assert.equal(await health(newest),1)
  for(let i=0;i<100&&await health(oldest)>0;i++)await new Promise(r=>setTimeout(r,100))
  assert.equal(await health(oldest),0,'the oldest daemon released it')
  assert.equal(await health(middle),0)
  // Later rounds see the ID live locally and never begin a second handover for it.
  await new Promise(r=>setTimeout(r,600))
  const listing=await (await fetch(newest+'/api/v1/sessions',{headers})).json() as any
  assert.deepEqual(listing.sessions.map((s:any)=>s.sessionId),[sessionId],'listed once')
  assert.equal(await health(newest),1)
  assert.equal((await fetch(newest+'/api/v1/sessions/'+sessionId+'/history',{headers})).status,200)
})
