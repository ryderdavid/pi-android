import { test, type TestContext } from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { mkdir, mkdtemp, realpath, rm, symlink, writeFile } from 'node:fs/promises'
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
  for(const message of ['!id',' /reload','!!pwd','/skill:x']) {
    assert.throws(()=>knowledgeRequest({cmd:'chat.send',id:'b',args:{message}}))
  }
  assert.throws(()=>knowledgeRequest({cmd:'tools.set',id:'c'}))
})

const req=(cmd:string,args?:unknown,dir?:string)=>JSON.parse(knowledgeRequest({cmd,id:'x',args},dir)).args

test('session.open is rewritten by the daemon',()=>{
  const args=req('session.open',{sessionDir:'/tmp',session:{continue:true},flags:{x:true},tools:['bash','read'],trust:true,
    builtins:{mcp:true},resources:{noExtensions:false},excludeTools:['knowledge_search'],noTools:'all'})
  assert.deepEqual(args,{trust:false,session:{continue:true},tools:['knowledge_search'],
    builtins:{codemode:false,mcp:false,'tool-search':false},
    resources:{noExtensions:true,noSkills:true,noContextFiles:true,noPromptTemplates:true,noThemes:true}})
  assert.deepEqual(req('session.open',{session:{id:'abc-1'}}).session,{id:'abc-1'})
  assert.deepEqual(req('session.open',{session:{id:'../x'}}).session,{continue:true})
  assert.throws(()=>req('session.open',{session:{file:'/etc/passwd.jsonl'}},'/tmp'))
})

test('build 24 commands keep their shape',()=>{
  assert.deepEqual(req('chat.send',{message:'hi',behavior:'followUp'}),{message:'hi',behavior:'followUp'})
  assert.deepEqual(req('session.snapshot',{}),{messages:true})
  assert.deepEqual(req('session.snapshot',{messages:false}),{messages:false})
  for(const cmd of ['session.new','session.messages','session.abort','chat.stop','host.shutdown','host.hello'])
    assert.deepEqual(req(cmd,{}),{})
  assert.deepEqual(req('thinking.set',{level:'high'}),{level:'high',persist:false})
})

test('conversational commands pass with sanitized arguments',()=>{
  const image={type:'image',data:'aGk=',mimeType:'image/png'}
  assert.deepEqual(req('chat.send',{message:'',images:[image],extra:1}),{message:'',images:[image]})
  assert.throws(()=>req('chat.send',{message:'  '}))
  assert.throws(()=>req('chat.send',{message:'x',images:[{...image,path:'/etc/hosts'}]}))
  assert.throws(()=>req('chat.send',{message:'x',images:[{type:'image',data:'file:///x',mimeType:'image/png'}]}))
  assert.deepEqual(req('session.prompt',{message:'hi',streamingBehavior:'steer'}),{message:'hi',streamingBehavior:'steer'})
  assert.throws(()=>req('session.steer',{message:'!ls'}))
  assert.deepEqual(req('session.new',{cwd:'/',parentSession:'/etc/x.jsonl'}),{})
  assert.deepEqual(req('model.set',{provider:'p',modelId:'m'}),{provider:'p',modelId:'m',persist:false})
  assert.throws(()=>req('model.set',{provider:'p',modelId:'m',persist:true}))
  assert.throws(()=>req('thinking.cycle',{persist:true}))
  assert.deepEqual(req('session.retry',{abort:true}),{abort:true})
  assert.throws(()=>req('session.retry',{enabled:false}))
  assert.deepEqual(req('render.tool',{toolName:'knowledge_search',width:40}),{toolName:'knowledge_search',width:40})
  assert.throws(()=>req('render.tool',{toolName:'edit',args:{path:'/etc/hosts'}}))
  for(const cmd of ['model.list','thinking.levels','session.stats','session.tree','catalog.commands','models.scoped','session.list','ui.openCustomEditor'])
    assert.doesNotThrow(()=>req(cmd,{}),cmd)
  assert.doesNotThrow(()=>req('ui.respond',{id:'d',value:['a'],cancelled:false}))
})

test('commands that write config, read files or run code are denied',()=>{
  for(const cmd of ['session.bash','session.abortBash','session.import','session.export','session.exportJsonl','session.reload',
    'session.autoCompaction','queue.steeringMode','queue.followUpMode','cache.setMode','settings.set','settings.get',
    'resources.file.read','resources.file.write','resources.list','resources.toggle','packages.install','packages.list',
    'mcp.add','mcp.list','models.config.get','models.config.set','auth.setApiKey','auth.login','catalog.setTools',
    'catalog.setFlag','catalog.triggerShortcut','sdk.call','sdk.get','bus.emit','project.trust','project.trustOf',
    'session.bugReport','tools.set','__proto__','constructor','toString'])
    assert.throws(()=>req(cmd,{}),cmd)
})

test('session paths are confined to the Chat session directory',async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'pi-chat-policy-')))
  t.after(()=>rm(root,{recursive:true,force:true}))
  const dir=join(root,'sessions'),other=join(root,'other')
  await mkdir(dir)
  await mkdir(other)
  const file=join(dir,'2026_a.jsonl')
  await writeFile(file,'{}\n')
  await writeFile(join(other,'b.jsonl'),'{}\n')
  await symlink(join(other,'b.jsonl'),join(dir,'link.jsonl'))
  await symlink(other,join(dir,'sub'))
  assert.equal(req('session.switch',{sessionPath:file,cwd:'/'},dir).sessionPath,file)
  assert.deepEqual(req('session.switch',{sessionPath:file,cwd:'/'},dir),{sessionPath:file})
  assert.equal(req('session.forkFrom',{sourcePath:file,cwd:'/'},dir).sourcePath,file)
  assert.deepEqual(req('session.rename',{path:file,name:'n'},dir),{path:file,name:'n'})
  assert.equal(req('session.read',{path:file,mode:'entries'},dir).path,file)
  assert.equal(req('session.delete',{path:file},dir).path,file)
  assert.deepEqual(req('session.open',{session:{file:join(dir,'new.jsonl')}},dir).session,{file:join(dir,'new.jsonl')})
  for(const path of [join(other,'b.jsonl'),join(dir,'link.jsonl'),join(dir,'sub','b.jsonl'),join(dir,'..','other','b.jsonl'),
    join(dir,'missing.jsonl'),'2026_a.jsonl',join(dir,'notes.txt'),dir])
    assert.throws(()=>req('session.switch',{sessionPath:path},dir),path)
  assert.throws(()=>req('session.delete',{path:file}),'no session directory')
})

async function startChat(t:TestContext,open=false) {
  const root=await mkdtemp(join(tmpdir(),'pi-knowledge-'))
  const knowledgeRoot=join(root,'knowledge'),agentDir=join(root,'agent')
  await mkdir(knowledgeRoot)
  await mkdir(agentDir)
  if(open) await writeFile(join(agentDir,'pi-studio-chat.json'),JSON.stringify({folder:'knowledge'}))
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
  let seq=0
  const request=async(cmd:string,args={})=>{
    const id=String(++seq)
    ws.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({cmd,id,args})}))
    return wait(f=>f.id===id)
  }
  await wait(f=>f.name==='host.ready')
  return {request,frames,knowledgeRoot,agentDir}
}

test('real SDK opens a dedicated read-only session and rejects coding requests',{timeout:60000},async t=>{
  const {request,frames,knowledgeRoot}=await startChat(t)
  const opened=await request('session.open',{tools:['bash']})
  assert.equal(opened.ok,true,opened.error?.message)
  const denied=await request('chat.send',{message:'!pwd'})
  assert.equal(denied.ok,false)
  assert.equal(denied.error.code,'DENIED')
  const state=await request('session.snapshot')
  assert.equal(state.ok,true)
  assert.deepEqual(state.data.tools.active,['knowledge_search'])
  for(const cmd of ['model.list','thinking.levels','session.stats','session.tree','catalog.commands','catalog.tools',
    'models.scoped','queue.messages','session.list','session.forkMessages','project.trustState']) {
    const reply=await request(cmd)
    assert.equal(reply.ok,true,cmd+': '+reply.error?.message)
  }
  const tools=await request('catalog.tools')
  assert.deepEqual(tools.data.active,['knowledge_search'])
  for(const cmd of ['settings.set','session.bash','session.reload','resources.file.read','sdk.call']) {
    const reply=await request(cmd,{method:'setTheme',params:['x'],command:'id',path:'/etc/hosts'})
    assert.equal(reply.error?.code,'DENIED',cmd)
  }
  const fresh=await request('session.new',{cwd:'/'})
  assert.equal(fresh.ok,true,fresh.error?.message)
  assert.equal(fresh.data.state?.cwd ?? knowledgeRoot,await realpath(knowledgeRoot))
  assert.ok(!frames.some(f=>f.name==='host.log' && f.data.level==='error'))
})

test('Open Chat reload discovers a new MCP tool in the same SDK session',{timeout:60000},async t=>{
  const {request,agentDir,frames}=await startChat(t,true)
  const opened=await request('session.open')
  assert.equal(opened.ok,true,opened.error?.message)
  const tool='mcp__fixture__echo'
  assert.ok(!opened.data.state.tools.active.includes(tool))
  const fixture=join(import.meta.dirname,'../../tools/sdk-host/fixtures/mcp-echo.mjs')
  await writeFile(join(agentDir,'mcp.json'),JSON.stringify({
    mcpServers:{fixture:{command:process.execPath,args:[fixture],exposure:'direct'}}
  }))
  const reload=await request('session.reload')
  assert.equal(reload.ok,true,reload.error?.message)
  assert.equal(reload.data.state.sessionId,opened.data.state.sessionId)
  // Exercise the SDK login command without opening a browser: stdio has no OAuth.
  const login=await request('chat.send',{message:'/mcp login fixture'})
  assert.equal(login.ok,true,login.error?.message)
  assert.ok(frames.some(f=>f.name==='ui.notify' && /OAuth/.test(f.data.message)))
  // MCP connects asynchronously after the SDK rebinds extensions.
  for(let i=0;i<100;i++) {
    const snapshot=await request('session.snapshot')
    if(snapshot.data.tools.active.includes(tool))return
    await delay(50)
  }
  assert.fail('MCP tool did not become active after reload')
})

test('open Chat keeps the command whitelist but drops the tool lock',()=>{
  const open=(cmd:string,args?:unknown)=>JSON.parse(knowledgeRequest({cmd,id:'x',args},undefined,true)).args
  // The caller still cannot pick the folder, tools or session directory.
  assert.deepEqual(open('session.open',{cwd:'/',tools:['bash'],sessionDir:'/tmp',session:{continue:true}}),
    {trust:true,session:{continue:true}})
  assert.deepEqual(open('session.reload'),{})
  assert.deepEqual(open('session.reload',{cwd:'/',tools:['bash']}),{})
  assert.equal(open('chat.send',{message:'/skill:x'}).message,'/skill:x')
  assert.equal(open('render.tool',{toolName:'write'}).toolName,'write')
  assert.throws(()=>open('chat.send',{message:'!id'}))
  for(const cmd of ['settings.set','auth.setApiKey','packages.install','resources.file.write','tools.set','mcp.add','mcp.login','session.bash'])
    assert.throws(()=>open(cmd,{}))
  assert.throws(()=>open('model.set',{provider:'p',modelId:'m',persist:true}))
})
