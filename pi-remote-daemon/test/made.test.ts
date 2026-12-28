// The gallery of what the assistant made (openspec made-things-gallery). Everything in it is made up.
import assert from 'node:assert/strict'
import { appendFileSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { Made, cardsIn, shortName } from '../src/made.ts'
import { studio } from './studio-harness.ts'

const fence=(kind:string,o:object)=>'```'+kind+'\n'+JSON.stringify(o)+'\n```'
const surface=(surfaceId:string,root:object,dataModel?:object)=>fence('a2ui',{version:'1.0',createSurface:{surfaceId,catalogId:'pi.chat/v1',components:[{id:'root',...root}],...(dataModel?{dataModel}:{})}})
let n=0
const said=(text:string,at:number)=>JSON.stringify({type:'message',id:'e'+(++n),message:{role:'assistant',content:[{type:'text',text}],timestamp:at}})
const report=(crew:string,text:string,at:number)=>JSON.stringify({type:'custom_message',id:'e'+(++n),customType:'crew.report',content:'A report of Maple.\n'+text,details:{crew},timestamp:new Date(at).toISOString()})
const DAY=86_400_000, T=Date.parse('2026-12-01T12:00:00Z')

function folder(t:any){
  const dir=mkdtempSync(join(tmpdir(),'made-')); t.after(()=>rmSync(dir,{recursive:true,force:true}))
  const write=(path:string,value:unknown)=>{ const file=join(dir,path); mkdirSync(join(file,'..'),{recursive:true}); writeFileSync(file,typeof value==='string'?value:JSON.stringify(value)) }
  let now:string|undefined
  const made=new Made({dir:()=>dir,name:()=>'Alex',file:()=>now,members:()=>[{id:'maple',name:'Maple'}],threads:()=>[{id:'cr-000001',who:'maple',title:'Roses in winter'}]})
  return {dir,write,made,present:(path:string)=>{ now=join(dir,path) },keys:(q='')=>made.list(q).items.map(i=>i.key)}
}

test('a name has at most three words and none hanging at its end',()=>{
  for(const [title,name] of [['Shopping list','Shopping list'],['The three phone plans compared','Three phone plans'],['Phone plans for the family','Phone plans'],['Trip: Chicago in March','Trip'],['Gym contract, and how to cancel it','Gym contract'],
    ['**Weather** on Saturday','Weather on Saturday'],['the','The'],['12.5 % more rent','12.5 % more'],['— Roses','Roses']] as const)assert.equal(shortName(title),name,title)
  assert.ok([...shortName('买菜清单'.repeat(20))].length<=28)
})

test('cards that show something count, and questions do not',()=>{
  const names={element:(id:string)=>id==='abcd1234'?'WeekAgenda':null,routine:(id:string)=>id==='r-1'?'Train fare':null}
  const {cards,spaces}=cardsIn([
    'Here.',fence('pi-ui',{type:'comparison',title:'Phone plans',columns:['A'],rows:[]}),fence('pi-ui',{type:'choice',title:'Which?',options:[]}),
    surface('mail-1',{component:'MailReview',items:[]}),surface('w-1',{component:'Watching',routine:'r-1'}),surface('element-abcd1234-x1',{component:'Card'}),
    surface('trip-1',{component:'Trip',title:{'@path':'/name'}},{name:'Chicago'}),surface('space-list-0a1b-7',{component:'Space',space:'list-0a1b'}),surface('q-1',{component:'Confirm',title:'Buy?'}),
  ].join('\n\n'),names)
  assert.deepEqual(cards.map(c=>[c.key,c.title]),[['card:comparison:phone plans','Phone plans'],['routine:r-1','Train fare'],['element:WeekAgenda','Week agenda'],['card:Trip:chicago','Chicago']])
  assert.deepEqual(spaces,['list-0a1b'])
  assert.ok(cards.every(c=>c.text.startsWith('```')&&c.text.endsWith('```')))
})

test('each thing is there once, also from a conversation that was cleared',t=>{
  const s=folder(t), plans=fence('pi-ui',{type:'comparison',title:'Phone plans'})
  s.write('spaces/list-0a1b/space.json',{id:'list-0a1b',title:'Shopping list',summary:'',rev:4,created:new Date(T).toISOString(),updated:new Date(T+9*DAY).toISOString()})
  s.write('spaces/list-0a1b/data.json',{items:[{name:'Lemons'}]})
  s.write('spaces/old-0a1b/space.json',{id:'old-0a1b',title:'Old test',rev:1,created:new Date(T).toISOString(),updated:new Date(T).toISOString(),archived:true})
  s.write('spaces/broken-1/space.json','{')
  s.write('sessions/a/1.jsonl',[said(plans,T),report('cr-000001','First, the roses.',T+DAY),''].join('\n'))
  s.write('sessions/a/2.jsonl',[said(plans+'\n\n'+surface('space-list-0a1b-4',{component:'Space',space:'list-0a1b'}),T+2*DAY),report('cr-000001','Cut them in **January**.',T+3*DAY),report('cr-gone','# Dogs in parks\nThey may.',T+4*DAY),''].join('\n'))
  s.present('sessions/a/2.jsonl')
  const {items}=s.made.list(), of=(key:string)=>items.find(i=>i.key===key)!
  assert.deepEqual(items.map(i=>[i.type,i.name,i.by]),[['space','Shopping list','Alex'],['report','Dogs in parks','Alex'],['report','Roses in winter','Maple'],['card','Phone plans','Alex'],['space','Old test','Alex']])
  assert.equal(of('card:comparison:phone plans').made,T); assert.equal(of('card:comparison:phone plans').changed,T+2*DAY)
  assert.equal(of('space:old-0a1b').archived,true); assert.ok(of('space:list-0a1b').message); assert.equal(of('space:old-0a1b').message,undefined)
  assert.equal(s.made.text('report:cr-000001').text,'Cut them in **January**.')
  assert.throws(()=>s.made.text('report:cr-nobody'))
  assert.deepEqual(s.keys('lemons'),['space:list-0a1b']); assert.deepEqual(s.keys('january roses'),['report:cr-000001']); assert.deepEqual(s.keys('lemons january'),[])
  // Cleared: nothing leads to the chat any more.
  s.present('sessions/a/3.jsonl'); assert.ok(s.made.list().items.every(i=>!i.message)); assert.equal(s.keys().length,5)
})

test('what is still being written is read when its line is whole',t=>{
  const s=folder(t), line=said(fence('pi-ui',{type:'chart',title:'Größe'}),T)+'\n', bytes=Buffer.from(line), cut=bytes.indexOf(Buffer.from('ö'))+1
  s.write('sessions/a.jsonl',''); assert.deepEqual(s.keys(),[])
  const file=join(s.dir,'sessions/a.jsonl')
  appendFileSync(file,bytes.subarray(0,cut)); assert.deepEqual(s.keys(),[])
  appendFileSync(file,bytes.subarray(cut)); assert.deepEqual(s.made.list().items.map(i=>i.title),['Größe'])
  s.keys(); assert.equal(s.keys().length,1)
})

test('pin, rename and archive are kept beside the thing',t=>{
  const s=folder(t), space={id:'list-0a1b',title:'Shopping list',rev:1,created:new Date(T).toISOString(),updated:new Date(T).toISOString()}
  s.write('spaces/list-0a1b/space.json',space)
  const key='space:list-0a1b'
  assert.equal(s.made.mark(key,{name:'Groceries'}).item.name,'Groceries')
  assert.equal(s.made.mark(key,{pinned:true}).item.name,'Groceries')
  assert.deepEqual([s.made.mark(key,{archived:true}).item.archived,s.made.list().items[0].pinned],[true,true])
  const back=s.made.mark(key,{archived:false,name:' ',pinned:false}).item
  assert.deepEqual([back.name,back.archived,back.pinned],['Shopping list',undefined,undefined])
  assert.deepEqual(JSON.parse(readFileSync(join(s.dir,'spaces/list-0a1b/space.json'),'utf8')),space)
  assert.throws(()=>s.made.mark('space:nothing',{pinned:true}))
})

test('the phone gets it over the assistant\'s own routes',async t=>{
  const l=await studio(t,{assistant:{times:{pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000},extension:`export default pi => pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))`}} as any)
  let v:any; for(let i=0;i<400&&v?.link!=='live';i++){ v=(await l.api('agent/view')).json; await delay(40) }
  assert.equal(v.made,true)
  l.scripts(()=>({text:'Here.\n\n'+fence('pi-ui',{type:'comparison',title:'Phone plans',columns:['A','B'],rows:[['Price','1','2']]})}))
  assert.equal((await l.api('agent/send',{id:'made-test-0001',text:'Compare'})).status,200)
  let items:any[]=[]; for(let i=0;i<400&&!items.length;i++){ items=(await l.api('agent/made')).json.items; await delay(40) }
  assert.equal(items[0].name,'Phone plans'); assert.ok(items[0].message)
  const key=encodeURIComponent(items[0].key)
  assert.match((await l.api('agent/made/text?key='+key)).json.text,/^```pi-ui/)
  assert.equal((await l.api('agent/made?q=nothing')).json.items.length,0)
  assert.equal((await l.api('agent/made',{key:items[0].key,pinned:true})).json.item.pinned,true)
  assert.equal((await l.api('agent/made/text?key=card:none')).status,422)
  assert.equal((await l.api('agent/made',{key:items[0].key,text:'x'})).status,400)
})
