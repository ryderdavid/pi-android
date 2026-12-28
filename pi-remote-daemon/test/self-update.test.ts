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
