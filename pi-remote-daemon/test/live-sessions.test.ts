import {test} from 'node:test'
import assert from 'node:assert/strict'
import {randomBytes,randomUUID} from 'node:crypto'
import {once} from 'node:events'
import {mkdtemp,mkdir,rm,writeFile,realpath,readFile,symlink,stat} from 'node:fs/promises'
import {tmpdir,homedir} from 'node:os'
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

test('authenticated health counts live assistant messages and client errors by bulb, never content', {timeout:15000}, async t=>{
  const {config,headers,cleanup}=await setup(t)
  const app=await buildServer(config); cleanup.push(()=>app.close())
  const url='/api/v1/health'
  assert.equal((await app.inject({url})).statusCode,401)
  const attach=t.mock.method(Session.prototype,'attach')
  const open=async(workspaceId:string)=>{
    const response=await app.inject({method:'POST',url:'/api/v1/sessions',headers,payload:{workspaceId}})
    const {sessionId}=response.json()
    const ws=await app.injectWS('/ws/v1/sessions/'+sessionId,{headers})
    cleanup.push(()=>ws.terminate())
    const session=attach.mock.calls.at(-1)!.this as Session
    // Observe real client frames but don't let an error trigger an SDK turn. Feed host JSONL without a model.
    t.mock.method(session,'deliver',()=>{})
    const host=(frame:object)=>session.child.stdout.emit('data',JSON.stringify(frame)+'\n')
    const event=(name:string,data:object)=>host({t:'evt',name,data})
    const error=async()=>{
      const received=once(session.socket!,'message')
      const args={surfaceId:'private-surface',errors:['private-error'],source:'private-source'}
      ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id:randomUUID(),cmd:'a2ui.error',args})}))
      await received
    }
    return {sessionId,event,host,error}
  }
  const project=await open('repo:reader')
  const scratch=await open('knowledge')
  const message={role:'assistant',content:[
    {type:'text',text:'private-message\n```pi-ui\n{"type":"chart","title":"private-title"}\n```'},
    {type:'thinking',text:'```pi-ui\n{"type":"choice"}\n```'},
    {type:'text',text:'| private-header |\n| --- |'},
  ]}
  project.event('agent',{type:'message_update',message})
  project.event('agent',{type:'message_end',message:{...message,role:'user'}})
  project.event('agent',{type:'message_end',message}) // project defaults off
  await scratch.error() // Scratch defaults on
  project.event('ui.status',{key:'idea',text:'on'})
  project.event('ui.status',{key:'other',text:'off'})
  project.event('ui.status',{key:'idea',text:null})
  project.event('agent',{type:'message_end',message})
  await project.error()
  project.event('state',{reason:'rebind',state:{extensionStatuses:{idea:'off'},sessionId:'private-id'}})
  await project.error()
  project.host({t:'res',id:'snapshot',ok:true,data:{extensionStatuses:{idea:'on'},messages:[message]}})
  project.event('agent',{type:'message_end',message:{role:'assistant',content:[{type:'text',text:'private-reply'}]}})
  const health=await app.inject({url,headers})
  assert.equal(health.statusCode,200)
  assert.deepEqual(health.json().ideaMetrics,{
    on:{turns:2,piUiByType:{chart:1},a2uiByComponent:{},markdownTables:1,a2uiErrors:2},
    off:{turns:1,piUiByType:{chart:1},a2uiByComponent:{},markdownTables:1,a2uiErrors:1},
  })
  for(const value of ['private-',project.sessionId,scratch.sessionId,'repo:reader'])assert.ok(!health.body.includes(value))
})

test('confirmed code moves survive restart and open the original conversation in the new project', {timeout:60000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const base=await realpath(await mkdtemp(join(homedir(),'.studio-test-')))
  cleanup.push(()=>rm(base,{recursive:true,force:true}))
  const first=join(base,'First'),last=join(base,'New Code')
  await mkdir(first)
  await mkdir(join(last,'reader'),{recursive:true})
  await symlink(homedir(),join(base,'escape'))
  const file=await conversation(join(root,'reader'))
  const original=await readFile(file,'utf8')
  const url='/api/v1/control/code'
  const app=await buildServer(config)
  cleanup.push(()=>app.close())
  const save=(folder:string,expected=root,confirmed=true)=>app.inject({method:'POST',url,headers,payload:{folder,expected,confirmed}})
  assert.equal((await app.inject({url})).statusCode,401)
  assert.equal((await app.inject({url,headers})).json().folder,root)
  for(const bad of ['/',homedir(),'/Volumes','relative',join(base,'missing'),join(base,'escape'),file,root]){
    assert.equal((await save(bad)).statusCode,400,bad)
  }
  assert.equal((await save(first,root,false)).statusCode,400)
  assert.equal(config.codeRoot,root)
  const chat=(folder:string)=>app.inject({method:'POST',url:'/api/v1/control/chat',headers,payload:{folder}})
  assert.equal((await chat('Notes')).statusCode,200)
  await symlink(root,join(first,'Notes'))
  assert.equal((await save(first)).statusCode,400)
  assert.equal((await chat('')).statusCode,200)
  const attach=t.mock.method(Session.prototype,'attach')
  const live=await app.inject({method:'POST',url:'/api/v1/sessions',headers,payload:{workspaceId:'repo:reader'}})
  const ws=await app.injectWS('/ws/v1/sessions/'+live.json().sessionId,{headers})
  cleanup.push(()=>ws.terminate())
  const session=attach.mock.calls.at(-1)!.this as Session
  session.running=true
  assert.equal((await save(first)).statusCode,409)
  assert.equal(session.closed,false)
  session.running=false
  assert.equal((await save(first)).statusCode,200)
  assert.equal(session.closed,true)
  assert.equal((await save(last)).statusCode,409)
  assert.equal((await save(last,first)).statusCode,200)
  assert.equal((await stat(join(config.agentDir,'pi-studio-code.json'))).mode&0o777,0o600)
  const fresh=await buildServer({...config,codeRoot:root})
  cleanup.push(()=>fresh.close())
  assert.equal((await fresh.inject({url,headers})).json().folder,last)
  const rows=(await fresh.inject({url:'/api/v1/workspaces',headers})).json().workspaces
  assert.deepEqual(rows.find((w:any)=>w.id==='repo:reader').aliases,[join(root,'reader'),join(first,'reader')])
  const open=(sessionFile:string)=>fresh.inject({method:'POST',url:'/api/v1/sessions',headers,payload:{workspaceId:'repo:reader',sessionFile}})
  assert.equal((await open(await conversation(join(root,'other')))).statusCode,409)
  assert.equal((await open(await conversation(join(root+'-copy','reader')))).statusCode,409)
  assert.equal(await readFile(file,'utf8'),original)
  const opened=await open(file)
  assert.equal(opened.statusCode,200)
  const history=await fresh.inject({url:'/api/v1/sessions/'+opened.json().sessionId+'/history',headers})
  assert.equal(history.json().state.cwd,join(last,'reader'))
  const attached=await fresh.injectWS('/ws/v1/sessions/'+opened.json().sessionId,{headers})
  cleanup.push(()=>attached.terminate())
  const current=attach.mock.calls.at(-1)!.this as Session
  const intermediate=await conversation(join(first,'reader'))
  await current.request('session.switch',{sessionPath:intermediate})
  const switched=await fresh.inject({url:'/api/v1/sessions/'+opened.json().sessionId+'/history',headers})
  assert.equal(switched.json().state.cwd,join(last,'reader'))
  assert.equal(switched.json().state.sessionFile,intermediate)
  assert.ok((await readFile(file,'utf8')).startsWith(original),'SDK may append events but never rewrite history')
})

test('a selected subfolder reopens its own conversation after restart, never the parent', {timeout:30000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const path='reader/packages/web',cwd=join(root,path)
  await mkdir(cwd,{recursive:true})
  const file=await conversation(cwd)
  const app=await buildServer(config)
  const picked=await app.inject({method:'POST',url:'/api/v1/control/project-folders',headers,payload:{action:'use',expected:root,path}})
  assert.equal(picked.statusCode,200)
  await app.close()
  const fresh=await buildServer(config)
  cleanup.push(()=>fresh.close())
  const rows=(await fresh.inject({url:'/api/v1/workspaces',headers})).json().workspaces
  const {id}=rows.find((item:any)=>item.path===cwd)
  assert.equal(id,'repo:'+path)
  const open=(workspaceId:string)=>fresh.inject({method:'POST',url:'/api/v1/sessions',headers,payload:{workspaceId,sessionFile:file}})
  assert.equal((await open('repo:reader')).statusCode,409)
  const opened=await open(id)
  assert.equal(opened.statusCode,200)
  const history=await fresh.inject({url:'/api/v1/sessions/'+opened.json().sessionId+'/history',headers})
  assert.equal(history.json().state.cwd,cwd)
})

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
  assert.equal((await open({workspaceId:'knowledge',sessionFile:file})).status,409)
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
  const first=(base:string,query:string)=>new Promise<any>(resolve=>{
    const ws=new WebSocket(base.replace('http:','ws:')+'/ws/v1/sessions/'+idle.sessionId+'?'+query,{headers})
    cleanup.push(()=>ws.terminate())
    ws.on('message',raw=>{const m=JSON.parse(raw.toString());if(m.kind!=='pi_frame')resolve(m)})
  })
  const {host:process1}=await first(old,'afterSeq=0')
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
  // A phone that slept through the move: its position fits the new process, but was counted in the old one.
  assert.ok(process1&&moved.host&&moved.host!==process1)
  assert.equal((await first(next,'afterSeq=1&host='+process1)).kind,'resync_required')
  assert.equal((await first(next,'afterSeq=1&host='+moved.host)).kind,'caught_up')
  assert.equal((await first(next,'afterSeq=1')).kind,'caught_up','a client that does not say keeps the old behaviour')
  // Closing the terminal lets the second one move too.
  term.send(JSON.stringify({kind:'pty_close',tab}))
  for(let i=0;i<200&&await health(old)>0;i++)await new Promise(r=>setTimeout(r,100))
  assert.equal(await health(old),0)
  assert.equal(await health(next),2)
  const listing=await (await fetch(next+'/api/v1/sessions',{headers})).json() as any
  assert.deepEqual(listing.sessions.map((s:any)=>s.sessionId).sort(),[idle.sessionId,busy.sessionId].sort())
})

test('a full daemon ends its longest idle chat for one that it takes over, but none that is open on a phone', {timeout:90000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const listen=async(app:any)=>{cleanup.push(()=>app.close());return await app.listen({host:'127.0.0.1',port:0}) as string}
  const old=await listen(await buildServer(config))
  const open=async(host:string)=>(await (await fetch(host+'/api/v1/sessions',{method:'POST',headers,
    body:JSON.stringify({workspaceId:'repo:reader',sessionFile:await conversation(join(root,'reader'))})})).json() as any).sessionId as string
  const ids=async(host:string)=>((await (await fetch(host+'/api/v1/sessions',{headers})).json()) as any).sessions.map((s:any)=>s.sessionId) as string[]
  const phone=async(host:string,id:string)=>{ const ws=new WebSocket(host.replace('http:','ws:')+'/ws/v1/sessions/'+id+'?afterSeq=0',{headers}); cleanup.push(()=>ws.terminate()); await new Promise(r=>ws.once('open',r)); return ws }
  const previous=new PreviousSessions(config,process.pid,Number(new URL(old).port))
  const next=await listen(await buildServer({...config,adoptSessions:true,maxConcurrentSessions:2},previous))
  const first=await open(next), second=await open(next), a=await phone(next,first); await phone(next,second)
  const left=await open(old)
  const at=async(host:string)=>(await (await fetch(host+'/api/v1/health',{headers})).json() as any).sessions
  await new Promise(r=>setTimeout(r,1500))
  assert.equal(await at(old),1,'both chats are open on a phone, so it stays'); const now=await ids(next); assert.ok(now.includes(first)&&now.includes(second))
  a.close()
  for(let i=0;i<200&&await at(old)>0;i++)await new Promise(r=>setTimeout(r,100))
  assert.equal(await at(old),0); assert.deepEqual((await ids(next)).sort(),[second,left].sort())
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

test('Scratch and project hosts both list sessions across sessions/ and knowledge-sessions/, and direct Scratch open trusts the folder', {timeout:60000}, async t=>{
  const {root,config,conversation,headers,cleanup}=await setup(t)
  const knowledgeDir=join(config.agentDir,'knowledge-sessions')
  await mkdir(knowledgeDir,{recursive:true})
  const projectFile=await conversation(join(root,'reader'))
  const scratchFile=join(knowledgeDir,randomUUID()+'.jsonl')
  const now=new Date().toISOString()
  await writeFile(scratchFile,JSON.stringify({type:'session',version:3,id:randomUUID(),timestamp:now,cwd:config.knowledgeRoot})+'\n'+
    JSON.stringify({type:'message',id:'m1',parentId:null,timestamp:now,message:{role:'user',content:[{type:'text',text:'scratch note'}],timestamp:Date.now()}})+'\n')

  const app=await buildServer(config); cleanup.push(()=>app.close())
  const host=await app.listen({host:'127.0.0.1',port:0})

  const openWs=async(workspaceId:string,sessionFile?:string)=>{
    const res=await fetch(host+'/api/v1/sessions',{method:'POST',headers,body:JSON.stringify(sessionFile?{workspaceId,sessionFile}:{workspaceId})})
    assert.equal(res.status,200)
    const {sessionId}=await res.json() as any
    const ws=new WebSocket(host.replace('http:','ws:')+'/ws/v1/sessions/'+sessionId+'?afterSeq=0',{headers})
    cleanup.push(()=>ws.terminate())
    const pending=new Map<string,(f:any)=>void>()
    let readyResolve:(()=>void)|undefined
    const ready=new Promise<void>(r=>{readyResolve=r})
    ws.on('message',raw=>{
      const m=JSON.parse(raw.toString())
      if(m.kind!=='pi_frame')return
      const f=JSON.parse(m.payload)
      if(f.t==='evt'&&f.name==='host.ready')readyResolve?.()
      if(f.t==='res'&&pending.has(f.id)){const fn=pending.get(f.id)!;pending.delete(f.id);fn(f)}
    })
    await new Promise(resolve=>ws.once('open',resolve))
    const call=(id:string,cmd:string,args:object={})=>new Promise<any>((resolve,reject)=>{
      const timer=setTimeout(()=>reject(new Error('timeout '+cmd)),20000)
      pending.set(id,f=>{clearTimeout(timer);resolve(f)})
      ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({id,cmd,args})}))
    })
    return {sessionId,ready,call}
  }

  // 1. From Scratch: sees both Scratch and project sessions, and can rename a project session.
  const scratch=await openWs('knowledge')
  await scratch.ready
  assert.equal((await scratch.call('s-open','session.open',{})).ok,true)
  const scratchList=await scratch.call('s-list','session.list',{scope:'all',refresh:true})
  assert.equal(scratchList.ok,true)
  const scratchPaths=new Set<string>(await Promise.all((scratchList.data?.rows??[]).map((r:any)=>realpath(r.path))))
  assert.ok(scratchPaths.has(await realpath(scratchFile)),'Scratch lists its own session')
  assert.ok(scratchPaths.has(await realpath(projectFile)),'Scratch lists project sessions')
  const renamed=await scratch.call('s-ren','session.rename',{path:projectFile,name:'Renamed from Scratch'})
  assert.equal(renamed.ok,true,'Scratch host can rename a project session')

  // 2. From a project: sees both project and Scratch sessions.
  const proj=await openWs('repo:reader',projectFile)
  const projList=await proj.call('p-list','session.list',{scope:'all',refresh:true})
  assert.equal(projList.ok,true)
  const projPaths=new Set<string>(await Promise.all((projList.data?.rows??[]).map((r:any)=>realpath(r.path))))
  assert.ok(projPaths.has(await realpath(projectFile)),'Project lists its own session')
  assert.ok(projPaths.has(await realpath(scratchFile)),'Project lists Scratch sessions')
  assert.equal((projList.data?.rows??[]).find((r:any)=>r.path.endsWith(projectFile.split('/').pop()!))?.name,'Renamed from Scratch')

  // 3. Direct openFile on a Scratch session opens in Scratch and preserves trust:true.
  const scratchDirect=await openWs('knowledge',scratchFile)
  assert.equal(scratchDirect.sessionId,scratch.sessionId,'reuses already-live Scratch process holding scratchFile')
  const scratchFile2=join(knowledgeDir,randomUUID()+'.jsonl')
  await writeFile(scratchFile2,JSON.stringify({type:'session',version:3,id:randomUUID(),timestamp:now,cwd:config.knowledgeRoot})+'\n'+
    JSON.stringify({type:'message',id:'m1',parentId:null,timestamp:now,message:{role:'user',content:[{type:'text',text:'second scratch'}],timestamp:Date.now()}})+'\n')
  const direct2=await openWs('knowledge',scratchFile2)
  const trust=await direct2.call('t1','project.trustState',{})
  assert.equal(trust.ok,true)
  assert.equal(trust.data?.trusted,true,'direct Scratch openFile trusts the Scratch folder')
})
