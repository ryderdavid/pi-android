// The record and the card of the coding sessions (openspec coding-sessions-card), without processes.
import assert from 'node:assert/strict'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { CodingCard, lineOf } from '../src/coding-card.ts'
import { CodingSessions, statusOf, unfit, type CodingRecord } from '../src/coding-sessions.ts'

const MIN=60_000
function lab(t:any){
  const dir=mkdtempSync(join(tmpdir(),'coding-card-')); t.after(()=>rmSync(dir,{recursive:true,force:true}))
  let at=Date.UTC(2026,11,28,12)
  const now=()=>at, live=new Map<string,any>(), posts:string[]=[], o={holds:true,elsewhere:[] as string[]|null}
  const make=()=>new CodingSessions({} as any,dir,dir,{holds:()=>o.holds,ask:async()=>null,open:async()=>{ throw Error() },live:id=>live.get(id),elsewhere:async()=>o.elsewhere,post:async(_r,text)=>{ posts.push(text); return true }},now)
  const older=join(dir,'coding-sessions.json'), file=join(dir,'coding-work.json')
  const write=(path:string,all:object[])=>writeFileSync(path,JSON.stringify(all))
  const chat=(n:string)=>join(dir,`2026_0000000${n}.jsonl`)
  const rec=(n:string,more:object={}):any=>({id:'cs-'+n,project:'demo',title:`Task number ${n}`,problem:'p',sessionId:'sess-'+n,workspaceId:'worktree:demo:'+n,sessionFile:chat(n),branch:'b'+n,base:'x',cwd:dir,repo:dir,at,changed:at,state:'running',summary:'',tests:'',news:false,...more})
  /** A session process as the record sees it. */
  const session=(n:string,more:object={}):any=>{ const s={id:'sess-'+n,workspace:'worktree:demo:'+n,sessionFile:chat(n),running:true,closed:false,socket:undefined,attention:{hold:null,open:()=>[] as any[]},...more}; live.set(s.id,s); return s }
  const read=():CodingRecord[]=>JSON.parse(readFileSync(file,'utf8'))
  const none=()=>false
  return {dir,o,make,write,older,file,rec,session,read,live,posts,chat,none,now,pass:(ms:number)=>{ at+=ms },card:()=>new CodingCard(dir,now)}
}
const report=(owner?:object)=>({state:'needs_owner',summary:'Long words for the assistant.',tests:'9 passed',...(owner?{owner}:{})})
const TRY={name:'Quiet header',text:'The header is quieter now. It is on your phone.',needs:'try',try:'Open any chat and scroll.'}

test('three sessions change: one card, those that wait first, and it comes down only for them',async t=>{
  const l=lab(t), s=l.make(), card=l.card()
  l.write(l.file,['1','2','3'].map(n=>l.rec(n)))
  const [a,b,c]=['1','2','3'].map(n=>l.session(n))
  assert.deepEqual(card.update(s.records(),10,l.none),[])
  const first=card.message(s.records(),0,l.none)!
  assert.equal(first.seq,10.2); assert.equal((first.blocks[0] as any).sessions.length,3); assert.match((first.blocks[0] as any).text,/Task number 1: Working/)
  l.pass(MIN); assert.deepEqual(s.report(a,report(TRY)),{done:true}); a.running=false; s.settled(a,'done','x')
  const calls=card.update(s.records(),20,l.none)
  assert.deepEqual(calls.map(x=>x.row.name),['Quiet header'])
  let m=card.message(s.records(),0,l.none)!, rows=(m.blocks[0] as any).sessions
  assert.equal(m.seq,20.2); assert.deepEqual(rows.map((r:any)=>[r.id,r.status,r.waits]).slice(0,1),[['cs-1','try',true]])
  assert.equal(rows[0].try,'Open any chat and scroll.'); assert.equal(rows[0].tests,'9 passed'); assert.doesNotMatch(JSON.stringify(rows[0]),/Long words/)
  // The second one ends, the first works again: both without a sound.
  l.pass(MIN); s.report(b,{state:'finished',summary:'s',tests:'t'}); b.running=false; s.settled(b,'done','x'); a.running=true; s.began(a)
  assert.deepEqual(card.update(s.records(),30,l.none),[])
  m=card.message(s.records(),0,l.none)!; rows=(m.blocks[0] as any).sessions
  assert.equal(m.seq,20.2); assert.deepEqual(rows.map((r:any)=>r.status),['working','working','done']); assert.equal(rows.find((r:any)=>r.id==='cs-1').name,'Quiet header')
  // After a restart nothing is lost and nobody is called again; a finished one leaves after a day.
  c.running=false; s.report(c,report({name:'Third',text:'Shall it go out?',needs:'approval'})); s.settled(c,'answer','x')
  assert.equal(card.update(s.records(),40,l.none).length,1); assert.deepEqual(l.card().update(l.make().records(),50,l.none),[]); assert.equal(l.card().message(l.make().records(),0,l.none)!.seq,40.2)
  l.pass(25*60*MIN); assert.deepEqual((l.card().message(s.records(),0,l.none)!.blocks[0] as any).sessions.map((r:any)=>r.id).sort(),['cs-1','cs-3'])
  // An emptied conversation starts at another number. An archived chat is not listed.
  assert.equal(l.card().message(s.records(),1_000_000,l.none)!.seq,999_999.2)
  assert.deepEqual((l.card().message(s.records(),0,id=>id==='00000003')!.blocks[0] as any).sessions.map((r:any)=>r.id),['cs-1'])
})

test('an older daemon that takes work for dead changes nothing, however often it says so',async t=>{
  const l=lab(t), s=l.make(), card=l.card(), dead={state:'failed',summary:'Its work was cut off, says the older one.'}
  l.write(l.older,[l.rec('1')]); l.session('1')
  await s.tell(); card.update(s.records(),1,l.none)
  assert.equal(s.records()[0].state,'running')
  for(let i=0;i<20;i++){ l.pass(5000); l.write(l.older,[l.rec('1',{...dead,news:true,changed:l.now()})]); await s.tell(); assert.deepEqual(card.update(s.records(),i+2,l.none),[]) }
  assert.equal(s.records()[0].state,'running'); assert.equal(l.posts.length,0); assert.equal(card.message(s.records(),0,l.none)!.seq,1.2)
  assert.equal(JSON.parse(readFileSync(l.older,'utf8'))[0].news,false,'nobody goes on trying to tell it')
  // What it knows from a session of its own counts.
  l.live.clear(); l.o.elsewhere=['sess-1']; l.pass(5000)
  l.write(l.older,[l.rec('1',{state:'needs_owner',summary:'A question',news:true,changed:l.now()})]); await s.tell()
  assert.equal(statusOf(s.records()[0]),'answer'); assert.equal(l.posts.length,1); assert.equal(card.update(s.records(),40,l.none).length,1)
  assert.deepEqual((card.message(s.records(),0,l.none)!.blocks[0] as any).sessions[0].text,undefined,'its report is not for him')
})

test('work is kept alive in the older file, and one that does not have him tells nothing',async t=>{
  const l=lab(t), s=l.make(); l.o.holds=false
  l.write(l.file,[l.rec('1',{news:true})]); l.write(l.older,[l.rec('1')]); l.session('1')
  l.pass(MIN); await s.tell()
  assert.equal(JSON.parse(readFileSync(l.older,'utf8'))[0].changed,l.now()); assert.equal(l.read()[0].changed,l.now()); assert.equal(l.posts.length,0)
})

test('a process that is gone is a status first, and calls after ten minutes',async t=>{
  const l=lab(t), s=l.make(), card=l.card()
  l.write(l.file,[l.rec('1')]); card.update(s.records(),1,l.none)
  l.o.elsewhere=null; l.pass(2*MIN); await s.tell(); assert.equal(s.records()[0].state,'running','an older daemon cannot be asked')
  l.o.elsewhere=['sess-1']; l.pass(2*MIN); await s.tell(); assert.equal(s.records()[0].state,'running','it is there')
  l.o.elsewhere=[]; l.pass(2*MIN); await s.tell(); assert.equal(statusOf(s.records()[0]),'stopped')
  assert.deepEqual(card.update(s.records(),2,l.none),[]); assert.equal(l.posts.length,0)
  l.pass(9*MIN); await s.tell(); assert.deepEqual(card.update(s.records(),3,l.none),[])
  l.pass(2*MIN); await s.tell(); assert.equal(card.update(s.records(),4,l.none).length,1); assert.equal(l.posts.length,1)
  for(let i=0;i<5;i++){ l.pass(5*MIN); await s.tell() }
  assert.equal(l.posts.length,1); assert.deepEqual(card.update(s.records(),5,l.none),[])
})

test('a chat that was opened again is the same session; another chat in its folder is not',async t=>{
  const l=lab(t), s=l.make()
  l.write(l.file,[l.rec('1',{state:'stopped'})])
  const again=l.session('1',{id:'sess-new'}); s.began(again)
  assert.deepEqual([s.records()[0].state,s.records()[0].sessionId],['running','sess-new'])
  l.pass(5*MIN); await s.tell(); assert.equal(s.records()[0].state,'running')
  const other=l.session('9',{workspace:'worktree:demo:1'}); s.ended(other); other.running=false; s.settled(other,'failed','no'); assert.equal(s.records()[0].state,'running')
  // Taken for dead, and heard again.
  l.write(l.file,[{...s.records()[0],state:'stopped'}]); l.pass(MIN); await s.tell(); assert.equal(s.records()[0].state,'running')
  // The owner's own Stop is no news.
  again.running=false; l.pass(2*MIN); await s.tell(); assert.equal(s.records()[0].state,'stopped'); l.pass(30*MIN); await s.tell(); assert.equal(l.posts.length,0); assert.equal(s.records()[0].called,undefined)
})

test('a waiting question names its step, and his text is his',t=>{
  const l=lab(t), s=l.make(); l.write(l.file,[l.rec('1',{name:'Header'})])
  const a=l.session('1'), ask={id:'q',at:l.now(),frame:{method:'ui.confirm',params:{title:'Allow this?',message:'It replaces what is on GitHub.\n\ngit push --force\n\nThe whole command:\n\ncd x; git push --force'}}}
  a.attention.open=()=>[ask]; s.asks(a)
  const card=l.card(), [{row}]=card.update(s.records(),1,l.none)
  assert.deepEqual([row.status,row.place,row.text,row.command],['ok','approval','It replaces what is on GitHub.','git push --force']); assert.equal(lineOf(row),'Header: Needs your OK. It replaces what is on GitHub.')
  a.attention.open=()=>[]; s.asks(a); assert.equal(s.records()[0].state,'running')
  // He has it open: it waits, and does not call.
  a.socket={}; a.attention.open=()=>[{...ask,at:l.now()+1}]; s.asks(a); assert.equal(statusOf(s.records()[0]),'ok'); assert.deepEqual(card.update(s.records(),2,l.none),[])
  a.attention.open=()=>[]; s.asks(a); a.socket=undefined
  assert.match((s.report(a,report({...TRY,text:'One. Two. Three.'})) as any).error,/two sentences/); assert.match((s.report(a,report({...TRY,text:'The owner can try it.'})) as any).error,/say "you"/)
  assert.match((s.report(a,report({...TRY,board:'../x'})) as any).error,/owner\.board/)
  a.running=false; s.settled(a,'done','x'); assert.equal(s.records()[0].owner,undefined); assert.equal(s.records()[0].summary,'Long words for the assistant.')
  assert.equal(unfit({name:'Build',text:'Install build 1.4.3 on your phone? The app restarts once.'}),null)
  // A checklist of a package makes it something to try, and ends when that lets go.
  a.attention.hold={count:3,text:''}; s.held(a); assert.deepEqual(card.message(s.records(),0,l.none)!.blocks.map((b:any)=>[b.sessions[0].status,b.sessions[0].place]),[['try','checklist']])
  a.attention.hold=null; s.held(a); assert.equal(statusOf(s.records()[0]),'answer')
})

test('a place that is gone is said to be gone',async t=>{
  const l=lab(t), s=l.make(), find=async(f:string)=>f, board='design/boards/header'
  l.write(l.file,[l.rec('1',{state:'needs_owner',owner:{name:'n',text:'t',needs:'approval'},board}),l.rec('2',{cwd:join(l.dir,'gone')}),l.rec('3')])
  assert.equal(await s.place('cs-1','session',find),null,'no chat file')
  for(const n of ['1','2'])writeFileSync(l.chat(n),'')
  assert.deepEqual(await s.place('cs-1','session',find),{kind:'session',label:'Task number 1',workspaceId:'worktree:demo:1',sessionFile:l.chat('1')})
  assert.equal((await s.place('cs-1','approval',find))?.kind,'approval'); assert.equal(await s.place('cs-1','checklist',find),null); assert.equal(await s.place('cs-1','drawings',find),null)
  mkdirSync(join(l.dir,board),{recursive:true}); writeFileSync(join(l.dir,board,'board.json'),'{}'); assert.equal((await s.place('cs-1','drawings',find))?.board,board)
  for(const id of ['cs-2','cs-3','cs-9'])assert.equal(await s.place(id,'session',find),null,id)
})

test('an older daemon that confuses two chats of one folder does not give the session away',async t=>{
  const l=lab(t), s=l.make(), at=l.now()
  l.write(l.file,[l.rec('1')]); l.o.elsewhere=['sess-1','sess-2']; l.pass(5000)
  l.write(l.older,[l.rec('1',{state:'finished',summary:'What the other one did',sessionId:'sess-2',sessionFile:l.chat('2'),changed:l.now(),news:true})]); await s.tell()
  const [r]=s.records(); assert.deepEqual([r.state,r.sessionId,r.sessionFile,r.changed],['running','sess-1',l.chat('1'),at]); assert.equal(l.posts.length,0)
  assert.deepEqual(s.report(l.session('1'),report(TRY)),{done:true}); assert.match((s.report(l.session('2',{workspace:'worktree:demo:1'}),report()) as any).error,/not opened by/)
  // The same chat after its file has moved, and a record that had none yet.
  l.live.clear(); l.pass(5000); const moved=join(l.dir,'archive',`2026_00000001.jsonl`)
  l.write(l.older,[l.rec('1',{state:'finished',summary:'Its own',sessionFile:moved,changed:l.now()})]); await s.tell(); assert.deepEqual([s.records()[0].state,s.records()[0].sessionFile],['finished',moved])
  l.write(l.file,[l.rec('3',{sessionFile:undefined})]); l.pass(5000); l.write(l.older,[l.rec('3',{state:'finished',summary:'x',changed:l.now()})]); await s.tell()
  assert.equal(s.records().find(x=>x.id==='cs-3')!.sessionFile,l.chat('3'))
})
