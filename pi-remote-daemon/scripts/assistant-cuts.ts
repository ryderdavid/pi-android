// Cuts the assistant off again and again and counts what was lost, repeated or wrongly taken up (openspec
// run-assistant-on-pi 2.2). A real daemon process and real Pi with the real packages, in temporary folders. The
// model is scripted: it does what a careful one would, so that every fault found is ours and not the model's.
//   node scripts/assistant-cuts.ts <pi-studio-extensions>/packages [only]
// Commands run in the assistant's real computer (`pi-computer/vm/computer.sh up` first), in a folder of their own.
import { spawn, execFileSync, type ChildProcess } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { createServer } from 'node:http'
import { mkdir, mkdtemp, readFile, readdir, realpath, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { WebSocket } from 'ws'

const packages=resolve(process.argv[2]??''), only=process.argv[3]
const root=await realpath(await mkdtemp(join(tmpdir(),'assistant-cuts-')))
const agentDir=join(root,'agent'), files=join(root,'config'), desk=join(root,'desk')
for(const d of [agentDir,files,desk,join(root,'code'),join(root,'knowledge')])await mkdir(d,{recursive:true,mode:0o700})
const box='/tmp/cuts-'+randomBytes(4).toString('hex')
const docker=(...args:string[])=>execFileSync('docker',['--host','unix://'+process.env.HOME+'/.colima/assistant/docker.sock',...args],{encoding:'utf8',timeout:20_000})
const inside=(script:string)=>docker('exec','assistant-computer','sh','-c',script)

// ---------------------------------------------------------------- the model
const textOf=(m:any)=>typeof m.content==='string'?m.content:(m.content??[]).map((c:any)=>c.text??'').join('\n')
const seen:any[]=[]
let thinkMs=0
/** What to do next, only from what the conversation says. Tasks look like `TASK 7 slow`. */
function next(messages:any[]):{text?:string,tool?:string,args?:object}{
  const turns=messages.filter(m=>m.role!=='system'&&m.role!=='developer')
  const last=turns.at(-1), said=textOf(last)
  const doIt=(n:string,kind:string)=>kind==='ask'?{tool:'ask_owner',args:{question:'Task '+n+'?'}}
    :{tool:'bash',args:{command:`mkdir -p ${box}; echo begin >> ${box}/${n}.begun; ${kind==='slow'?'sleep 3; ':''}echo done >> ${box}/${n}`}}
  if(last.role==='user'){
    const cut=/^This is not from the owner/.test(said), task=/TASK (\d+) (\w+)/.exec(said)
    if(!task)return {text:'ok'}
    // A careful model looks first.
    if(cut)return {tool:'bash',args:{command:`echo look ${task[1]} ${task[2]}; cat ${box}/${task[1]} 2>/dev/null`}}
    return doIt(task[1],task[2])
  }
  const looked=/look (\d+) (\w+)/.exec(said)
  if(looked)return /^done/m.test(said)?{text:`Task ${looked[1]} was already done.`}:doIt(looked[1],looked[2])
  if(/yes, owner/.test(said)){ const n=/Task (\d+)/.exec(said)![1]; return doIt(n,'quick') }
  return {text:'Finished.'}
}
const model=createServer((req,res)=>{
  let body=''
  req.on('data',c=>body+=c)
  req.on('end',async()=>{
    const {messages}=JSON.parse(body)
    seen.push(messages)
    res.writeHead(200,{'content-type':'text/event-stream'})
    const send=(o:object)=>res.write('data: '+JSON.stringify({id:'x',object:'chat.completion.chunk',created:0,model:'s',...o})+'\n\n')
    send({choices:[{index:0,delta:{content:'So. '},finish_reason:null}]})
    if(thinkMs)await delay(thinkMs)
    const act=next(messages)
    if(act.text)send({choices:[{index:0,delta:{content:act.text},finish_reason:null}]})
    if(act.tool)send({choices:[{index:0,delta:{tool_calls:[{index:0,id:'call'+seen.length+randomBytes(3).toString('hex'),type:'function',function:{name:act.tool,arguments:JSON.stringify(act.args)}}]},finish_reason:null}]})
    send({choices:[{index:0,delta:{},finish_reason:act.tool?'tool_calls':'stop'}],usage:{prompt_tokens:10,completion_tokens:5,total_tokens:15}})
    res.end('data: [DONE]\n\n')
  })
})
await new Promise<void>(done=>model.listen(0,'127.0.0.1',done))
await writeFile(join(agentDir,'models.json'),JSON.stringify({providers:{lab:{baseUrl:`http://127.0.0.1:${(model.address() as any).port}/v1`,api:'openai-completions',apiKey:'x',
  models:[{id:'s',name:'s',reasoning:false,input:['text'],contextWindow:100000,maxTokens:4096,cost:{input:0,output:0,cacheRead:0,cacheWrite:0}}]}}}))
await writeFile(join(root,'ask.ts'),`export default pi => pi.registerTool({ name: 'ask_owner', label: 'Ask', description: 'Ask', parameters: { type: 'object', properties: { question: { type: 'string' } }, required: ['question'] },
  async execute(_id, args, signal, _update, ctx) { const yes = await ctx.ui.confirm(args.question, '', { signal }); return { content: [{ type: 'text', text: args.question + (yes ? ' yes, owner' : ' no answer') }], details: {} } } })`)
await writeFile(join(agentDir,'settings.json'),JSON.stringify({defaultProvider:'lab',defaultModel:'s',packages:[join(packages,'pi-computer'),join(packages,'pi-assistant')],extensions:[join(root,'ask.ts')]}))
await writeFile(join(files,'assistant.json'),JSON.stringify({agentDir,desk}),{mode:0o600})

// ---------------------------------------------------------------- the daemon and a phone
const port=20000+Math.floor(Math.random()*20000), token=randomBytes(32).toString('hex')
await writeFile(join(files,'config.json'),JSON.stringify({port,codeRoot:join(root,'code'),knowledgeRoot:join(root,'knowledge'),agentDir:join(root,'coding'),watchedProjects:[],bearerToken:token}),{mode:0o600})
let daemon:ChildProcess
for(const s of ['SIGTERM','SIGINT','SIGALRM'] as const)process.once(s,()=>{ daemon?.kill(); process.exit(1) })
const startDaemon=()=>{ daemon=spawn(process.execPath,[resolve(import.meta.dirname,'../src/main.ts')],{env:{...process.env,PI_DAEMON_CONFIG:join(files,'config.json'),PI_OFFLINE:'1'},stdio:['ignore','ignore',process.env.VERBOSE?'inherit':'ignore']}) }
const headers={authorization:'Bearer '+token}
const api=async(path:string,body?:object)=>{ const r=await fetch(`http://127.0.0.1:${port}/api/v1/${path}`,{method:body?'POST':'GET',headers:body?{...headers,'content-type':'application/json'}:headers,body:body?JSON.stringify(body):undefined}); return {status:r.status,json:await r.json().catch(()=>null)} }
let frames:any[]=[], ws:WebSocket|undefined, seq=0
async function connect(){
  for(const end=Date.now()+60_000;Date.now()<end;await delay(100)){
    const opened=await api('sessions',{workspaceId:'assistant'}).catch(()=>null)
    if(opened?.status!==200)continue
    const mine=ws=new WebSocket(`ws://127.0.0.1:${port}/ws/v1/sessions/${opened.json.sessionId}?afterSeq=0`,{headers})
    ws.on('error',()=>{})
    ws.on('message',raw=>{ const m=JSON.parse(raw.toString()); if(m.kind==='pi_frame')frames.push(JSON.parse(m.payload)) })
    ws.on('close',code=>{ if(code===4009&&ws===mine){ frames=[]; void connect() } })
    if(await new Promise(done=>{ ws!.once('open',()=>done(true)); ws!.once('close',()=>done(false)) }))return
  }
  throw Error('the assistant did not come up: '+JSON.stringify(await api('sessions',{workspaceId:'assistant'}).catch(String)))
}
const send=(cmd:string,args:object)=>ws!.send(JSON.stringify({kind:'pi_frame',payload:JSON.stringify({cmd,id:'p'+(++seq),args})}))
const until=async(what:string,done:()=>boolean|Promise<boolean>,ms=60_000)=>{ for(const end=Date.now()+ms;Date.now()<end;await delay(30))if(await done())return; throw Error('timed out: '+what) }
const chatFile=async()=>{ const dir=join(agentDir,'sessions'); for(const d of await readdir(dir).catch(()=>[]))for(const f of await readdir(join(dir,d)))if(f.endsWith('.jsonl'))return join(dir,d,f); return '' }
const entries=async()=>(await readFile(await chatFile(),'utf8').catch(()=>'')).split('\n').flatMap(l=>{ try { return [JSON.parse(l)] } catch { return [] } })
const note=async()=>JSON.parse(await readFile(join(agentDir,'assistant','work.json'),'utf8').catch(()=>'null'))
const hostPid=()=>execFileSync('/usr/bin/pgrep',['-P',String(daemon.pid)],{encoding:'utf8'}).trim().split('\n').map(Number)[0]
const count=(name:string)=>{ try { return Number(inside(`grep -c done ${box}/${name} 2>/dev/null || true`).trim()||0) } catch { return -1 } }

let frozen=0
type Cut='pi'|'pi-politely'|'daemon'|'daemon-politely'
const cut=async(how:Cut)=>{
  if(how==='pi'||how==='pi-politely'){
    const host=hostPid()
    process.kill(host,how==='pi'?'SIGKILL':'SIGTERM')
    await until('it ends',()=>{ try { return hostPid()!==host } catch { return true } },15_000)
  }
  else {
    const host=hostPid(), gone=new Promise(done=>daemon.once('exit',done))
    daemon.kill(how==='daemon'?'SIGKILL':'SIGTERM')
    await gone
    if(frozen)process.kill(frozen,'SIGKILL')
    frozen=0
    if(how==='daemon')await until('the old host ends',()=>{ try { process.kill(host,0); return false } catch { return true } },15_000)
    startDaemon()
  }
  const old=ws; ws=undefined; old?.terminate(); frames=[]
  await connect()
}
const settled=async(n:number)=>until('it settles',async()=>await note()===null&&(await entries()).some(e=>e.message?.role==='user'&&textOf(e.message).includes('TASK '+n+' '))&&(await entries()).at(-1)?.message?.stopReason==='stop',25_000)

type Result={n:number,where:string,how:string,done:number,messages:number,continued:number,ok:boolean,why?:string}
const results:Result[]=[]
let n=0
async function trial(where:string,how:Cut|Cut[],kind:string,moment:()=>Promise<unknown>,expect:{done:number,continued?:number},after?:()=>Promise<unknown>){
  n++
  if(only&&!where.includes(only))return
  const id=n, before=(await entries()).filter(e=>e.customType==='assistant.continue').length
  let why
  try {
    send('chat.send',{message:`TASK ${id} ${kind}`})
    for(const one of [how].flat()){ await moment(); await cut(one) }
    await after?.()
    if(expect.done>0||kind==='ask')await settled(id); else await delay(2500)
  } catch(e){ why=(e as Error).message }
  const all=await entries()
  const r:Result={n:id,where,how:[how].flat().join('+'),done:count(String(id)),messages:all.filter(e=>e.message?.role==='user'&&textOf(e.message).trim()===`TASK ${id} ${kind}`).length,
    continued:all.filter(e=>e.customType==='assistant.continue').length-before,ok:false,why}
  r.ok=!why&&r.done===expect.done&&r.messages===1&&(expect.continued===undefined||r.continued===expect.continued)
  results.push(r)
  console.log((r.ok?'ok   ':'WRONG')+` ${String(id).padStart(2)} ${where.padEnd(34)} ${r.how.padEnd(28)} done ${r.done}, message ${r.messages}x, taken up ${r.continued}x${why?'  '+why:''}`)
}
const begun=()=>until('the command begins',()=>{ try { return inside(`cat ${box}/${n}.begun 2>/dev/null || true`).includes('begin') } catch { return false } })
const thinking=async()=>{ const from=seen.length; await until('the model is asked',()=>seen.length>from); await delay(100) }
const asked=()=>frames.findLast(f=>f.t==='req'&&f.method==='ui.confirm')
const answer=async()=>{ await until('it asks again',()=>!!asked()); send('ui.respond',{id:asked().id,value:true}) }

try {
  startDaemon(); await connect(); console.log('up after',Math.round(performance.now()),'ms')
  for(const how of ['pi','pi-politely','daemon','daemon-politely'] as Cut[]){
    thinkMs=1500; await trial('while thinking',how,'quick',thinking,{done:1,continued:1}); thinkMs=0
    await trial('in a command',how,'slow',begun,{done:1})
    await trial('right after the message',how,'quick',async()=>{},{done:1})
    await trial('with a question open',how,'ask',()=>until('it asks',()=>!!asked()),{done:1},answer)
    thinkMs=1500; await trial('after Stop',how,'quick',async()=>{ await thinking(); send('chat.stop',{clearQueue:true}); await delay(5) },{done:0,continued:0}); thinkMs=0
  }
  // Pi is frozen before the message comes, so that it never sees it: only the daemon has it.
  for(const how of ['pi','daemon'] as Cut[]){
    if(only&&!'message Pi never took in'.includes(only)){ n++; continue }
    await delay(500); process.kill(hostPid(),'SIGSTOP')
    frozen=how==='daemon'?hostPid():0
    await trial('message Pi never took in',how,'quick',()=>delay(400),{done:1,continued:0})
  }
  // A second message waits while he works on the first. Both must be done, each once.
  for(const how of ['pi','daemon'] as Cut[]){
    let second=0
    await trial('a second message is waiting',how,'slow',async()=>{ await begun(); second=100+n; send('chat.send',{message:`TASK ${second} quick`,behavior:'followUp'}); await delay(300) },{done:1},
      ()=>until('the second one is done',()=>count(String(second))===1).then(async()=>{ await delay(1500); const twice=count(String(second)); if(twice!==1)throw Error('the second was done '+twice+' times') }))
  }
  thinkMs=1500; await trial('twice in the same work',['pi','pi'],'quick',thinking,{done:1,continued:2}); thinkMs=0
  thinkMs=1500; await trial('three times: gives up',['pi','pi','pi'],'quick',thinking,{done:0,continued:2},async()=>until('it says so',async()=>(await entries()).some(e=>e.customType==='assistant.gave_up'))); thinkMs=0
} finally {
  const wrong=results.filter(r=>!r.ok)
  console.log(`\n${results.length} trials, ${results.reduce((s,r)=>s+r.how.split('+').length,0)} cuts, ${wrong.length} wrong`)
  ws?.terminate(); daemon!.kill('SIGTERM'); await delay(500); model.close()
  try { inside(`rm -rf ${box}`) } catch {}
  if(process.env.KEEP)console.log(root); else await rm(root,{recursive:true,force:true})
  process.exit(wrong.length?1:0)
}
