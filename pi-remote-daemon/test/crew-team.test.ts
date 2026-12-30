// The owner's changes to the team (openspec assistant-team): the rules alone, what the model writes, and the whole way
// through the daemon's routes with a real host. The crew here is made up.
import assert from 'node:assert/strict'
import { appendFile, mkdir, mkdtemp, readFile, rm, stat, writeFile } from 'node:fs/promises'
import { existsSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { prepareMember, printOf, readRoster, readTeam } from '../src/crew-roster.ts'
import { registerCrew } from '../src/crew-tools.ts'
import { applied, Team, TeamMoved, TeamRefused, told } from '../src/crew-team.ts'
import { fitted, write } from '../src/crew-writer.ts'
import { studio } from './studio-harness.ts'

const TEXT='# Your work: gardens\n\nYou like short answers.\n\n- Look at the soil first.\n- Name the month.'
const MEMBERS=[{id:'maple',name:'Maple',role:'Gardens',when:'Plants and soil.'},{id:'reed',name:'Reed',role:'Boats',when:'Boats.'}]
const drawn=async(files:string,id:string)=>{ const dir=join(files,'agent-artwork',id); await mkdir(dir,{recursive:true}); await writeFile(join(dir,'a.png'),Buffer.alloc(40)); await writeFile(join(dir,'artwork.json'),JSON.stringify({sheet:'a.png',cell:{width:10,height:10},poses:{idle:{frames:[[0,0,100]],loop:true,still:0}}})) }
async function crewIn(dir:string){
  await mkdir(join(dir,'crew'),{recursive:true,mode:0o700})
  await writeFile(join(dir,'crew','crew.json'),JSON.stringify({members:MEMBERS}),{mode:0o600})
  for(const m of MEMBERS)await writeFile(join(dir,'crew',m.id+'.md'),TEXT+'\n',{mode:0o600})
}
async function bench(t:any){
  const dir=await mkdtemp(join(tmpdir(),'team-')), own={agentDir:dir,desk:dir,name:'A',needs:['computer']} as any
  t.after(()=>rm(dir,{recursive:true,force:true}))
  await crewIn(dir); await drawn(dir,'maple'); await drawn(dir,'willow')
  let n=0; const team=new Team(own,dir,()=>n++)
  return {dir,own,team,get changes(){ return n },one:(id='maple')=>team.view().members.find(m=>m.id===id)!}
}

test('words change only from the state that was read, and undo goes back step by step',async t=>{
  const b=await bench(t), first=b.one()
  assert.deepEqual([first.text,first.on,first.model,first.undo],[TEXT,true,null,false])
  b.team.reword('maple',first.base,{text:TEXT+'\n- At most fifty words.'})
  b.team.reword('maple',b.one().base,{role:'Gardens and trees'})
  assert.throws(()=>b.team.reword('maple',first.base,{role:'Other'}),TeamMoved)
  assert.deepEqual([b.one().role,b.one().text.endsWith('fifty words.'),b.one().undo],['Gardens and trees',true,true])
  assert.equal((await stat(join(b.dir,'crew','maple.md'))).mode&0o077,0)
  b.team.undo('maple'); assert.deepEqual([b.one().role,b.one().text.endsWith('fifty words.')],['Gardens',true])
  b.team.undo('maple'); assert.equal(b.one().base,first.base); assert.throws(()=>b.team.undo('maple'),TeamRefused)
  // Nothing changed, nothing kept.
  b.team.reword('maple',first.base,{role:'Gardens'}); assert.equal(b.one().undo,false)
  for(const bad of [{text:'short'},{text:TEXT+'\u200b'},{text:'x'.repeat(8001)},{when:' '},{role:'r'.repeat(61)}])assert.throws(()=>b.team.reword('maple',first.base,bad),TeamRefused)
  assert.equal(b.one().base,first.base)
})

test('off, model, suggestions and how many at once: what he is told follows, and the roster keeps its shape',async t=>{
  const b=await bench(t)
  assert.deepEqual(readTeam(b.own),{suggest:true,atOnce:4,off:[]})
  assert.equal(told(b.own,'a/b').PI_STUDIO_CREW_ROUTER,'a/b')
  const before=JSON.stringify(told(b.own,'a/b'))
  b.team.set('maple',{model:'lab/other'}); assert.equal(b.one().model,'lab/other')
  assert.equal(JSON.stringify(told(b.own,'a/b')),before,'a model is no reason to start him again')
  b.team.set('maple',{model:null}); assert.deepEqual(readRoster(b.own),MEMBERS)
  b.team.set('maple',{on:false}); assert.deepEqual(JSON.parse(told(b.own,'a/b').PI_STUDIO_CREW_ROSTER).map((m:any)=>m.id),['reed'])
  b.team.settings({suggest:false,atOnce:2}); assert.equal(told(b.own,'a/b').PI_STUDIO_CREW_ROUTER,'off')
  assert.deepEqual(readTeam(b.own),{suggest:false,atOnce:2,off:['maple']})
  b.team.set('maple',{on:true}); b.team.set('reed',{on:false}); b.team.set('maple',{on:false}); assert.deepEqual(told(b.own,'a/b'),{})
  await writeFile(join(b.dir,'crew','team.json'),'{'); assert.deepEqual(readTeam(b.own),{suggest:true,atOnce:4,off:[]})
})

test('pronouns: he until the owner says otherwise, told to him and to everybody, and the roster keeps its shape',async t=>{
  const b=await bench(t), all=()=>readRoster(b.own), said=(raw:string)=>JSON.parse(raw).map((m:any)=>[m.id,m.pronouns])
  assert.equal(b.one().pronouns,'he'); const first=printOf(b.own,all()[1],all())
  b.team.set('maple',{pronouns:'she'}); assert.equal(b.one().pronouns,'she'); assert.equal(b.one('reed').pronouns,'he'); assert.deepEqual(readRoster(b.own),MEMBERS)
  assert.deepEqual(said(told(b.own,'a/b').PI_STUDIO_CREW_ROSTER),[['maple','she'],['reed','he']])
  assert.notEqual(printOf(b.own,all()[1],all()),first,'the others hear of it with their next job')
  const words=async(i:number)=>readFile(join(prepareMember(b.own,all()[i],all()).agentDir,'AGENTS.md'),'utf8')
  assert.match(await words(0),/You are Maple \(she\/her\)/); assert.match(await words(1),/Maple \(she\/her; Gardens\)/)
  b.team.set('maple',{on:false}); assert.equal(b.one().pronouns,'she'); b.team.settings({atOnce:2}); assert.equal(b.one().pronouns,'she')
  let tool:any; registerCrew({registerTool:(x:any)=>{ tool=x },on(){}},async()=>({}),[{...MEMBERS[0],pronouns:'she'},MEMBERS[1]] as any,'off')
  assert.match(tool.description,/- maple: Maple \(she\/her\), Gardens/); assert.match(tool.description,/- reed: Reed \(he\/him\)/)
})
test('somebody new takes a free character, and one that goes leaves everything where it can be found',async t=>{
  const b=await bench(t), w={name:'Willow',role:'Trips',when:'Trips and routes.',text:TEXT}
  assert.deepEqual(b.team.view().looks.map(l=>l.id),['willow'])
  assert.equal(b.team.add('willow',w),'willow'); assert.equal(b.team.view().looks.length,0); assert.ok(b.one('willow').artwork)
  assert.throws(()=>b.team.add('willow',w),TeamRefused); assert.throws(()=>b.team.add('../x',w),TeamRefused)
  // Without a character the name gives the id, and never one that was somebody's.
  assert.equal(b.team.add(null,{...w,name:'Ünïted 9'}),'united-9'); assert.equal(b.team.add(null,{...w,name:'Reed'}),'reed-2')
  await mkdir(join(b.dir,'crew','willow')); await writeFile(join(b.dir,'crew','willow','notebook.jsonl'),'{"at":"1","fact":"Old."}\n')
  b.team.remove('willow'); assert.ok(!readRoster(b.own).some(m=>m.id==='willow')); assert.ok(existsSync(join(b.dir,'crew','willow','notebook.jsonl')))
  b.team.add('willow',{...w,role:'Other trips'}); assert.deepEqual(b.one('willow').notes,[],'not the notes of the one before')
  // One that never noted anything leaves its words, and they are nobody's to undo.
  await rm(join(b.dir,'crew','willow'),{recursive:true,force:true}); b.team.remove('willow'); b.team.add('willow',w); assert.equal(b.one('willow').undo,false)
  for(const id of ['willow','united-9','reed-2','maple'])b.team.remove(id)
  assert.throws(()=>b.team.remove('reed'),/One has to stay/)
})

test('a note is forgotten alone',async t=>{
  const b=await bench(t), file=join(b.dir,'crew','maple','notebook.jsonl')
  await mkdir(join(b.dir,'crew','maple')); await writeFile(file,'{"at":"1","fact":"Clay soil."}\n{"at":"2","fact":"North side."}\n')
  assert.deepEqual(b.one().notes.map(n=>n.fact),['North side.','Clay soil.'])
  b.team.forget('maple',{at:'1',fact:'Clay soil.'}); await appendFile(file,'{"at":"3","fact":"Two trees."}\n')
  assert.deepEqual(b.one().notes.map(n=>n.fact),['Two trees.','North side.'])
})

test('what the model writes is used only if it fits, with one more try',async()=>{
  const now={name:'Maple',role:'Gardens',when:'Plants.',text:TEXT}, edit=(...edits:object[])=>JSON.stringify({edits})
  assert.equal((fitted('```json\n'+edit({old:'- Name the month.',new:'- Name the week.'})+'\n```',now) as any).text.endsWith('Name the week.'),true)
  assert.equal((fitted(edit({old:'',new:'- Be brief.'}),now) as any).text.endsWith('month.\n- Be brief.'),true)
  assert.match(fitted(edit({old:'the',new:'x'}),now) as string,/exactly once/); assert.match(fitted(edit(),now) as string,/changes nothing/); assert.match(fitted('Sure!',now) as string,/JSON/)
  assert.deepEqual(fitted('{"cannot":"It may not book."}',now),{cannot:'It may not book.'})
  assert.equal(applied('a b a',[{old:'a',new:'c'}]),null)
  const seen:any[]=[], answers=['Sure!',edit({old:'- Name the month.',new:'- Name the week.'})]
  const made=await write({who:'maple',words:'Weeks, please'},()=>({now}),()=>({others:[],known:[]}),async(_s,m)=>{ seen.push(structuredClone(m)); return answers.shift()! },AbortSignal.timeout(1000)) as any
  assert.match(made.text,/week/); assert.match(seen[1].at(-1).text,/cannot be used: It was not one JSON object/); assert.match(seen[0][0].text,/Weeks, please/)
  await assert.rejects(write({name:'Willow',job:'Trips'},()=>null,()=>({others:[],known:[]}),async()=>'{}',AbortSignal.timeout(1000)),/no usable answer/)
})

const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
const until=async<T>(done:()=>T|Promise<T>,what='',ms=25_000)=>{ let v:any; for(const end=Date.now()+ms;Date.now()<end;await delay(60)){ v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out: '+what) }
const words=(m:any)=>typeof m.content==='string'?m.content:(m.content??[]).map((c:any)=>c.text??'').join('')
test('on the phone: say what should change, see it, agree; he is started again and hands out by the new team',async t=>{
  const l=await studio(t,{assistant:{times:TIMES,extension:`export default pi => pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))`},config:{crewRouter:'off'}} as any)
  await crewIn(l.assistantDir); await writeFile(join(l.assistantDir,'access.json'),'{}',{mode:0o600}); await drawn(join(l.root,'files'),'willow')
  process.kill(await until(()=>l.assistantPid(),'pid'),'SIGKILL')
  const writer:string[]=[], his:any[]=[]
  l.scripts((r:any)=>words(r.messages[0]).startsWith('You write the instructions')?{text:writer.shift()??'{}'}:his.shift()??{text:'done'})
  const live=()=>until(async()=>{ const v=(await l.api('agent/view')).json; return v?.link==='live'&&v.mood==='idle'&&v },'live')
  await delay(300); await live()
  const post=async(path:string,body:object)=>{ const r=await l.api('agent/team/'+path,body); assert.equal(r.status,200,JSON.stringify(r.json)); return r.json }
  const team=(await l.api('agent/team')).json, maple=team.members[0]
  assert.deepEqual([team.members.length,team.suggest,team.atOnce,team.looks.map((x:any)=>x.id),team.models.length>0],[2,true,4,['willow'],true])
  writer.push('{"edits":[{"old":"- Name the month.","new":"- Name the week."}]}')
  const w=(await post('write',{who:'maple',words:'Weeks instead of months'})).written
  assert.deepEqual(w.changes,[{where:'text',removed:['- Name the month.'],added:['- Name the week.']}])
  assert.match(await readFile(join(l.assistantDir,'crew','maple.md'),'utf8'),/month/,'nothing is saved before he agrees')
  assert.match((await post('reword',{id:'maple',base:maple.base,text:w.text})).members[0].text,/week/)
  const late=await post('reword',{id:'maple',base:maple.base,role:'X'}); assert.deepEqual([late.moved,late.members[0].role],[true,'Gardens'])
  writer.push('{"cannot":"It may not book anything."}'); assert.equal((await post('write',{who:'maple',words:'Book it all'})).refused,'It may not book anything.')
  assert.match((await post('set',{id:'maple',model:'lab/none'})).refused,/cannot be used/)
  // One goes on pause, one comes. He is started again when that has settled.
  const pid=l.assistantPid(); his.push({text:'Hello.'})
  assert.equal((await l.api('agent/send',{id:randomUUID(),text:'Good morning'})).status,200); await until(()=>l.requests.some((r:any)=>words(r.messages.at(-1)).includes('Good morning')),'said'); await live()
  await post('set',{id:'reed',on:false})
  writer.push(JSON.stringify({role:'Trips',when:'Trips and routes.',text:TEXT.replace('gardens','trips')}))
  const fresh=(await post('write',{name:'Willow',job:'Trips'})).written; assert.equal(fresh.changes,undefined)
  assert.equal((await post('add',{look:'willow',...fresh})).added,'willow')
  await until(()=>{ const p=l.assistantPids(); return p.length===1&&p[0]!==pid },'started again'); const v=await live()
  assert.ok(v.messages.some((m:any)=>m.blocks.some((b:any)=>b.text==='Hello.')),'his conversation goes on')
  assert.deepEqual(v.crew.members.map((m:any)=>[m.id,m.off===true]),[['maple',false],['reed',true],['willow',false]]); assert.equal(v.crew.team,true)
  his.push({tool:{name:'crew',args:{action:'start',who:'willow',title:'A trip',goal:'Where to?'}}},{text:'Willow has it.'})
  await l.api('agent/send',{id:randomUUID(),text:'A trip please'})
  await until(async()=>(await l.api('agent/view')).json.crew.threads.some((x:any)=>x.who==='willow'),'handed over')
  const asked=l.requests.findLast((r:any)=>words(r.messages.at(-1)).includes('A trip please')), tool=asked.tools.find((x:any)=>x.function.name==='crew').function
  assert.deepEqual(tool.parameters.properties.who.enum,['maple','willow'])
  const settled=l.assistantPid(); await delay(6000); assert.equal(l.assistantPid(),settled,'and he is left alone after that')
})
