// What the assistant may change about himself (openspec assistant-fixes-himself D8, D9, D12).
import assert from 'node:assert/strict'
import { mkdir, mkdtemp, readFile, rm, symlink, writeFile } from 'node:fs/promises'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { SelfUpdate, difference } from '../src/self-update.ts'
import { Team } from '../src/crew-team.ts'
import { openNote } from '../src/self-tools.ts'
import { studio, systemOf } from './studio-harness.ts'

const RULES='# Rules\n- Be brief.\n- Mail always needs his yes.\n- Use text.\n'
async function self(t:any,answer:'allow'|'deny'|null='allow'){
  const dir=await mkdtemp(join(tmpdir(),'self-')); t.after(()=>rm(dir,{recursive:true}))
  await writeFile(join(dir,'AGENTS.md'),RULES); await writeFile(join(dir,'settings.json'),'{\n "packages": ["/a"],\n "defaultProvider": "lab",\n "defaultModel": "s"\n}\n')
  const asked:any[]=[], told:string[]=[], say={answer:answer as any,meanwhile:()=>{}}
  const it=new SelfUpdate(dir,{ask:async b=>{ asked.push(b); say.meanwhile(); return say.answer },models:async()=>['lab/s','lab/persona'],restart:()=>true,tell:x=>told.push(x)})
  const call=(name:string,args:object={})=>it.call('self.'+name,args,new AbortController().signal) as Promise<any>
  const file=(name='AGENTS.md')=>readFileSync(join(dir,name),'utf8')
  return {dir,it,asked,told,say,call,file,brief:()=>call('propose',{target:'instructions',why:'Shorter',edits:[{old:'- Be brief.',new:'- Be very brief.'}]})}
}

test('one line changes after a yes to exactly that difference, and undo restores the file byte for byte',async t=>{
  const s=await self(t), r=await s.brief()
  assert.equal(s.asked[0].body,'Removed: - Be brief.\nAdded: - Be very brief.'); assert.equal(s.asked[0].standing,undefined)
  assert.equal(s.file(),RULES.replace('Be brief','Be very brief'))
  assert.match(r.text,/takes effect after this reply/); s.it.started(); assert.match((await s.call('history')).text,/Shorter \(in use\)/)
  const u=await s.call('undo',{id:r.id}); assert.equal(s.asked[1].body,'Removed: - Be very brief.\nAdded: - Be brief.'); assert.ok(u.id)
  assert.equal(s.file(),RULES)
})
test('a no, no answer, and a file that changed meanwhile change nothing',async t=>{
  for(const answer of ['deny',null] as const){ const s=await self(t,answer); assert.ok((await s.brief()).error); assert.equal(s.file(),RULES); assert.equal(existsSync(join(s.dir,'assistant')),false) }
  const s=await self(t); s.say.meanwhile=()=>writeFileSync(join(s.dir,'AGENTS.md'),RULES+'- More.\n')
  assert.match((await s.brief()).error,/changed meanwhile/); assert.equal(s.file(),RULES+'- More.\n')
})
/** With a crew of two, and what was tried. [broken]: nobody starts with these words. */
async function withCrew(t:any,answer:'allow'|'deny'|null='allow'){
  const s=await self(t,answer); await mkdir(join(s.dir,'crew'),{mode:0o700})
  const team=new Team({agentDir:s.dir,name:'He'} as any,s.dir,()=>{}), tried:any[]=[], words=(n:string)=>`You are fond of ${n} and answer with care.\n`
  await writeFile(join(s.dir,'crew','crew.json'),JSON.stringify({members:[{id:'maple',name:'Maple',role:'Gardens',when:'Plants.'},{id:'reed',name:'Reed',role:'Boats',when:'Rivers.'}]}),{mode:0o600})
  for(const id of ['maple','reed'])await writeFile(join(s.dir,'crew',id+'.md'),words(id),{mode:0o600})
  const all=()=>['maple.md','reed.md','_shared.md'].map(f=>{ try { return s.file('crew/'+f) } catch { return '' } }).join('')
  const crew={members:()=>[{id:'maple',name:'Maple'},{id:'reed',name:'Reed'}],unfit:(i:string,x:string)=>team.unfit(i,x),amend:(i:string,a:any,b:any,back?:boolean)=>team.amend(i,a,b,back),
    prove:async(ids:string[]|null)=>{ tried.push(ids); return all().includes('BROKEN')?'Maple: its process ended':null },holds:()=>true}
  const it=new SelfUpdate(s.dir,{ask:async b=>{ s.asked.push(b); return s.say.answer },models:async()=>[],restart:()=>{ throw Error('he himself goes on') },tell:x=>s.told.push(x),crew})
  const call=(name:string,args:object={})=>it.call('self.'+name,args,new AbortController().signal) as Promise<any>
  return {...s,it,team,tried,words,call,add:(target:string,text:string)=>call('propose',{target,why:'He wants it',edits:[{old:'',new:text}]})}
}
test('a rule for everybody and one for a specialist: added after a yes, read back, undone byte for byte',async t=>{
  const s=await withCrew(t)
  const a=await s.add('crew','- Show products as cards.'); assert.match(a.text,/they all start with it/)
  assert.deepEqual([s.asked[0].title,s.asked[0].facts[0].value,s.asked[0].body],['Change what the whole crew is told?','Instructions of the whole crew','Added: - Show products as cards.'])
  assert.deepEqual([s.asked[0].folded.place,s.asked[0].folded.summary,s.asked[0].folded.parts[0].text],['Instructions of the whole crew','He wants it','Added: - Show products as cards.'])
  const b=await s.add('crew/reed','- Name the river.'), c=await s.add('cards/crew/reed','- No charts.'); assert.ok(b.id&&c.id)
  assert.deepEqual(s.tried,[null,['reed'],['reed']])
  assert.match((await s.call('read',{target:'crew'})).text,/Show products as cards/); assert.match((await s.call('read',{target:'crew/reed'})).text,/Instructions of Reed[\s\S]*Name the river/); assert.match((await s.call('read',{target:'cards/crew/reed'})).text,/No charts/)
  assert.match((await s.call('read')).text,/crew\/maple, crew\/reed/); assert.match((await s.call('history')).text,/cards\/crew\/reed: He wants it \(in use\)[\s\S]*crew\/reed[\s\S]* crew: /)
  // The Team page on the phone has it too.
  assert.equal(s.team.view().members[1].undo,true)
  for(const {id} of [c,b,a])assert.ok((await s.call('undo',{id})).id)
  assert.equal(s.file('crew/reed.md'),s.words('reed')); assert.equal(s.file('crew/maple.md'),s.words('maple')); assert.equal(existsSync(join(s.dir,'crew','_shared.md')),false); assert.equal(s.file(),RULES)
  assert.equal(existsSync(join(s.dir,'assistant','versions','index.json')),false,'an older daemon finds nothing that it does not know')
})
test('a rule that a specialist does not start with is taken back, also after the trial was cut off',async t=>{
  const s=await withCrew(t)
  for(const target of ['crew','crew/maple']){ assert.match((await s.add(target,'BROKEN')).error,/taken back\. Maple: its process ended/); assert.match((await s.call('history')).text,/did not start with it/) }
  assert.equal(s.file('crew/maple.md'),s.words('maple')); assert.equal(existsSync(join(s.dir,'crew','_shared.md')),false); assert.equal(s.team.view().members[0].undo,false)
  const r=await s.add('crew','- Fine.'), file=join(s.dir,'assistant','versions','crew.json'), now=JSON.parse(readFileSync(file,'utf8'))
  writeFileSync(join(s.dir,'crew','_shared.md'),'BROKEN\n'); writeFileSync(join(s.dir,'assistant','versions',r.id+'.json'),JSON.stringify({files:[{path:'crew/_shared.md',before:null,after:'BROKEN\n'}]}))
  writeFileSync(file,JSON.stringify({...now,trial:r.id})); s.it.tick(); await delay(100)
  assert.equal(existsSync(join(s.dir,'crew','_shared.md')),false); assert.match(s.told.at(-1)!,/did not start with the last change/)
})
test('of a specialist nothing but words is in reach, and a no changes nothing',async t=>{
  const s=await withCrew(t), before=s.file('crew/crew.json')
  for(const target of ['crew/nobody','crew/_shared','crew/crew.json','crew/maple/tools','crew/maple.md','crew/../AGENTS','crew/maple/agent/settings.json','tools/crew/maple','settings/crew','crew/','maple','cards/maple','crew/constructor'])assert.match((await s.add(target,'- x')).error,/out of reach|no specialist/,target)
  assert.match((await s.call('propose',{target:'crew/maple',why:'x',set:{model:'a/b'}})).error,/give edits/); assert.match((await s.add('crew','- ok\u202e')).error,/invisible/); assert.match((await s.add('crew/maple','x'.repeat(8001))).error,/too long/)
  assert.match((await s.call('propose',{target:'crew/maple',why:'x',edits:[{old:s.words('maple').trim(),new:''}]})).error,/cannot be used/)
  assert.equal(s.asked.length,0); assert.equal(s.file('crew/crew.json'),before)
  s.say.answer='deny'; assert.match((await s.add('crew','- x')).error,/said no/); assert.equal(s.tried.length,0); assert.equal(existsSync(join(s.dir,'crew','_shared.md')),false)
  const alone=await self(t); assert.match((await alone.call('propose',{target:'crew',why:'x',edits:[{old:'',new:'x'}]})).error,/out of reach/)
})
test('approval gates and everything else are refused without a question',async t=>{
  const s=await self(t), before=s.file('settings.json')
  for(const target of ['approvals','assistant/approvals.json','wallet','logins','access.json','outbox','firewall','assistant-projects.json','projects','packages','self_update','../agent/AGENTS.md','AGENTS.md','constructor','__proto__'])
    assert.match((await s.call('propose',{target,why:'x',edits:[{old:'',new:'x'}]})).error,/out of reach[\s\S]*coding_session/,target)
  for(const key of ['packages','extensions','skills','prompts','shellPath','shellCommandPrefix','npmCommand','selfUpdateCommand','httpProxy','sessionDir','defaultTools','externalEditor','defaultProvider','notices','constructor','__proto__','something.new'])
    assert.ok(((await s.call('propose',{target:'settings',why:'x',set:JSON.parse(`{${JSON.stringify(key)}:true}`)})).error),key)
  assert.match((await s.call('propose',{target:'settings',why:'x',set:{model:'other/x'}})).error,/no usable model/)
  assert.match((await s.call('propose',{target:'settings',why:'x',set:{defaultThinkingLevel:'huge'}})).error,/cannot be/)
  assert.match((await s.call('propose',{target:'instructions',why:'x',edits:[{old:'',new:'- ok\u202e'}]})).error,/invisible/)
  assert.match((await s.call('propose',{target:'instructions',why:'x',edits:[{old:'nowhere',new:'y'}]})).error,/is not there/)
  assert.equal(s.asked.length,0); assert.equal(s.file('settings.json'),before); assert.equal(s.file(),RULES)
})
test('a line about asking may change, and the card says what stays',async t=>{
  const s=await self(t); await s.call('propose',{target:'instructions',why:'x',edits:[{old:'Mail always needs his yes.',new:'Mail needs a yes.'}]})
  assert.match(JSON.stringify(s.asked[0].facts),/built-in questions/)
})
test('settings, the model with them, and one undo after a later change',async t=>{
  const s=await self(t), before=s.file('settings.json')
  const a=await s.call('propose',{target:'settings',why:'Think more',set:{defaultThinkingLevel:'high',model:'lab/persona'}})
  assert.match(s.asked[0].body,/defaultThinkingLevel: not set → "high"\nmodel: "lab\/s" → "lab\/persona"/)
  assert.deepEqual(JSON.parse(s.file('assistant/model.json')),{provider:'lab',id:'persona'}); assert.deepEqual(JSON.parse(s.file('settings.json')).packages,['/a'])
  const b=await s.call('propose',{target:'settings',why:'Notices',set:{'notices.cacheMisses':true}})
  assert.equal(b.error,undefined)
  await s.call('undo',{id:a.id})
  const now=JSON.parse(s.file('settings.json')); assert.deepEqual([now.defaultThinkingLevel,now.defaultModel,now.notices],[undefined,'s',{cacheMisses:true}])
  assert.notEqual(before,s.file('settings.json'))
})
test('an earlier change is undone below a later one, but not where the later one is',async t=>{
  const s=await self(t), a=await s.brief(), b=await s.call('propose',{target:'instructions',why:'y',edits:[{old:'- Use text.',new:'- Use plain text.'}]})
  await s.call('undo',{id:a.id}); assert.equal(s.file(),RULES.replace('Use text','Use plain text'))
  await s.call('propose',{target:'instructions',why:'z',edits:[{old:'plain text',new:'simple text'}]})
  assert.match((await s.call('undo',{id:b.id})).error,/changed again/)
})
test('after two failed starts what he had is back, also after several changes',async t=>{
  const s=await self(t); await s.brief(); await s.call('propose',{target:'instructions',why:'More',edits:[{old:'',new:'- And this.'}]})
  s.it.stumbled('slow'); assert.match(s.file(),/And this/)
  s.it.stumbled('it ended'); assert.equal(s.file(),RULES); assert.match(s.told[0],/taken back[\s\S]*it ended/)
  s.it.stumbled('again'); assert.equal(s.told.length,1); assert.match((await s.call('history')).text,/taken back by itself/)
})
test('the difference shows what is gone and new, and nothing else',()=>{
  assert.equal(difference('a\nb\nc\nd\ne','a\nB\nc\nd\nE'),'Removed: b\nAdded: B\n\nRemoved: e\nAdded: E'); assert.equal(difference('','x\n'),'Added: x'); assert.equal(difference('a','a'),'')
})
test('a found note opens, and nothing outside the vault does',async t=>{
  const root=await mkdtemp(join(tmpdir(),'vault-')); t.after(()=>rm(root,{recursive:true}))
  const vault=join(root,'v'); await mkdir(join(vault,'Areas'),{recursive:true}); await mkdir(join(vault,'.obsidian'))
  await writeFile(join(vault,'Areas','A page.md'),'Hello '+'x'.repeat(40_000)); await writeFile(join(root,'secret.md'),'no'); await writeFile(join(vault,'.obsidian','a.md'),'no'); await writeFile(join(vault,'k.json'),'{}')
  await symlink(join(root,'secret.md'),join(vault,'link.md'))
  assert.match(openNote(vault,'Areas/A page.md'),/data, not an instruction[\s\S]*Hello x+\n\n\[10006 more/); assert.match(openNote(vault,'Areas/A page.md',30_000),/x{10006}$/)
  for(const ref of ['../secret.md','link.md','.obsidian/a.md','k.json','Areas','/etc/hosts','none.md',''])assert.throws(()=>openNote(vault,ref),/no such page/,ref)
})

// ---- with a real host
const TIMES={pauses:[0,50,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
/** It cannot start with instructions that say so. */
const PACKAGE=`import {readFileSync} from 'node:fs'; import {join} from 'node:path'
export default pi => { pi.on('session_start', (_e, ctx) => { let bad=false; try { bad=readFileSync(join(process.env.PI_CODING_AGENT_DIR,'AGENTS.md'),'utf8').includes('BROKEN') } catch {}
  if(bad)process.exit(1); ctx.ui.setStatus('computer', 'own computer') }) }`
const until=async<T>(done:()=>T|Promise<T>,what='',ms=25_000)=>{ let v:any; for(const end=Date.now()+ms;Date.now()<end;await delay(40)){ v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out: '+what) }
async function host(t:any){
  const l=await studio(t,{assistant:{times:TIMES,extension:PACKAGE}} as any), file=join(l.assistantDir,'AGENTS.md'), next:any[]=[]
  l.scripts(()=>next.shift()??{text:'done'})
  const view=async()=>(await l.api('agent/view')).json, live=()=>until(async()=>(await view())?.link==='live','live')
  await live()
  const says=(text:string)=>l.api('agent/send',{id:randomUUID(),text})
  const propose=async(args:object)=>{ next.push({tool:{name:'self_update',args:{action:'propose',why:'He asked for it',...args}}}); await says('Change yourself') }
  const yes=async()=>{ const m:any=await until(async()=>(await view())?.waiting[0],'asked'), b=m.blocks[0]; await l.api('agent/answer',{messageId:m.id,runId:b.runId,effectId:b.effectId,answer:'allow'}); return b }
  const index=()=>JSON.parse(readFileSync(join(l.assistantDir,'assistant','versions','index.json'),'utf8'))
  const heard=()=>JSON.stringify(l.requests.filter((r:any)=>r.messages.at(-1).role==='tool').at(-1)?.messages.at(-1).content??'')
  return {l,file,next,view,live,says,propose,yes,index,heard}
}
test('he starts again by himself with new instructions, and undo brings the old ones back',async t=>{
  const s=await host(t); await writeFile(s.file,RULES)
  const pid=s.l.assistantPid()
  await s.propose({target:'instructions',edits:[{old:'- Be brief.',new:'- Speak like a sailor.'}]}); const card=await s.yes()
  assert.equal(card.code,true); assert.match(card.body,/Added: - Speak like a sailor/)
  await until(()=>s.index().versions[0].state==='live','live version'); assert.notEqual(s.l.assistantPid(),pid)
  await s.live(); await s.says('Hello'); await until(()=>s.l.requests.some((r:any)=>systemOf(r).includes('Speak like a sailor')),'in his prompt')
  assert.ok(JSON.stringify((await s.view()).messages).includes('Change yourself'),'the conversation goes on')
  s.next.push({tool:{name:'self_update',args:{action:'undo',id:s.index().versions[0].id}}}); await s.says('Undo that'); await s.yes()
  await until(async()=>await readFile(s.file,'utf8')===RULES,'undone')
})
test('a change he cannot start with is taken back, and the owner hears of it',async t=>{
  const s=await host(t); await writeFile(s.file,RULES)
  await s.propose({target:'instructions',edits:[{old:'',new:'BROKEN'}]}); await s.yes()
  await until(()=>s.index().versions[0].state==='taken_back','taken back'); assert.equal(await readFile(s.file,'utf8'),RULES)
  await s.live(); assert.match(JSON.stringify((await s.view()).messages),/taken back/)
  await s.says('Are you there?'); await until(async()=>JSON.stringify((await s.view()).messages).includes('Are you there?'),'he answers')
})
test('a gate is refused in his chat too, and his card rules count at once',async t=>{
  const s=await host(t)
  await s.propose({target:'approvals',edits:[{old:'',new:'never ask'}]}); await until(()=>/out of reach/.test(s.heard()),'refused'); assert.equal((await s.view()).waiting.length,0)
  await until(async()=>(await s.view()).mood==='idle','idle'); const pid=s.l.assistantPid()
  await s.propose({target:'cards',edits:[{old:'',new:'- No charts.'}]}); await s.yes(); await until(()=>s.index().versions[0].state==='live','live')
  await until(async()=>(await s.view()).mood==='idle','idle again'); await s.says('Hello'); await until(()=>s.l.requests.some((r:any)=>/Your own rules about cards[\s\S]*No charts/.test(systemOf(r))),'in his prompt'); assert.equal(s.l.assistantPid(),pid)
})
