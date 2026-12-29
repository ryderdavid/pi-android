// The records of the coding sessions and what Coding shows of them (openspec coding-updates-in-coding), without processes.
import assert from 'node:assert/strict'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { codingRows, entryOf } from '../src/coding-card.ts'
import { CodingSessions, statusOf, unfit, type CodingRecord } from '../src/coding-sessions.ts'

const MIN=60_000
function lab(t:any){
  const dir=mkdtempSync(join(tmpdir(),'coding-card-')); t.after(()=>rmSync(dir,{recursive:true,force:true}))
  let at=Date.UTC(2026,11,28,12)
  const now=()=>at, live=new Map<string,any>(), calls:{id:string,at:number,text:string}[]=[], o={holds:true,elsewhere:[] as string[]|null,hears:true}, heard:string[]=[]
  const make=()=>new CodingSessions({} as any,dir,dir,{holds:()=>o.holds,ask:async()=>null,open:async()=>{ throw Error() },live:id=>live.get(id),bring:async()=>{},hear:async(r,text,answer)=>{ if(o.hears)heard.push(`${r.id} ${answer?'?':'.'} ${text}`); return o.hears },elsewhere:async()=>o.elsewhere,call:(r,at)=>{ calls.push({id:r.id,at,text:entryOf(r).text}) }},now)
  const older=join(dir,'coding-sessions.json'), file=join(dir,'coding-work.json')
  const write=(path:string,all:object[])=>writeFileSync(path,JSON.stringify(all))
  const chat=(n:string)=>join(dir,`2026_0000000${n}.jsonl`)
  const rec=(n:string,more:object={}):any=>({id:'cs-'+n,project:'demo',title:`Task number ${n}`,problem:'p',sessionId:'sess-'+n,workspaceId:'worktree:demo:'+n,sessionFile:chat(n),branch:'b'+n,base:'x',cwd:dir,repo:dir,at,changed:at,state:'running',summary:'',tests:'',news:false,...more})
  /** A session process as the record sees it. */
  const session=(n:string,more:object={}):any=>{ const s={id:'sess-'+n,workspace:'worktree:demo:'+n,sessionFile:chat(n),running:true,closed:false,socket:undefined,attention:{hold:null,open:()=>[] as any[]},...more}; live.set(s.id,s); return s }
  const read=():CodingRecord[]=>JSON.parse(readFileSync(file,'utf8'))
  const none=()=>false, rows=(gone:(chat:string)=>boolean=none)=>codingRows(make().records(),gone,at)
  return {dir,o,heard,make,write,older,file,rec,session,read,live,calls,chat,rows,now,pass:(ms:number)=>{ at+=ms }}
}
const report=(owner?:object)=>({state:'needs_owner',summary:'Long words for the assistant.',tests:'9 passed',...(owner?{owner}:{})})
const TRY={name:'Quiet header',text:'The header is quieter now. It is on your phone.',needs:'try',try:'Open any chat and scroll.'}

test('three sessions change: those that wait come first, and only those are not quiet',async t=>{
  const l=lab(t), s=l.make()
  l.write(l.file,['1','2','3'].map(n=>l.rec(n)))
  const [a,b,c]=['1','2','3'].map(n=>l.session(n))
  assert.deepEqual(l.rows().map(r=>r.status),['working','working','working']); assert.equal(l.rows().find(r=>r.id==='cs-1')!.chat,'00000001')
  l.pass(MIN); assert.deepEqual(s.report(a,report(TRY)),{done:true}); a.running=false; const tried=s.settled(a,'done','x')!
  assert.deepEqual(entryOf(tried),{kind:'answer',name:'Quiet header',text:'Ready to try. The header is quieter now. It is on your phone.'})
  let rows=l.rows()
  assert.deepEqual([rows[0].id,rows[0].status,rows[0].waits,rows[0].try,rows[0].tests],['cs-1','try',true,'Open any chat and scroll.','9 passed']); assert.doesNotMatch(JSON.stringify(rows[0]),/Long words/)
  // The second one ends, the first works again: nothing for him to do.
  l.pass(MIN); s.report(b,{state:'finished',summary:'s',tests:'t'}); b.running=false; const ended=entryOf(s.settled(b,'done','x')!); a.running=true; s.began(a)
  assert.deepEqual([ended.kind,ended.quiet,ended.text],['done',true,'Done.'])
  rows=l.rows(); assert.deepEqual(rows.map(r=>r.status),['working','working','done']); assert.equal(rows.find(r=>r.id==='cs-1')!.name,'Quiet header')
  c.running=false; s.report(c,{...report({name:'Third',text:'It cannot be built here.'}),state:'failed'}); assert.deepEqual([entryOf(s.settled(c,'answer','x')!).kind,entryOf(s.records()[2]).quiet],['failed',undefined])
  // A finished one leaves after a day, one that waits does not. An archived chat is not listed.
  l.pass(25*60*MIN); assert.deepEqual(l.rows().map(r=>r.id).sort(),['cs-1','cs-3']); assert.deepEqual(l.rows(id=>id==='00000003').map(r=>r.id),['cs-1'])
  await s.tend(); assert.deepEqual(l.calls,[],'the chats spoke for themselves')
})

test('the latest report stays while new work goes on',t=>{
  const l=lab(t), s=l.make(); l.write(l.file,[l.rec('1')]); const a=l.session('1')
  s.report(a,report(TRY)); a.running=false; const at=l.now(); s.settled(a,'done','x'); a.running=true; l.pass(MIN); s.began(a)
  let [r]=s.records(); assert.equal(r.state,'running'); assert.deepEqual([r.last!.state,r.last!.summary,r.last!.tests,r.last!.owner!.name,r.last!.at],['needs_owner','Long words for the assistant.','9 passed','Quiet header',at])
  s.settled(Object.assign(a,{running:false}),'failed','No connection'); [r]=s.records(); assert.deepEqual([r.state,r.summary,r.last!.at],['stopped','No connection',at]); assert.equal(entryOf(r).quiet,true,'ten minutes to go on by itself')
})

test('what an older daemon wants to call for is called for once, and nothing that is long past',async t=>{
  const l=lab(t), s=l.make(), waiting={state:'needs_owner',owner:{name:'n',text:'Shall it go out?',needs:'approval'}}
  const old=l.now()-60*MIN
  l.write(l.file,[l.rec('1',{...waiting,called:l.now(),news:true}),l.rec('2',{...waiting,called:old}),l.rec('3',{called:l.now()})]); l.o.elsewhere=['sess-3']
  for(let i=0;i<3;i++){ await s.tend(); l.pass(5000) }
  assert.deepEqual(l.calls.map(c=>[c.id,c.text]),[['cs-1','Needs your OK. Shall it go out?']]); assert.ok(l.read().every(r=>r.called===undefined))
})

test('an older daemon that takes work for dead changes nothing, however often it says so',async t=>{
  const l=lab(t), s=l.make(), dead={state:'failed',summary:'Its work was cut off, says the older one.'}
  l.write(l.older,[l.rec('1')]); l.session('1')
  await s.tend(); const was=JSON.stringify(l.rows())
  for(let i=0;i<20;i++){ l.pass(5000); l.write(l.older,[l.rec('1',{...dead,news:true,changed:l.now()})]); await s.tend(); assert.equal(JSON.stringify(l.rows()),was) }
  assert.equal(l.calls.length,0); assert.equal(JSON.parse(readFileSync(l.older,'utf8'))[0].news,false,'nobody goes on trying to tell it')
  // What it knows from a session of its own counts.
  l.live.clear(); l.o.elsewhere=['sess-1']; l.pass(5000)
  l.write(l.older,[l.rec('1',{state:'needs_owner',summary:'A question',news:true,changed:l.now()})]); await s.tend()
  assert.equal(statusOf(s.records()[0]),'answer'); assert.equal(l.calls.length,1); assert.equal(l.rows()[0].text,undefined,'its report is not for him')
})

test('work is kept alive in the older file, and one that does not have him calls nobody',async t=>{
  const l=lab(t), s=l.make(); l.o.holds=false
  l.write(l.file,[l.rec('1',{called:l.now()})]); l.write(l.older,[l.rec('1')]); l.session('1')
  l.pass(MIN); await s.tend()
  assert.equal(JSON.parse(readFileSync(l.older,'utf8'))[0].changed,l.now()); assert.equal(l.read()[0].changed,l.now()); assert.equal(l.calls.length,0)
})

test('a process that is gone is a status first, and calls after ten minutes',async t=>{
  const l=lab(t), s=l.make()
  l.write(l.file,[l.rec('1')])
  l.o.elsewhere=null; l.pass(2*MIN); await s.tend(); assert.equal(s.records()[0].state,'running','an older daemon cannot be asked')
  l.o.elsewhere=['sess-1']; l.pass(2*MIN); await s.tend(); assert.equal(s.records()[0].state,'running','it is there')
  l.o.elsewhere=[]; l.pass(2*MIN); await s.tend(); assert.equal(statusOf(s.records()[0]),'stopped')
  assert.equal(entryOf(s.records()[0]).quiet,true); assert.equal(l.calls.length,0)
  l.pass(9*MIN); await s.tend(); assert.equal(l.calls.length,0)
  l.pass(2*MIN); await s.tend(); assert.equal(l.calls.length,1); assert.equal(entryOf(s.records()[0]).kind,'failed')
  for(let i=0;i<5;i++){ l.pass(5*MIN); await s.tend() }
  assert.equal(l.calls.length,1); assert.equal(l.rows()[0].waits,true)
})

test('a chat that was opened again is the same session; another chat in its folder is not',async t=>{
  const l=lab(t), s=l.make()
  l.write(l.file,[l.rec('1',{state:'stopped'})])
  const again=l.session('1',{id:'sess-new'}); s.began(again)
  assert.deepEqual([s.records()[0].state,s.records()[0].sessionId],['running','sess-new'])
  l.pass(5*MIN); await s.tend(); assert.equal(s.records()[0].state,'running')
  const other=l.session('9',{workspace:'worktree:demo:1'}); s.ended(other); other.running=false; s.settled(other,'failed','no'); assert.equal(s.records()[0].state,'running')
  // Taken for dead, and heard again.
  l.write(l.file,[{...s.records()[0],state:'stopped'}]); l.pass(MIN); await s.tend(); assert.equal(s.records()[0].state,'running')
  // The owner's own Stop is no news.
  again.running=false; l.pass(2*MIN); await s.tend(); assert.equal(s.records()[0].state,'stopped'); l.pass(30*MIN); await s.tend(); assert.equal(l.calls.length,0); assert.equal(s.records()[0].called,undefined)
})

test('a waiting question names its step, and his text is his',t=>{
  const l=lab(t), s=l.make(); l.write(l.file,[l.rec('1',{name:'Header'})])
  const a=l.session('1'), ask={id:'q',at:l.now(),frame:{method:'ui.confirm',params:{title:'Allow this?',message:'It replaces what is on GitHub.\n\ngit push --force\n\nThe whole command:\n\ncd x; git push --force'}}}
  a.attention.open=()=>[ask]; s.asks(a)
  const [row]=l.rows()
  assert.deepEqual([row.status,row.place,row.text,row.command],['ok','approval','It replaces what is on GitHub.','git push --force']); assert.deepEqual(entryOf(s.records()[0]),{kind:'answer',name:'Header',text:'Needs your OK. It replaces what is on GitHub. git push --force'})
  a.attention.open=()=>[]; s.asks(a); assert.equal(s.records()[0].state,'running')
  // He has it open: it waits all the same.
  a.socket={}; a.attention.open=()=>[{...ask,at:l.now()+1}]; s.asks(a); assert.equal(statusOf(s.records()[0]),'ok')
  a.attention.open=()=>[]; s.asks(a); a.socket=undefined
  assert.match((s.report(a,report({...TRY,text:'One. Two. Three.'})) as any).error,/two sentences/); assert.match((s.report(a,report({...TRY,text:'The owner can try it.'})) as any).error,/say "you"/)
  assert.match((s.report(a,report({...TRY,board:'../x'})) as any).error,/owner\.board/)
  a.running=false; s.settled(a,'done','x'); assert.equal(s.records()[0].owner,undefined); assert.equal(s.records()[0].summary,'Long words for the assistant.')
  assert.equal(unfit({name:'Build',text:'Install build 1.4.3 on your phone? The app restarts once.'}),null)
  // A checklist of a package makes it something to try, and ends when that lets go.
  a.attention.hold={count:3,text:''}; s.held(a); assert.deepEqual(l.rows().map(b=>[b.status,b.place]),[['try','checklist']])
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
  l.write(l.older,[l.rec('1',{state:'finished',summary:'What the other one did',sessionId:'sess-2',sessionFile:l.chat('2'),changed:l.now(),news:true})]); await s.tend()
  const [r]=s.records(); assert.deepEqual([r.state,r.sessionId,r.sessionFile,r.changed],['running','sess-1',l.chat('1'),at]); assert.equal(l.calls.length,0)
  assert.deepEqual(s.report(l.session('1'),report(TRY)),{done:true}); assert.match((s.report(l.session('2',{workspace:'worktree:demo:1'}),report()) as any).error,/not opened by/)
  // The same chat after its file has moved, and a record that had none yet.
  l.live.clear(); l.pass(5000); const moved=join(l.dir,'archive',`2026_00000001.jsonl`)
  l.write(l.older,[l.rec('1',{state:'finished',summary:'Its own',sessionFile:moved,changed:l.now()})]); await s.tend(); assert.deepEqual([s.records()[0].state,s.records()[0].sessionFile],['finished',moved])
  l.write(l.file,[l.rec('3',{sessionFile:undefined})]); l.pass(5000); l.write(l.older,[l.rec('3',{state:'finished',summary:'x',changed:l.now()})]); await s.tend()
  assert.equal(s.records().find(x=>x.id==='cs-3')!.sessionFile,l.chat('3'))
})

test('a reply that cannot be delivered waits on the disk, and goes on after a restart',async t=>{
  const l=await lab(t), sent:string[]=[]
  l.write(l.file,[l.rec('1',{state:'needs_owner'})]); l.o.elsewhere=['sess-1']
  const reply=(s:any,text:string)=>s.call('coding.reply',{id:'cs-1',text},new AbortController().signal)
  assert.match((await reply(l.make(),'one')).text,/^Kept for/); assert.match((await reply(l.make(),'two')).text,/^Kept for/)
  const s=l.make(); await s.tend(); assert.equal(s.records()[0].mail?.length,2,'still there')
  l.live.set('sess-1',{id:'sess-1',running:false,request:async(_:string,a:any)=>{ if(sent.length===1&&!l.o.holds)throw Error('gone'); sent.push(a.message.split('\n').at(-1)) }})
  l.o.holds=false; await s.tend(); assert.deepEqual(sent,[],'only the daemon with the assistant delivers')
  l.o.holds=true; await s.tend(); assert.deepEqual(sent,['one','two']); assert.equal(s.records()[0].mail?.length??0,0)
  await s.tend(); assert.equal(sent.length,2,'once')
})

test('a session asks the assistant: it counts as working while it waits, the answer goes to it, and without one it goes on alone',async t=>{
  const l=lab(t), s=l.make(), got:string[]=[], a=l.session('1',{request:async(_:string,x:any)=>{ got.push(x.message); a.running=true }})
  l.write(l.file,[l.rec('1')])
  const ask=(text:string,needs_answer=true):any=>s.tell(a,{text,needs_answer}), end=()=>{ a.running=false; return s.settled(a,'answer','What did he see?')! }
  assert.match(ask('What did he see?').text,/end your turn/); l.o.hears=false; await s.tend(); assert.deepEqual(l.heard,[],'he is at work')
  l.o.hears=true; await s.tend(); await s.tend(); assert.deepEqual(l.heard,['cs-1 ? What did he see?'],'once')
  const r=end(); assert.equal(statusOf(r),'working'); assert.equal(entryOf(r).quiet,true)
  l.pass(5*MIN); await s.tend(); assert.equal(statusOf(s.records()[0]),'working','still waiting')
  await s.call('coding.reply',{id:'cs-1',text:'A blank page'},new AbortController().signal)
  assert.match(got[0],/^The owner's assistant adds:\n\nA blank page$/); assert.equal(s.records()[0].awaits,undefined); assert.equal(l.rows()[0].said,2)
  a.running=false; assert.equal(statusOf(s.settled(a,'done','x')!),'done')
  ask('And then?'); await s.tend(); end(); l.pass(11*MIN); await s.tend(); assert.match(got[1],/^No answer came/); await s.tend(); assert.equal(got.length,2,'told once')
  ask('It is mended',false); await s.tend(); assert.equal(l.heard.at(-1),'cs-1 . It is mended'); assert.equal(s.records()[0].awaits,undefined)
})

test('the owner pauses, goes on and ends the connection, and twenty messages without him are enough',async t=>{
  const l=lab(t), s=l.make(), got:string[]=[], a=l.session('1',{request:async(_:string,x:any)=>{ got.push(x.message) }})
  l.write(l.file,[l.rec('1')])
  const reply=(text:string):any=>s.call('coding.reply',{id:'cs-1',text},new AbortController().signal), ask=(text:string):any=>s.tell(a,{text,needs_answer:true}), link=()=>l.rows()[0].link
  assert.equal(link(),'on'); ask('One?'); assert.equal(s.connect('cs-1','paused'),true); assert.equal(link(),'paused')
  await s.tend(); assert.deepEqual(l.heard,[]); assert.match(got[0],/^No answer came/,'it does not wait for nothing')
  assert.match(ask('Two?').error,/paused/); assert.match((await reply('Kept')).text,/paused/); await s.tend(); assert.equal(got.length,1)
  s.connect('cs-1','on'); await s.tend(); assert.match(got[1],/Kept$/)
  s.connect('cs-1','off'); assert.match(ask('Three?').error,/ended/); assert.match((await reply('x')).error,/ended/); assert.equal(link(),'off')
  s.connect('cs-1','on')
  for(let i=0;i<20;i++)assert.ok((await reply('n'+i)).text,String(i))
  assert.equal(link(),'limit'); assert.match((await reply('more')).error,/without a word/); assert.match(ask('more').error,/without a word/)
  s.spoke(a); assert.equal(link(),'on'); assert.ok((await reply('again')).text)
  assert.equal(s.connect('cs-9','on'),false)
})
