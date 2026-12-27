// The assistant's chat that the daemon keeps open (openspec run-assistant-on-pi D1 to D4). The packages are
// stand-ins here; scripts/assistant-cuts.ts cuts the real ones off.
import assert from 'node:assert/strict'
import { mkdir, readFile, readdir, writeFile } from 'node:fs/promises'
import { existsSync } from 'node:fs'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { readAttention } from '../src/attention.ts'
import { assistantCards } from '../src/agent-cards.ts'
import { ownerMessages } from '../src/assistant.ts'
import { WebSocket } from 'ws'
import { studio } from './studio-harness.ts'

const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100}
const COMPUTER="export default pi => pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))"
async function assistant(t:any,{extension=COMPUTER,...options}={}){
  const lab=await studio(t,{assistant:{times:TIMES,extension},...options} as any)
  return lab
}
const until=async(done:()=>unknown|Promise<unknown>,what='',ms=15_000)=>{ for(const end=Date.now()+ms;Date.now()<end;await delay(25)){ const v=await done(); if(v)return v as any } throw Error('timed out '+what) }

test('it is open without a phone, has no built-in tools, and is not listed among the projects',async t=>{
  const lab=await assistant(t)
  const live=await until(async()=>(await lab.api('sessions?all=1',undefined,'GET',lab.daemon)).json.sessions.find((s:any)=>s.workspaceId==='assistant'))
  const chat=await lab.openAssistant()
  assert.equal(chat.id,live.sessionId)
  await chat.turn('Hello')
  const tools=(lab.requests.at(-1).tools??[]).map((x:any)=>x.function.name)
  assert.ok(!tools.some((x:string)=>['bash','read','write','edit'].includes(x)),tools.join())
  assert.ok(!tools.includes('archive_chat'))
  assert.deepEqual((await lab.api('sessions')).json.sessions,[],'nor among the running chats')
  assert.ok(!(await lab.api('workspaces')).json.workspaces.some((w:any)=>w.id==='assistant'))
  // Its conversation is in its own folder.
  assert.equal((await readdir(join(lab.assistantDir,'sessions'))).length,1)
})

test('nothing gets through while the package for its computer is missing, and the owner is told',async t=>{
  const lab=await assistant(t,{extension:'export default () => {}',quick:true} as any)
  await until(()=>readAttention(lab.agentDir).find(i=>i.workspaceId==='assistant'),'told',25_000)
  assert.match(readAttention(lab.agentDir)[0].text,/cannot start: a package it cannot be without did not load: computer/)
  assert.equal(lab.requests.length,0)
})

test('a package that refuses to work keeps everything back, and the owner reads why',async t=>{
  const lab=await assistant(t,{extension:"export default pi => pi.on('session_start', (_e, ctx) => { ctx.ui.setStatus('refused', 'his model cannot be used'); ctx.ui.setStatus('computer', 'own computer') })",quick:true} as any)
  await until(()=>readAttention(lab.agentDir).find(i=>i.workspaceId==='assistant'),'told',25_000)
  assert.match(readAttention(lab.agentDir)[0].text,/cannot start: his model cannot be used/)
  assert.equal(lab.requests.length,0)
})

test('it dies and comes back under the same ID; a message it never saved is done once',async t=>{
  const lab=await assistant(t)
  const chat=await lab.openAssistant()
  await chat.turn('First')
  const pid=lab.assistantPid()
  process.kill(pid,'SIGSTOP')
  chat.send('chat.send',{message:'Second'})
  await until(async()=>(await readFile(join(lab.assistantDir,'assistant','inbox.json'),'utf8')).includes('Second'))
  process.kill(pid,'SIGKILL')
  const again=await lab.openAssistant()
  assert.equal(again.id,chat.id)
  const asked=()=>lab.requests.filter(r=>JSON.stringify(r.messages.at(-1)).includes('Second')).length
  await until(()=>asked()===1)
  await delay(500)
  assert.equal(asked(),1)
  await until(async()=>(await readFile(join(lab.assistantDir,'assistant','inbox.json'),'utf8'))==='[]')
})

test('a conversation that cannot be read is not replaced by an empty one; put back, it goes on',async t=>{
  const lab=await assistant(t)
  const chat=await lab.openAssistant()
  await chat.turn('Remember the kestrel')
  const dir=join(lab.assistantDir,'sessions')
  const [name]=(await readdir(dir,{recursive:true})).filter(f=>f.endsWith('.jsonl')), file=join(dir,name)
  const whole=await readFile(file,'utf8')
  await writeFile(file,'\0\0\0'+whole.slice(3))
  process.kill(lab.assistantPid(),'SIGKILL')
  const told=await until(()=>readAttention(lab.agentDir).find(i=>i.workspaceId==='assistant'&&/cannot start/.test(i.text)),'told',25_000)
  assert.match(told.text,/its conversation cannot be read\. Put it back from the backup, or delete assistant\/chat\.json/)
  assert.equal((await readdir(dir,{recursive:true})).filter(f=>f.endsWith('.jsonl')).length,1,'no new one')
  const refused=await lab.api('sessions',{workspaceId:'assistant'},'POST',lab.daemon)
  assert.equal(refused.status,503); assert.match(refused.json.reason,/cannot be read/)
  await writeFile(file,whole)
  // As when the owner opens the chat.
  const again=await lab.openAssistant()
  await again.turn('What did I say?')
  assert.match(JSON.stringify(lab.requests.at(-1).messages),/kestrel/)
})

test('Stop is written down before Pi hears of it',async t=>{
  const lab=await assistant(t)
  const chat=await lab.openAssistant()
  lab.slow(3000)
  chat.send('chat.send',{message:'Long'})
  await until(()=>lab.requests.length)
  chat.send('chat.stop',{clearQueue:true})
  await until(()=>existsSync(join(lab.assistantDir,'assistant','stopped.json')))
})

test('it is one chat: it cannot be exchanged or deleted, and making room or a new code folder leaves it alone',async t=>{
  const lab=await assistant(t)
  const chat=await lab.openAssistant()
  for(const cmd of ['session.open','session.switch','session.forkFrom'])assert.equal((await chat.call(cmd,{sessionPath:'x'})).ok,false,cmd)
  assert.equal((await lab.api('sessions/'+chat.id,undefined,'DELETE',lab.daemon)).status,409)
  // A phone has only his own screen: none of the coding chats' routes knows him.
  assert.equal((await lab.api('sessions',{workspaceId:'assistant'})).status,404)
  assert.equal((await lab.api('sessions/'+chat.id+'/history')).status,404)
  assert.equal((await lab.api('sessions/'+chat.id,undefined,'DELETE')).status,404)
  assert.deepEqual((await lab.api('sessions?all=1')).json.sessions,[])
  const ws=new WebSocket(lab.base.replace('http','ws')+'/ws/v1/sessions/'+chat.id+'?afterSeq=0',{headers:lab.headers})
  assert.match(String(await new Promise(done=>{ ws.on('error',done); ws.on('open',()=>done('open')) })),/404/)
  lab.config.maxConcurrentSessions=1
  await lab.open('repo:demo'); await delay(50)
  assert.ok((await lab.api('sessions?all=1',undefined,'GET',lab.daemon)).json.sessions.some((s:any)=>s.sessionId===chat.id))
})

test('a second daemon leaves it to the first',async t=>{
  const lab=await assistant(t)
  await lab.openAssistant()
  const pid=lab.assistantPid()
  const other=await lab.secondDaemon()
  await delay(600)
  assert.equal(other.pids().length,0)
  // The first one ends it; then the second takes over.
  await lab.closeFirst()
  await until(()=>other.pids().length===1)
  assert.notEqual(other.pids()[0],pid)
})

test('an update moves it when it is idle: the same chat, one process, and what was sent meanwhile is done once',async t=>{
  const lab=await assistant(t)
  const chat=await lab.openAssistant()
  await chat.turn('Before')
  lab.slow(1500)
  chat.send('chat.send',{message:'During'})
  await until(()=>lab.requests.some(r=>JSON.stringify(r.messages.at(-1)).includes('During')))
  const newer=await lab.secondDaemon(true)
  await delay(500)
  assert.equal(newer.pids().length,0,'not while it works')
  await until(async()=>newer.pids().length===1&&(await newer.agent()).link==='live','moved')
  assert.deepEqual((await newer.sessions()).map((s:any)=>s.sessionId),[chat.id])
  await until(()=>lab.assistantPids().length===1,'one process')
  assert.deepEqual(newer.pids(),lab.assistantPids())
  await delay(400)
  assert.equal(lab.requests.filter(r=>JSON.stringify(r.messages.at(-1)).includes('During')).length,1)
  assert.equal((await readdir(join(lab.assistantDir,'sessions'))).length,1)
  // The older one is stopped later. That changes nothing.
  const pid=newer.pids()[0]
  await lab.closeFirst(); await delay(300)
  assert.deepEqual(newer.pids(),[pid])
})

test('an update in which it cannot start leaves it where it is, and it is there again when the older one ends',async t=>{
  const lab=await assistant(t,{quick:true} as any)
  const chat=await lab.openAssistant(), pid=lab.assistantPid()
  const file=join(lab.assistantDir,'package.mjs'), good=await readFile(file,'utf8')
  await writeFile(file,'export default () => {}')
  const newer=await lab.secondDaemon(true)
  await until(()=>newer.pids().length===1,'tried'); await until(()=>newer.pids().length===0,'gave it back')
  assert.ok(lab.assistantPids().includes(pid))
  await chat.turn('Still here')
  await writeFile(file,good)
  await lab.closeFirst()
  await until(async()=>(await newer.agent()).link==='live','took over')
})

test('messages are read from a chat file whose last line was cut off',async t=>{
  const lab=await studio(t)
  const file=join(lab.root,'chat.jsonl')
  await mkdir(lab.root,{recursive:true})
  await writeFile(file,JSON.stringify({type:'message',message:{role:'user',content:[{type:'text',text:'Hi'}],timestamp:5000}})+'\n{"type":"message","message":{"role":"user","con')
  assert.deepEqual(await ownerMessages(file,4000),[{at:5000,text:'Hi'}])
  assert.deepEqual(await ownerMessages(file,6000),[])
})

test('its text about cards names nothing that it does not have, and every example is one that the app draws',()=>{
  const text=assistantCards()
  assert.doesNotMatch(text,/Rakazo|message_user|kept by Pi Studio/)
  for(const part of ['pi-ui fence','MailReview','BuyCheck','"type":"sources"','never permission','Shortlist'])assert.ok(text.includes(part),part)
  const cards=[...text.matchAll(/```(?:a2ui|pi-ui)\n(.+)\n```/g)].map(m=>JSON.parse(m[1]))
  assert.equal(cards.length,3)
})
