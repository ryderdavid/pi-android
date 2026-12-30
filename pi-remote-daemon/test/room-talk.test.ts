// The owner talks with whoever has the word, in one thread (openspec one-room): the daemon's routes, real SDK hosts and a
// scripted model. The crew is made up.
import assert from 'node:assert/strict'
import { mkdir, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { studio } from './studio-harness.ts'

const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
const MEMBERS=[{id:'maple',name:'Maple',role:'Gardens',when:'Plants.'},{id:'reed',name:'Reed',role:'Boats',when:'Rivers.'}]
/** Answers for the small model: by the first word of the message. */
const PACKAGE=`export default pi => { pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))
  pi.registerTool({ name:'mail_read', label:'m', description:'m', parameters:{type:'object',properties:{}}, execute:async(_i,_p,signal,_u,c)=>({content:[{type:'text',text:'answer: '+await c.ui.confirm('Look into it?','x',{signal})}],details:{}}) })
  pi.events.on('a2ui:call', r => { if (r.claimed || r.name!=='crewRoute') return; r.claimed=true
    const w=/^(Boat|Thanks|Slow)/.exec(r.args.message)?.[1]; const say=v=>pi.events.emit('a2ui:result',{callId:r.callId,value:v})
    if (w==='Slow') return setTimeout(()=>say({who:'reed'}),4000); say(w==='Boat'?{who:'reed'}:w==='Thanks'?{who:'assistant'}:{}) }) }`
const wordsOf=(m:any)=>typeof m.content==='string'?m.content:(m.content??[]).map((c:any)=>c.text??'').join('')
const until=async<T>(done:()=>T|Promise<T>,what='',ms=20_000)=>{ let v:any; for(const end=Date.now()+ms;Date.now()<end;await delay(40)){ v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out: '+what) }

async function lab(t:any,app=true){
  const l=await studio(t,{assistant:{times:TIMES,extension:PACKAGE},config:{crewRouter:'off'}} as any), dir=join(l.assistantDir,'crew')
  await mkdir(dir,{mode:0o700}); await writeFile(join(dir,'crew.json'),JSON.stringify({members:MEMBERS}),{mode:0o600})
  for(const m of MEMBERS)await writeFile(join(dir,m.id+'.md'),`You love ${m.role}.`,{mode:0o600})
  await writeFile(join(l.assistantDir,'access.json'),'{}',{mode:0o600}); process.kill(await until(()=>l.assistantPid(),'pid'),'SIGKILL')
  const his:any[]=[], theirs:any[]=[]
  l.scripts((r:any)=>{
    const system=wordsOf(r.messages[0]), who=/You are (Maple|Reed)\b/.exec(system)?.[1]
    if(/Say in at most three short sentences/.test(system))return {text:'They settled on January.'}
    if(!who)return his.shift()??{text:'done'}
    const i=theirs.findIndex(x=>!x.of||x.of===who); return i<0?{text:'done'}:theirs.splice(i,1)[0]
  })
  const head:Record<string,string>=app?{'x-pi-room':'1'}:{}, view=async()=>(await l.api('agent/view',undefined,'GET',head)).json
  await until(async()=>{ const v=await view(); return v?.link==='live'&&v.crew?.members.length===2&&v },'live')
  const texts=(v:any)=>v.messages.flatMap((m:any)=>m.blocks.filter((b:any)=>b.kind!=='crew').map((b:any)=>b.kind==='turn'?`<${b.why}${b.who?' '+b.who:''}${b.keep!==undefined?' keep':''}>`:b.kind==='approval'?'? '+b.title+' '+b.state:(m.role==='user'?'> ':'')+(b.text??b.kind)))
  const post=async(path:string,body:object={})=>{ const r=await l.api('agent/'+path,body); assert.equal(r.status,200,JSON.stringify(r.json)); return r.json }
  /** As the phone does it: with whoever stands in the message box. */
  const says=async(text:string,to?:string)=>post('send',{id:randomUUID(),text,...(app?{to:to??(await view()).room.thread}:{})})
  const shown=(what:string)=>until(async()=>{ const v=await view(); return texts(v).some((x:string)=>x.includes(what))&&v.mood!=='working'&&v },what)
  const hand=(who='maple',title='Roses in winter',then?:string)=>({tool:{name:'crew',args:{action:'start',who,title,goal:'Find out about '+title,...(then?{then}:{})}}})
  return {l,his,theirs,view,texts,says,shown,hand,post,head}
}

test('whoever answers has the word: the next message goes to it, in one thread, and the assistant hears what was settled',async t=>{
  const s=await lab(t); s.his.push(s.hand(),{text:'Maple is on it.'}); s.theirs.push({text:'In January.'})
  await s.says('When do I cut the roses?'); let v=await s.shown('In January.')
  assert.equal(v.room.who,'maple')
  s.theirs.push({text:'By a third.'}); const before=s.l.requests.length, sent=await s.says('How far?'); v=await s.shown('By a third.')
  assert.deepEqual(s.texts(v),['> When do I cut the roses?','Maple is on it.','<answered maple>','In January.','> How far?','By a third.'])
  assert.ok(v.messages.every((m:any,i:number)=>!i||m.seq>v.messages[i-1].seq)); assert.ok(v.messages.find((m:any)=>m.role==='user'&&m.who)!.seq>=sent.seq)
  assert.ok(s.l.requests.slice(before).every((r:any)=>/You are Maple/.test(wordsOf(r.messages[0]))),'the assistant had no turn')
  s.his.push({text:'You are welcome.'}); await s.says('Thanks, that is all.'); v=await s.shown('You are welcome.')
  assert.equal(v.room.who,''); assert.deepEqual(s.texts(v).slice(-3),['<back>','> Thanks, that is all.','You are welcome.'])
  const heard=s.l.requests.at(-1).messages.map(wordsOf).join('\n'); assert.match(heard,/The owner talked with Maple himself[\s\S]*not a request to you[\s\S]*Owner: How far\?[\s\S]*Maple: By a third\./)
  // The same after the phone was away, and with the older part read by itself.
  assert.deepEqual(s.texts(await s.view()),s.texts(v))
})
test('another subject goes to another one, which knows what was said, and it can be taken back',async t=>{
  const s=await lab(t); s.his.push(s.hand(),{text:'Asked.'}); s.theirs.push({of:'Maple',text:'In January.'}); await s.says('Roses?'); await s.shown('In January.')
  s.theirs.push({of:'Reed',text:'A small one.'}); await s.says('Boat for the lake?'); let v=await s.shown('A small one.')
  assert.equal(v.room.who,'reed'); assert.deepEqual(s.texts(v).slice(-3),['> Boat for the lake?','<took reed keep>','A small one.'])
  assert.match(s.l.requests.at(-1).messages.map(wordsOf).join('\n'),/What was said before the owner turned to you[\s\S]*Maple: In January\.[\s\S]*Boat for the lake/)
  s.theirs.push({of:'Maple',text:'No boat fits there.'}); await s.post('room/keep'); v=await s.shown('No boat fits there.')
  assert.equal(v.room.who,'maple'); assert.ok(!s.texts(v).includes('A small one.')); assert.equal(s.texts(v).filter((x:string)=>x==='> Boat for the lake?').length,1)
})
test('in doubt, when the small model is slow, and by name',async t=>{
  const s=await lab(t); s.his.push(s.hand(),{text:'Asked.'}); s.theirs.push({text:'In January.'}); await s.says('Roses?'); await s.shown('In January.')
  s.theirs.push({of:'Maple',text:'Stays.'}); const at=Date.now(); await s.says('Slow model, new subject?'); assert.ok(Date.now()-at<4000); assert.equal((await s.shown('Stays.')).room.who,'maple')
  s.theirs.push({of:'Reed',text:'Here.'}); await s.says('Reed, are you there?'); assert.equal((await s.shown('Here.')).room.who,'reed')
})
test('somebody who finishes meanwhile waits, and stands in the thread when it is pressed',async t=>{
  const s=await lab(t); s.his.push(s.hand(),s.hand('reed','A small boat'),{text:'Both asked.'}); s.theirs.push({of:'Maple',text:'In January.'},{of:'Reed',text:'Take the small one.',slowMs:3000})
  await s.says('Roses, and a boat?'); await s.shown('In January.')
  s.theirs.push({of:'Maple',text:'By a third.'}); await s.says('How far?'); let v=await s.shown('By a third.')
  v=await until(async()=>{ const x=await s.view(); return x.crew.threads.some((t:any)=>t.who==='reed'&&t.waits)&&x },'waits')
  assert.equal(v.room.who,'maple'); assert.ok(!s.texts(v).includes('Take the small one.'))
  await s.post('room',{to:'reed'}); v=await s.shown('Take the small one.')
  assert.equal(v.room.who,'reed'); assert.deepEqual(s.texts(v).slice(-3),['By a third.','<answered reed>','Take the small one.'])
  await delay(3000); v=await s.view(); assert.equal(s.texts(v).filter((x:string)=>x==='Take the small one.').length,1,'it is told once'); assert.ok(!v.crew.threads.some((t:any)=>t.waits))
  await s.post('room',{to:''}); assert.equal((await s.view()).room.who,'')
})
test('a question of a specialist is answered in the thread, and Stop is for the one with the word',async t=>{
  const s=await lab(t); await s.post('room',{to:'maple'}); s.theirs.push({tool:{name:'mail_read',args:{}}},{text:'I looked.'}); await s.says('Look into my mail')
  let v=await until(async()=>{ const x=await s.view(); return x.waiting.length&&x },'asked'); const m=v.waiting[0]; assert.match(m.id,/^cr-/); assert.equal(v.mood,'needs_you')
  await s.post('answer',{messageId:m.id,runId:m.blocks[0].runId,effectId:m.blocks[0].effectId,answer:'allow'}); v=await s.shown('I looked.'); assert.match(s.l.requests.at(-1).messages.map(wordsOf).join('\n'),/answer: true/)
  s.theirs.push({text:'too late',slowMs:8000}); await s.says('And again'); await until(async()=>(await s.view()).mood==='working','works'); await s.post('stop'); v=await until(async()=>{ const x=await s.view(); return x.mood==='idle'&&x },'stopped',6000); assert.equal(v.messages.at(-1).blocks.at(-1).note,'stopped')
})
test('an app that does not know of it talks with the assistant alone, as before',async t=>{
  const s=await lab(t,false); s.his.push(s.hand(),{text:'Asked.'}); s.theirs.push({text:'In January.'}); await s.says('Roses?'); let v=await s.shown('In January.')
  assert.equal(v.room,undefined); s.his.push({text:'I am still here.'}); await s.says('How far?'); v=await s.shown('I am still here.'); assert.deepEqual(s.texts(v).slice(-2),['> How far?','I am still here.'])
})

// ---- steps that bind the owner (openspec crew-acts)
const ORDER={tool:{name:'ask_to_do',args:{kind:'buy',shop:'https://shop.example/roses',item:'Red rose, bare root',most:24.5,currency:'USD'}}}
const decide=(s:any,m:any,answer:string)=>s.post('answer',{messageId:m.id,runId:m.blocks[0].runId,effectId:m.blocks[0].effectId,answer})
const asked=(s:any)=>until(async()=>{ const x:any=await s.view(); return x.waiting[0]?.blocks[0].kind==='approval'&&x },'asked')
test('order it: he approves in the thread, the assistant does it unseen, and the same one tells him how it ended',async t=>{
  const s=await lab(t); await s.post('room',{to:'maple'}); s.theirs.push(ORDER,{text:'It is on its way.'},{text:'Ordered. It comes on Friday.'})
  let id=''; s.his.push({get tool(){ id=/step (ca-[0-9a-f]+)/.exec(s.l.requests.at(-1).messages.map(wordsOf).join('\n'))![1]; return {name:'crew',args:{action:'did',id,outcome:'done',text:'Order 4711, arrives Friday.'}} }},{text:'secret chatter'})
  await s.says('Good, order that rose.'); let v=await asked(s); const m=v.waiting[0]
  assert.match(m.id,/^cr-/); assert.equal(m.who,'maple'); assert.equal(v.mood,'needs_you'); assert.equal(v.crew.threads[0].state,'needs_owner'); assert.match(m.blocks[0].folded.parts[0].text,/Red rose, bare root[\s\S]*shop\.example\/roses[\s\S]*\$24\.50/); assert.equal(m.blocks[0].folded.note,undefined)
  const before=s.l.requests.length; assert.ok(!s.l.requests.some((r:any)=>/step ca-/.test(r.messages.map(wordsOf).join('\n'))),'nothing is passed on before his yes')
  await decide(s,m,'allow'); v=await s.shown('It comes on Friday.')
  assert.equal(v.room.who,'maple'); assert.ok(s.l.requests.length>before); assert.ok(!s.texts(v).some((x:string)=>/secret chatter|\[step|4711/.test(x)),s.texts(v).join('|'))
  assert.deepEqual(s.texts(v).slice(-4),['> Good, order that rose.','? Order this? approved','It is on its way.','Ordered. It comes on Friday.'])
  const told=s.l.requests.filter((r:any)=>/You are Maple/.test(wordsOf(r.messages[0]))).at(-1).messages.map(wordsOf).join('\n'); assert.match(told,/It is done\.[\s\S]*Order 4711/)
  await delay(1500); assert.equal(s.l.requests.filter((r:any)=>/\[step ca-/.test(wordsOf(r.messages.at(-1)))&&!/You are Maple/.test(wordsOf(r.messages[0]))).length,1,'once')
})
test('a no ends it, and a specialist has nothing with which it could do it itself',async t=>{
  const s=await lab(t); await s.post('room',{to:'maple'}); s.theirs.push(ORDER,{text:'Then not.'}); await s.says('Order that rose?'); const v=await asked(s); await decide(s,v.waiting[0],'deny'); await s.shown('Then not.')
  await delay(500); assert.ok(!s.l.requests.some((r:any)=>/\[step ca-/.test(r.messages.map(wordsOf).join('\n')))); assert.match(s.l.requests.at(-1).messages.map(wordsOf).join('\n'),/He said no\. Nothing was done/)
  const tools=s.l.requests.at(-1).tools.map((x:any)=>x.function.name); assert.ok(tools.includes('ask_to_do')); for(const no of ['wallet_pay','wallet_request','outbox','connection','fill_login','browser_navigate','crew'])assert.ok(!tools.includes(no),no)
})
test('Stop while he is asked: nothing is done',async t=>{
  const s=await lab(t); await s.post('room',{to:'maple'}); s.theirs.push(ORDER); await s.says('Order it'); await asked(s); await s.post('stop'); await until(async()=>!(await s.view()).waiting.length,'gone'); await delay(800)
  assert.ok(!s.l.requests.some((r:any)=>/\[step ca-/.test(r.messages.map(wordsOf).join('\n'))))
})
