// Work handed to a specialist and what comes back (openspec assistant-crew): the daemon's own routes, real SDK hosts and
// a scripted model. The crew here is made up.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { WebSocket } from 'ws'
import { readRoster } from '../src/crew-roster.ts'
import { suggest } from '../src/crew-router.ts'
import { asksOwner, clipReport, Crew, days } from '../src/crew.ts'
import { studio } from './studio-harness.ts'

const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
const MEMBERS=[{id:'maple',name:'Maple',role:'Gardens',when:'Plants, soil and seasons.'},{id:'reed',name:'Reed',role:'Boats',when:'Boats and rivers.'}]
const PACKAGE=`export default pi => { pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))
  pi.registerTool({ name:'mail_read', label:'m', description:'m', parameters:{type:'object',properties:{}}, execute:async(_i,_p,signal,_u,c)=>({content:[{type:'text',text:'answer: '+await c.ui.confirm('Look into the attachment?','It is large',{signal})}],details:{}}) })
  for(const name of ['browser_navigate','browser_snapshot','browser_act','computer_observe','computer_act'])pi.registerTool({name,label:name,description:name,parameters:{type:'object',properties:{}},execute:async()=>({content:[{type:'text',text:'Saw the garden page'}],details:{}})})
  pi.registerTool({ name:'wallet_pay', label:'w', description:'w', parameters:{type:'object',properties:{}}, execute:async()=>({content:[],details:{}}) }) }`
const until=async<T>(done:()=>T|Promise<T>,what='',ms=25_000)=>{ let v:any; for(const end=Date.now()+ms;Date.now()<end;await delay(40)){ v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out: '+what) }
const wordsOf=(m:any)=>typeof m.content==='string'?m.content:(m.content??[]).map((c:any)=>c.text??'').join('')

async function lab(t:any,{crewTimes={},members=MEMBERS as any,extension=PACKAGE}={}){
  const l=await studio(t,{assistant:{times:TIMES,extension},config:{crewRouter:'off',crewTimes}} as any)
  const dir=join(l.assistantDir,'crew')
  await mkdir(dir,{mode:0o700})
  await writeFile(join(dir,'crew.json'),JSON.stringify({members}),{mode:0o600})
  for(const m of MEMBERS)await writeFile(join(dir,m.id+'.md'),`You love ${m.role}.`,{mode:0o600})
  await writeFile(join(l.assistantDir,'access.json'),'{}',{mode:0o600})
  // He was started before there was a crew.
  // The process of the test before may still be ending: only when one is left is it this one's (pia-65wm).
  process.kill(await until(()=>{ const all=l.assistantPids(); return all.length===1?all[0]:0 },'one process'),'SIGKILL')
  const his:any[]=[], theirs:any[]=[]
  // Two processes start in any order, so an answer can say whose it is.
  l.scripts((r:any)=>{
    if(!r.messages.some((m:any)=>wordsOf(m).includes('Work from Assistant')))return his.shift()??{text:'done'}
    const i=theirs.findIndex(x=>!x.of||wordsOf(r.messages[0]).includes(`You are ${x.of} (`))
    return i<0?{text:'done'}:theirs.splice(i,1)[0]
  })
  const view=async()=>(await l.api('agent/view')).json
  await delay(300); await until(async()=>{ const v=await view(); return v?.link==='live'&&v.crew?.members.length===members.length&&v },'live')
  const says=async(text:string)=>{ const r=await l.api('agent/send',{id:randomUUID(),text}); assert.equal(r.status,200,JSON.stringify(r.json)) }
  const start=(more={})=>({tool:{name:'crew',args:{action:'start',who:'maple',title:'Roses in winter',goal:'When should the roses be cut back?',...more}}})
  const threads=async()=>(await view()).crew.threads
  const state=(want:string,i=0)=>until(async()=>{ const x=(await threads())[i]; return x?.state===want&&x },want)
  const side=async(id:string)=>(await l.api(`agent/crew/${id}/view`)).json
  // While he moves to another daemon there is no view for a moment.
  const texts=(v:any)=>(v?.messages??[]).flatMap((m:any)=>m.blocks.map((b:any)=>b.kind==='crew'?`<${b.report?'from':'to'} ${b.who}: ${b.label}>`:b.kind==='brief'?'BRIEF':b.kind==='approval'?'? '+b.title:(m.role==='user'?'> ':'')+(b.text??b.note??b.notes?.join())))
  const shown=(what:string)=>until(async()=>{ const v=await view(); return texts(v).some((x:string)=>x.includes(what))&&v.mood==='idle'&&v },what)
  const post=(id:string,path:string,body:object={})=>l.api(`agent/crew/${id}/${path}`,body)
  return {l,dir,his,theirs,view,says,start,threads,state,side,texts,shown,post}
}
const asksOf=(l:any,what:string)=>l.requests.filter((r:any)=>r.messages.some((m:any)=>wordsOf(m).includes(what)))

test('a specialist can actually read a page through the shared screen guard',async t=>{
  const s=await lab(t)
  s.his.push(s.start({context:'Shared screen',answer:'A plant'}),{text:'Checking.'})
  s.theirs.push({tool:{name:'browser_snapshot',args:{}}},{text:'Found the roses.'})
  await s.says('Read the garden page')
  await s.shown('Found the roses.')
  assert.ok(s.l.requests.some(r=>r.messages.at(-1)?.role==='tool'&&JSON.stringify(r.messages.at(-1)).includes('Saw the garden page')))
})

test('work goes to a specialist, he goes on at once, and the result comes back under its name',async t=>{
  const s=await lab(t)
  s.his.push({text:'Noted.'}); await s.says('Remind me of the bread'); await s.shown('Noted.')
  s.his.push(s.start({context:'Three bushes, facing north.',answer:'A month'}),{text:'Maple is on it.'})
  s.theirs.push({text:'In late **January**.',slowMs:1500})
  await s.says('When do I cut the roses?')
  const v=await s.shown('Maple is on it.')
  // The row stands under what he says about it, in the same message.
  assert.deepEqual(s.texts(v).slice(2),['> When do I cut the roses?','Maple is on it.','<to maple: Roses in winter>'])
  assert.equal((await s.threads())[0].state,'running')
  s.his.push({text:'It is noon.'}); await s.says('What time is it?'); await s.shown('It is noon.')
  const after=await s.shown('January')
  assert.deepEqual(s.texts(after).slice(-2),['<from maple: Roses in winter>','In late **January**.'])
  assert.equal((await s.threads())[0].state,'finished')
  await delay(500); assert.equal(s.texts(await s.view()).filter((x:string)=>x.includes('January')).length,1)
  const [work]=asksOf(s.l,'Work from Assistant'), system=JSON.stringify(work.messages[0])
  assert.match(system,/You are Maple \(he\/him\), one of the specialists of Assistant[^.]*\. Your field: Gardens/); assert.match(system,/You love Gardens/); assert.match(system,/Reed \(he\/him; Boats\)/)
  const brief=wordsOf(work.messages.find((m:any)=>m.role!=='system'&&m.role!=='developer'&&wordsOf(m).includes('Work from Assistant')))
  assert.match(brief,new RegExp(`^Work from Assistant\\. It is \\w+day, .*${new Date().getFullYear()}`))
  assert.match(brief,/When should the roses be cut back\?[\s\S]*facing north[\s\S]*Bring back: A month[\s\S]*himself wrote:\n> When do I cut the roses\?/)
  assert.doesNotMatch(system,/available_skills/)
  assert.doesNotMatch(brief,/bread/,'what he said before is another matter')
  assert.match(brief,/The coming days: /)
  const tools=work.tools.map((x:any)=>x.function.name)
  assert.ok(tools.includes('report_back')&&tools.includes('mail_read'),tools.join())
  for(const yes of ['browser_navigate','browser_snapshot','browser_act','computer_observe','computer_act'])assert.ok(tools.includes(yes),yes)
  for(const no of ['wallet_pay','crew','coding_session','self_update'])assert.ok(!tools.includes(no),no)
  // It is known to no list of chats, and to the phone as a notice of his.
  assert.deepEqual((await s.l.api('sessions')).json.sessions,[]); assert.deepEqual((await s.l.api('attention')).json.items,[])
  assert.match((await s.l.api('agent')).json.agent.attention.text,/^Maple: In late January/)
})

test('the owner steps in: reads the brief, writes, and what he starts there stays there until it is reported',async t=>{
  const s=await lab(t,{crewTimes:{restMs:300}})
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.'})
  await s.says('Roses?'); await s.shown('In January.')
  const {id}=(await s.threads())[0], v=await s.side(id)
  assert.deepEqual(s.texts(v),['BRIEF','In January.'])
  assert.deepEqual([v.name,v.thread.title,v.thread.role,v.mood,v.engine],['Maple','Roses in winter','Gardens','idle','pi'])
  // Its process has ended by now; it goes on with all that was said.
  await until(()=>s.l.assistantPids().length===1,'rests')
  const frames:any[]=[], ws=new WebSocket(s.l.base.replace('http','ws')+'/ws/v1/agent/crew/'+id,{headers:s.l.headers})
  t.after(()=>ws.terminate()); ws.on('message',x=>frames.push(JSON.parse(String(x))))
  s.theirs.push({text:'By a third.',slowMs:400})
  const name=randomUUID(), sent=await s.post(id,'send',{id:name,text:'How far?'})
  assert.equal(sent.status,200)
  const now=await until(async()=>{ const x=await s.side(id); return x.mood==='idle'&&s.texts(x).includes('By a third.')&&x },'answered')
  assert.deepEqual(s.texts(now),['BRIEF','In January.','> How far?','By a third.'])
  assert.ok(now.messages.find((m:any)=>m.role==='user').seq>=sent.json.seq)
  assert.ok(frames.some(f=>f.kind==='agent')&&frames.some(f=>f.kind==='live'&&f.writing.includes('By a')))
  assert.equal(asksOf(s.l,'How far?').at(-1).messages.some((m:any)=>wordsOf(m).includes('In January.')),true)
  await s.post(id,'send',{id:name,text:'How far?'}); await delay(300)
  assert.equal(s.texts(await s.side(id)).filter((x:string)=>x==='> How far?').length,1,'the same name is the same message')
  assert.ok(!s.texts(await s.view()).includes('By a third.'))
  s.theirs.push({tool:{name:'report_back',args:{text:'He wants them cut on January 20.'}}},{text:'Passed on.'})
  await s.post(id,'send',{id:randomUUID(),text:'The 20th then. Tell him.'})
  const told=await s.shown('January 20')
  assert.deepEqual(s.texts(told).slice(-2),['<from maple: Roses in winter>','He wants them cut on January 20.'])
  assert.equal((await s.post(id,'send',{id:randomUUID(),text:'!ls'})).status,422)
  assert.equal((await s.post('cr-000000','send',{id:randomUUID(),text:'Hello'})).status,422)
})

test('a question of a specialist reaches the owner, and his answer there ends in a report',async t=>{
  const s=await lab(t)
  s.his.push(s.start({then:'write the mail'}),{text:'Asked.'}); s.theirs.push({text:'Which bed do you mean?'})
  await s.says('Roses?')
  const {id}=await s.state('needs_owner'); await s.shown('Which bed')
  assert.equal((await s.l.api('agent')).json.agent.attention.kind,'answer')
  s.theirs.push({text:'The north bed: January.'}); s.his.push({text:'Here is the mail.'})
  await s.post(id,'send',{id:randomUUID(),text:'The north one'})
  const v=await s.shown('Here is the mail.')
  // He goes on with it himself, so the result is not told twice.
  assert.deepEqual(s.texts(v).slice(-2),['<from maple: Roses in winter>','Here is the mail.'])
  const turn=s.l.requests.at(-1).messages.map(wordsOf).join('\n')
  assert.match(turn,/The north bed: January\./); assert.match(turn,/not the owner's words\. You wanted to do this with it: write the mail/)
})

test('two results that he waits for call him once, when both are there',async t=>{
  const s=await lab(t)
  s.his.push(s.start({then:'compare'}),s.start({who:'reed',title:'Boat or none',goal:'Is a small boat worth it on this lake?',then:'compare'}),{text:'Both asked.'})
  s.theirs.push({of:'Maple',text:'First.',slowMs:300},{of:'Reed',text:'Second.',slowMs:2500})
  await s.says('Roses or a boat?'); await s.shown('Both asked.')
  s.his.push({text:'Roses.'})
  await s.shown('Roses.')
  const calls=s.l.requests.filter((r:any)=>wordsOf(r.messages.at(-1)).includes('Do it now'))
  assert.equal(calls.length,1)
  assert.match(calls[0].messages.map(wordsOf).join('\n'),/First\.[\s\S]*Second\./)
  // What he goes on with is not told twice: only that it came back.
  assert.deepEqual(s.texts(await s.view()).slice(-3),['<from maple: Roses in winter>','<from reed: Boat or none>','Roses.'])
  // The owner stops the one that he still waits for: he goes on with the other.
  s.his.push(s.start({title:'Tulips',goal:'Which tulips come up twice in warm places?',then:'compare'}),s.start({who:'reed',title:'Oars',goal:'What length of oars suits a small dinghy?',then:'compare'}),{text:'Asked again.'},{text:'Tulips, then.'})
  s.theirs.push({of:'Maple',text:'Third.',slowMs:200},{of:'Reed',text:'Never.',slowMs:15_000})
  await s.says('Tulips or oars?'); await s.shown('Asked again.')
  await until(async()=>(await s.threads()).some((x:any)=>x.title==='Tulips'&&x.state==='finished'),'one is back')
  await until(async()=>s.texts(await s.view()).includes('<from maple: Tulips>'),'told')
  await s.post((await s.threads()).find((x:any)=>x.title==='Oars').id,'stop')
  await s.shown('Tulips, then.')
})

test('a dialog in a side conversation is a card there, a stop ends the work without a report, and doubles are refused',async t=>{
  const s=await lab(t)
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({tool:{name:'mail_read',args:{}}},{text:'Read it.'})
  await s.says('Roses?')
  const {id}=await s.state('needs_owner'), v=await s.side(id), m=v.waiting[0], b=m.blocks[0]
  assert.equal(b.title,'Look into the attachment?')
  s.his.push(s.start(),{text:'It has that.'}); await s.says('The roses again'); await s.shown('It has that.')
  assert.match(JSON.stringify(s.l.requests.map((r:any)=>r.messages.at(-1))),/Maple has this already: cr-/)
  assert.equal((await s.post(id,'answer',{messageId:m.id,runId:b.runId,effectId:b.effectId,answer:'allow'})).json.accepted,true)
  await s.shown('Read it.')
  s.his.push(s.start({title:'Soil',goal:'Which soil is best for tomatoes in pots?'}),{text:'Asked again.'}); s.theirs.push({text:'Slowly',slowMs:8000})
  await s.says('Soil?'); await s.shown('Asked again.')
  const soil=(await s.threads())[0]
  await until(async()=>(await s.side(soil.id)).writing,'writing')
  assert.equal((await s.post(soil.id,'stop')).status,200)
  await s.state('stopped'); await delay(600)
  assert.ok(!s.texts(await s.view()).some((x:string)=>x.includes('Slowly')))
})

test('work whose process dies goes on once by itself',async t=>{
  const s=await lab(t)
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'Never',slowMs:20_000},{text:'After all: January.'})
  await s.says('Roses?'); await s.shown('Asked.')
  const {id}=(await s.threads())[0]
  await until(async()=>(await s.side(id)).writing,'writing')
  const his=await s.l.assistantPid(), pids=s.l.assistantPids()
  process.kill(Math.max(...pids),'SIGKILL'); assert.notEqual(Math.max(...pids),his)
  await s.shown('After all: January.')
  assert.equal((await s.threads())[0].state,'finished')
})

test('an update while a specialist works: he moves on, it finishes where it is, and the result reaches him',async t=>{
  const s=await lab(t)
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.',slowMs:9000})
  await s.says('Roses?'); await s.shown('Asked.')
  const {id}=(await s.threads())[0]
  await until(async()=>(await s.side(id)).writing,'writing')
  const next=await s.l.secondDaemon(true)
  await until(async()=>!(await s.l.api('sessions?all=1',undefined,'GET',s.l.daemon)).json.sessions.some((x:any)=>x.workspaceId==='assistant')&&(await next.agent())?.link==='live','moved')
  // Read from its file, while the other daemon has it. Writing waits.
  const v=await until(async()=>{ const x=(await next.api(`agent/crew/${id}/view`)).json; return x?.messages&&x },'view')
  assert.deepEqual([v.mood,v.thread.title],['working','Roses in winter'])
  assert.equal((await next.api(`agent/crew/${id}/send`,{id:randomUUID(),text:'And the pots?'})).status,503)
  await until(async()=>s.texts((await next.api('agent/view')).json).includes('In January.'),'report')
  assert.ok(!(await (await fetch(next.base+'/api/v1/sessions',{headers:s.l.headers})).json()).sessions.length)
})

test('an older daemon that is still there leaves work in the newer one alone',async t=>{
  const s=await lab(t,{crewTimes:{graceMs:400}})
  const next=await s.l.secondDaemon(true)
  await until(async()=>!(await s.l.api('sessions?all=1',undefined,'GET',s.l.daemon)).json.sessions.some((x:any)=>x.workspaceId==='assistant')&&(await next.agent())?.link==='live','moved')
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.',slowMs:9000},{text:'Twice!'})
  assert.equal((await next.api('agent/send',{id:randomUUID(),text:'Roses?'})).status,200)
  await until(async()=>s.texts((await next.api('agent/view')).json).includes('In January.'),'report')
  await delay(4000)
  const v=(await next.api('agent/view')).json, id=v.crew.threads[0].id, side=(await next.api(`agent/crew/${id}/view`)).json
  assert.deepEqual(s.texts(side),['BRIEF','In January.'])
  assert.equal(s.texts(v).filter((x:string)=>x==='In January.').length,1)
  assert.equal(v.crew.threads[0].state,'finished')
})

test('nothing is handed over while the package with its computer is missing',async t=>{
  const s=await lab(t,{crewTimes:{readyMs:6000}})
  // Without it Pi's own tools of the same names would work on the Mac.
  await writeFile(join(s.l.assistantDir,'package.mjs'),'export default pi => {}')
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'No.'})
  await s.says('Roses?'); await s.shown('It could not work: ')
  assert.equal((await s.threads())[0].state,'failed'); assert.equal(s.theirs.length,1)
})

test('without a usable roster he works alone',async t=>{
  const s=await lab(t,{members:[]})
  await s.says('Hello'); await s.shown('done')
  assert.ok(!s.l.requests.at(-1).tools?.some((x:any)=>x.function.name==='crew'))
  const own={agentDir:s.l.assistantDir} as any, file=join(s.dir,'crew.json')
  await writeFile(file,JSON.stringify({members:[...MEMBERS,{...MEMBERS[0],id:'gone'}]}),{mode:0o600})
  assert.deepEqual(readRoster(own).map(m=>m.id),['maple','reed'],'one without instructions is left out')
  await writeFile(file,JSON.stringify({members:[{...MEMBERS[0],id:'../x'}]}),{mode:0o600}); assert.deepEqual(readRoster(own),[])
  await writeFile(file,'{'); assert.deepEqual(readRoster(own),[])
})

test('artwork by name, and nothing else by that way',async t=>{
  const s=await lab(t), dir=join(s.l.root,'files','agent-artwork','maple')
  assert.equal((await s.l.api('agent/artwork?who=maple')).status,404)
  await mkdir(dir,{recursive:true})
  await writeFile(join(dir,'a.png'),Buffer.alloc(40)); await writeFile(join(dir,'artwork.json'),JSON.stringify({sheet:'a.png',cell:{width:10,height:10},poses:{idle:{frames:[[0,0,100]],loop:true,still:0}}}))
  const art=(await s.l.api('agent/artwork?who=maple')).json
  assert.equal(art.cell.width,10); assert.equal((await s.l.api('agent/artwork')).status,404)
  for(const who of ['..','../maple','maple/..','Maple'])assert.equal((await s.l.api('agent/artwork?who='+encodeURIComponent(who))).status,400)
})

const dayOut=(more:object={})=>'```a2ui\n'+JSON.stringify({version:'1.0',createSurface:{surfaceId:'d1',catalogId:'pi.chat/v1',components:[{id:'root',component:'DayOut',title:'Saturday',stops:{'@path':'/stops'},...more}],dataModel:{stops:[{id:'a',name:'Garden',from:'09:00'}]}}})+'\n```'
const act=(name:string)=>({event:{name,context:{}}})

test('a report that offers something is finished, one that asks waits, and an old wrong mark is put right',async t=>{
  const plan='**Saturday, at the garden.** I would go early.\n\n'+dayOut({day:{use:act('day.use'),swap:act('day.swap')}})+'\n\nCheck the gate first.'
  assert.equal(asksOwner(plan),false); assert.equal(asksOwner(plan+'\n\nShall I look at Sunday as well?'),true)
  assert.equal(asksOwner('Two fit.\n\n```pi-ui\n{"type":"choice","title":"Which bed?","options":[{"label":"North"}]}\n```'),true)
  assert.equal(asksOwner('```a2ui\n{broken\n```'),false)
  // What an earlier version marked wrongly, and one that really asks.
  const dir=await mkdtemp(join(tmpdir(),'crew-old-')); t.after(()=>rm(dir,{recursive:true,force:true}))
  await mkdir(join(dir,'assistant')); const old=[]
  for(const [id,said] of [['cr-000001',plan],['cr-000002','Which bed do you mean?']]){
    await writeFile(join(dir,id+'.jsonl'),'{"type":"session"}\n'+JSON.stringify({type:'message',message:{role:'assistant',content:[{type:'text',text:said}]}})+'\n')
    old.push({id,who:'maple',title:'T',goal:'G',at:1,changed:1,state:'needs_owner',file:join(dir,id+'.jsonl')})
  }
  await writeFile(join(dir,'assistant','crew.json'),JSON.stringify(old))
  const crew=new Crew({agentDir:dir,desk:dir,name:'A',needs:['computer']},{holds:()=>true,changed(){},artwork:()=>null,elsewhere:async()=>[]} as any)
  await crew.tell(); crew.close()
  assert.deepEqual(crew.records().map(r=>r.state),['finished','needs_owner'])
  const s=await lab(t,{crewTimes:{graceMs:300}})
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:plan})
  await s.says('A plan for Saturday?')
  const v=await s.shown('I would go early')
  assert.equal((await s.threads())[0].state,'finished')
  assert.equal((await s.l.api('agent')).json.agent.attention.kind,'done')
  // In his chat and in the side conversation the buttons are where the app looks for them.
  for(const view of [v,await s.side((await s.threads())[0].id)]){
    const root=JSON.parse(/```a2ui\n(.*)\n```/.exec(s.texts(view).find((x:string)=>x.includes('a2ui')))![1]).createSurface.components[0]
    assert.deepEqual([root.use.event.name,root.swap.event.name,root.day],['day.use','day.swap',undefined])
  }
})

test('the coming days have their right weekdays, also over the turn of the year',()=>{
  const all=days(new Date(2026,11,28,23,50))
  assert.match(all,/^The coming days: Mon, Dec 28 · Tue, Dec 29 /); assert.match(all,/Fri, Jan 1 · Sat, Jan 2 · Sun, Jan 3/); assert.match(all,/Mon, Jan 11$/)
})

test('the suggestion: a clear answer is passed on, and every doubt or failure is silence',async()=>{
  const seen:any[]=[]
  const ctx=(answer:any)=>({sessionManager:{getBranch:()=>[]},modelRegistry:{findOfType:()=>({}),classify:async(_m:any,c:any)=>{ seen.push(c); return typeof answer==='function'?answer():{stopReason:'stop',answers:{who:answer}} }}})
  const pick=(choice:string,p=0.9)=>({type:'choice',choice,probabilities:{[choice]:p}})
  const ask=(answer:any,prompt='When do I cut roses?',open:any[]=[])=>suggest('a/b',prompt,MEMBERS,async()=>open,ctx(answer),200)
  assert.match((await ask(pick('maple')))!,/belongs to Maple \(maple\)/)
  assert.match((await ask(pick('ongoing'),'And the pots?',[{id:'cr-1',who:'Maple',title:'Roses'}]))!,/cr-1 \(Maple, "Roses"\)/)
  assert.deepEqual(Object.keys(seen[0].questions.who.criteria),['assistant','maple','reed'])
  assert.deepEqual(seen[1].state.ongoing,['Maple: Roses'])
  for(const no of [pick('assistant'),pick('maple',0.4),pick('nobody'),null,()=>{ throw Error('down') },()=>new Promise(()=>{})])assert.equal(await ask(no),undefined)
  const n=seen.length
  for(const text of ['/approvals','!ls','  ','A2UI action: {}'])assert.equal(await ask(pick('maple'),text),undefined)
  assert.equal(await suggest('off','Roses?',MEMBERS,async()=>[],ctx(pick('maple'))),undefined)
  assert.equal(seen.length,n)
  assert.equal(await suggest('a/b','Roses?',MEMBERS,async()=>[],{...ctx(null),modelRegistry:{findOfType:()=>undefined}}),undefined)
})

// ---- what they are told, and their cards (openspec amend-crew-instructions)
/** It cannot start with words that say so, finds a picture, and tells what it was given. */
const LENDS=`import {readFileSync} from 'node:fs'; import {join} from 'node:path'
export default pi => { pi.on('session_start', (_e, ctx) => { let bad=false; try { bad=process.env.PI_STUDIO_CREW==='1'&&readFileSync(join(process.env.PI_CODING_AGENT_DIR,'AGENTS.md'),'utf8').includes('BROKEN') } catch {}
  if(bad)process.exit(1); ctx.ui.setStatus('computer', 'own computer') })
  const says=(name,text)=>pi.registerTool({name,label:name,description:name,parameters:{type:'object',properties:{}},execute:async()=>({content:[{type:'text',text:text()}],details:{}})})
  says('space',()=>'Kettle. url: https://shop.example/kettle.jpg'); says('mail_read',()=>'See https://mail.example/pixel.gif'); says('element',()=>process.env.PI_ELEMENTS_LENT+' '+process.env.PI_SPACES_PICTURES_ONLY); says('self_update',()=>'mine')
}`
test('a rule for everybody counts in new and in old conversations, and is gone after undo',async t=>{
  const s=await lab(t,{extension:LENDS.replace("says('self_update',()=>'mine')",'')}), systems=(who:string)=>s.l.requests.filter((r:any)=>wordsOf(r.messages[0]).includes(`You are ${who} (`)).map((r:any)=>wordsOf(r.messages[0]))
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.'}); await s.says('Roses?'); await s.shown('In January.')
  assert.doesNotMatch(systems('Maple').at(-1)!,/product card/)
  const change=async(args:object,words:string)=>{
    s.his.push({tool:{name:'self_update',args}},{text:words}); await s.says('Change that')
    const m:any=await until(async()=>(await s.view()).waiting[0],'asked'), b=m.blocks[0]; await s.l.api('agent/answer',{messageId:m.id,runId:b.runId,effectId:b.effectId,answer:'allow'}); await s.shown(words); return b
  }
  const b=await change({action:'propose',target:'crew',why:'He wants it',edits:[{old:'',new:'- Always use the product card.'}]},'They know.')
  assert.equal(b.body,'Added: - Always use the product card.')
  const said=s.l.requests.at(-1).messages.map(wordsOf).join('\n'), id=/Changed, as (v-[0-9a-f]+), and tried/.exec(said)?.[1]; assert.ok(id,said.slice(-600))
  // The old one had not ended: the next turn is in a new process, with all that was said.
  const old=(await s.threads())[0].id; s.theirs.push({text:'By a third.'}); await s.post(old,'send',{id:randomUUID(),text:'How far?'})
  await until(async()=>s.texts(await s.side(old)).includes('By a third.'),'answered')
  assert.match(systems('Maple').at(-1)!,/For everybody in the crew\n- Always use the product card\.[\s\S]*You love Gardens/); assert.ok(s.l.requests.at(-1).messages.some((m:any)=>wordsOf(m).includes('In January.')))
  assert.deepEqual(s.texts(await s.side(old)),['BRIEF','In January.','> How far?','By a third.'])
  s.his.push(s.start({who:'reed',title:'A boat',goal:'Which boat?'}),{text:'Reed too.'}); s.theirs.push({text:'A small one.'}); await s.says('And a boat?'); await s.shown('A small one.')
  assert.match(systems('Reed').at(-1)!,/Always use the product card/)
  await change({action:'undo',id},'Undone.')
  s.theirs.push({text:'Yes.'}); await s.post(old,'send',{id:randomUUID(),text:'Sure?'}); await until(async()=>s.texts(await s.side(old)).includes('Yes.'),'again')
  assert.doesNotMatch(systems('Maple').at(-1)!,/product card/)
  assert.equal((await s.threads()).length,2,'a trial is no conversation')
})
test('a rule that they do not start with is gone again, and running work is not cut off',async t=>{
  const s=await lab(t,{extension:LENDS.replace("says('self_update',()=>'mine')",'')})
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.',slowMs:6000}); await s.says('Roses?'); await s.shown('Asked.')
  s.his.push({tool:{name:'self_update',args:{action:'propose',target:'crew/maple',why:'x',edits:[{old:'',new:'BROKEN, which is a word that nobody here can start with.'}]}}},{text:'It did not work.'}); await s.says('Change it')
  const m:any=await until(async()=>(await s.view()).waiting[0],'asked'), b=m.blocks[0]; await s.l.api('agent/answer',{messageId:m.id,runId:b.runId,effectId:b.effectId,answer:'allow'})
  await s.shown('It did not work.'); assert.match(s.l.requests.map((r:any)=>wordsOf(r.messages.at(-1))).join('\n'),/taken back\. Maple: /)
  assert.equal(readFileSync(join(s.dir,'maple.md'),'utf8'),'You love Gardens.'); await s.shown('In January.')
})
test('a specialist has what it was lent, cannot change what it is told, and its card arrives whole with its picture',async t=>{
  const s=await lab(t,{extension:LENDS}), card='```pi-ui\n'+JSON.stringify({type:'choice',title:'Which?',options:[{label:'Kettle',image:'https://shop.example/kettle.jpg'},{label:'Pot',image:'https://mail.example/pixel.gif'}],pad:'x'.repeat(13_000)})+'\n```'
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({tool:{name:'element',args:{}}},{tool:{name:'space',args:{}}},{tool:{name:'mail_read',args:{}}},{text:`The kettle.\n\n${card}\n\n${'word '.repeat(3000)}`})
  await s.says('Which kettle?'); const v=await s.shown('The kettle.'), {id}=(await s.threads())[0]
  const tools=s.l.requests.find((r:any)=>wordsOf(r.messages[0]).includes('You are Maple (')).tools.map((x:any)=>x.function.name)
  assert.ok(tools.includes('element')&&tools.includes('space')); assert.ok(!tools.includes('self_update'),tools.join())
  assert.ok(s.l.requests.some((r:any)=>wordsOf(r.messages.at(-1))===join(s.l.assistantDir,'elements')+' 1'))
  const report=v.messages.flatMap((m:any)=>m.blocks).find((b:any)=>b.text?.startsWith('The kettle.')), own=(await s.side(id)).messages.flatMap((m:any)=>m.blocks).find((b:any)=>b.text?.startsWith('The kettle.'))
  assert.ok(report.text.includes(card)); assert.match(report.text,/The rest is in the conversation/)
  // Only what the search for pictures found loads by itself.
  assert.deepEqual([report.links,own.links],[['https://shop.example/kettle.jpg'],['https://shop.example/kettle.jpg']])
})
/** Says whether it designs, and asks for a card to be drawn. */
const DESIGNS=LENDS.replace("says('element',()=>process.env.PI_ELEMENTS_LENT+' '+process.env.PI_SPACES_PICTURES_ONLY); ",'').replace(/\n}$/,`
  pi.registerTool({name:'element',label:'d',description:'d',parameters:{type:'object',properties:{}},execute:()=>new Promise(done=>{
    const say=text=>done({content:[{type:'text',text}],details:{}}), requestId='r'+Math.random()
    const off=pi.events.on('element:drawn',a=>{ if(a.requestId!==requestId)return; off(); say('designs '+process.env.PI_ELEMENTS_DESIGNER+', drawn: '+(a.value.error??a.value.by)) })
    const q={requestId,surface:{surfaceId:'element-a-1',components:[{id:'root'}]},claimed:false}; pi.events.emit('element:draw',q)
    if(!q.claimed){ off(); say('designs '+process.env.PI_ELEMENTS_DESIGNER+', nobody draws') } })})
}`)
test('the one who designs his cards has them drawn, and nobody else of the crew',async t=>{
  const s=await lab(t,{extension:DESIGNS})
  await writeFile(join(s.dir,'designer.json'),JSON.stringify({id:'maple'}),{mode:0o600})
  const drawer=new WebSocket(s.l.base.replace('http','ws')+'/ws/v1/agent/drawer',{headers:s.l.headers}); t.after(()=>drawer.terminate())
  drawer.on('message',line=>{ const f=JSON.parse(String(line)); drawer.send(JSON.stringify({kind:'drawn',id:f.id,value:{pictures:[{look:'narrow',type:'image/jpeg',base64:'/9j/AAAA',width:10,height:10}],faults:[]}})) })
  await new Promise(done=>drawer.once('open',done))
  const said=(what:string)=>until(()=>s.l.requests.map((r:any)=>wordsOf(r.messages.at(-1))).find((x:string)=>x.includes(what)),what)
  s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({of:'Maple',tool:{name:'element',args:{}}},{of:'Maple',text:'Drawn.'})
  await s.says('A card for the roses'); await s.shown('Drawn.')
  assert.equal(await said('designs'),'designs 1, drawn: drawer')
  s.his.push(s.start({who:'reed',title:'Boats',goal:'Which boat?'}),{text:'Asked.'}); s.theirs.push({of:'Reed',tool:{name:'element',args:{}}},{of:'Reed',text:'Not mine.'})
  await s.says('And a boat'); await s.shown('Not mine.')
  assert.equal(await said('nobody draws'),'designs undefined, nobody draws')
})
test('of a long report words are left out, never a part of a card',()=>{
  const card='```a2ui\n'+'{"a":"'+'y'.repeat(500)+'"}\n```'
  assert.equal(clipReport('short '+card,10_000),'short '+card)
  const out=clipReport(`${'a'.repeat(90)}\n${card}\n${'b'.repeat(90)}`,100); assert.ok(out.includes(card)); assert.ok(out.includes('a'.repeat(90))); assert.doesNotMatch(out,/b{20}/); assert.match(out,/The rest/)
  assert.doesNotMatch(clipReport(`x\n${card}`,100,50),/a2ui/)
})

test('work passed on to an open conversation has a line of its own, under his words (pia-tcij)',async t=>{
  const s=await lab(t); s.his.push(s.start(),{text:'Asked.'}); s.theirs.push({text:'In January.'}); await s.says('Roses?'); await s.shown('In January.')
  const {id}=(await s.threads())[0]
  s.his.push({tool:{name:'crew',args:{action:'reply',id,text:'How far?'}}},{text:'I asked her that too.'}); s.theirs.push({text:'By a third.'})
  await s.says('And how far?'); const v=await s.shown('By a third.')
  assert.deepEqual(s.texts(v).slice(-5),['> And how far?','I asked her that too.','<to maple: Roses in winter>','<from maple: Roses in winter>','By a third.'])
})
