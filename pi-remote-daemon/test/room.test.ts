// Who has the word, and one thread for all (openspec one-room).
import assert from 'node:assert/strict'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { digest, IDLE_MS, joined, Room } from '../src/room.ts'

const said=(id:string,at:number,text:string,role:'user'|'agent'='agent',seq=0):any=>({id,at,seq,role,blocks:[{kind:'text',text}]})
const texts=(all:any[])=>all.map(m=>m.blocks[0].kind==='turn'?`<${m.blocks[0].why} ${m.blocks[0].who}>`:m.blocks.find((b:any)=>b.kind==='text').text)
async function room(t:any){ const dir=await mkdtemp(join(tmpdir(),'room-')); t.after(()=>rm(dir,{recursive:true})); const clock={now:1000}, r=new Room(dir,()=>{},()=>clock.now); return {r,clock,again:()=>new Room(dir,()=>{},()=>clock.now)} }

test('nobody but the assistant has the word with an app that cannot show it',async t=>{
  const {r}=await room(t); r.give('cr-1','tilly','answered'); assert.equal(r.holder,null)
  r.knows(true); r.give('cr-1','tilly','answered'); assert.equal((r.holder as any)?.who,'tilly'); r.knows(false); assert.equal(r.holder,null)
})
test('the word goes on, comes back after a while, and is known after a restart',async t=>{
  const {r,clock,again}=await room(t); r.knows(true); r.give('cr-1','tilly','answered'); clock.now+=500; r.give('cr-2','pavo','tapped')
  assert.deepEqual(again().state().spans.map(s=>[s.who,s.from,s.to]),[['tilly',1000,1500],['pavo',1500,null]])
  clock.now+=IDLE_MS-1; assert.equal(r.idle(),false); r.said(); clock.now+=IDLE_MS+1; assert.equal(r.idle(),true); r.back(); assert.equal(r.holder,null); assert.equal(r.idle(),false)
})
test('a change by a message can be taken back once, and leaves nothing in the thread',async t=>{
  const {r,clock}=await room(t); r.knows(true); r.give('cr-1','tilly','answered'); clock.now+=10; r.give('cr-2','pavo','took',{nonce:'n',text:'And Saturday?',back:'cr-1'})
  assert.deepEqual(r.undo(),{nonce:'n',text:'And Saturday?',back:'cr-1'}); assert.equal(r.undo(),null); assert.equal(r.state().corrected,1); assert.deepEqual(r.state().spans.map(s=>s.who),['tilly'])
})
test('what was said elsewhere stands in the thread by its time, and only within its spans',()=>{
  const main=[said('a',100,'Find one','user',7),said('b',200,'Tilly looks',undefined,8),{...said('c',300,'Two fit',undefined,9),blocks:[{kind:'crew',id:'t',who:'tilly',label:'x',state:'finished',report:true},{kind:'text',text:'Two fit'}]},said('d',900,'Good',undefined,12)]
  const side:Record<string,any[]>={t:[said('1',290,'Two fit'),said('2',400,'Does it drain?','user'),said('3',410,'Yes'),said('4',700,'later, unseen')],p:[said('1',520,'Saturday?','user'),said('2',530,'The lake')]}
  const spans:any=[{thread:'t',who:'tilly',from:300,to:500,why:'answered'},{thread:'p',who:'pavo',from:500,to:600,why:'took'}]
  const all=joined(main,spans,id=>side[id],false)
  assert.deepEqual(texts(all),['Find one','Tilly looks','<answered tilly>','Two fit','Does it drain?','Yes','Saturday?','<took pavo>','The lake','<back >','Good'])
  assert.ok(all.every((m,i)=>!i||m.seq>all[i-1].seq)); assert.equal(new Set(all.map(m=>m.id)).size,all.length); assert.equal(all[5].who,'tilly'); assert.equal(all[6].role,'user')
  // Each stands on one page only, with the same place.
  const newer=joined([main[3]],spans,id=>side[id],true), older=joined(main.slice(0,3),spans,id=>side[id],false,900)
  assert.deepEqual([...older,...newer].map(m=>[m.id,m.seq]),all.map(m=>[m.id,m.seq]))
})
test('one who waited has an answer or a question when it is taken',()=>{
  const main=[said('a',100,'Find one','user',7)], side=()=>[said('1',290,'At 5?')]
  const line=(more:object)=>(joined(main,[{thread:'t',who:'pavo',from:500,to:null,why:'tapped',...more}] as any,side,false).find(m=>m.id.startsWith('turn:'))!.blocks[0] as any).why
  assert.deepEqual([line({}),line({since:290}),line({since:290,asks:true})],['tapped','answered','asks'])
})
test('whoever is next hears who said what, the newest first to stay, and no card',()=>{
  const all=[said('0',1,'x'.repeat(3000)),said('1',2,'Does it drain?','user'),{...said('2',3,'Yes.\n```pi-ui\n{"type":"choice"}\n```'),who:'tilly'}]
  assert.equal(digest(all,w=>w==='tilly'?'Tilly':'Barnacles',100),'Owner: Does it drain?\n\nTilly: Yes.\n[a card]')
})
