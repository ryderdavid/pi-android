import test from 'node:test'
import { Heartbeat } from '../src/heartbeat.ts'
import assert from 'node:assert/strict'
import { endOf,fastmailItems,sourceProblem } from '../src/fastmail.ts'
import { busyFrom,overlaps } from '../src/a2ui-functions.ts'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { randomBytes } from 'node:crypto'
import { mkdtemp,rm } from 'node:fs/promises'
import { join } from 'node:path'
import { tmpdir } from 'node:os'

test('empty mail and calendar arrays produce no results, errors cannot become briefing text',()=>{
  for(const source of ['mail','calendar'] as const){
    assert.deepEqual(fastmailItems(source,'[]'),[])
    for(const body of ['invalid','{"error":"unauthorized"}','[{"id":null}]']){
      assert.throws(()=>fastmailItems(source,body))
    }
  }
})

test('mail results retain per-message citations, omit recipients and suppress drafts',()=>{
  const envelope={id:'message1',from:[{name:'Reader',email:'omitted@example.com'}],subject:'Book\n club',
    to:[{name:'Hidden'}],replyTo:[{email:'private@example.com'}],receivedAt:'2026-12-16T17:00:00Z',preview:'Next meeting'}
  assert.deepEqual(fastmailItems('mail',JSON.stringify([envelope,{...envelope,isDraft:true},{...envelope,keywords:{$draft:true}}])),
    [{title:'Book club',text:'Reader · 2026-12-16T17:00:00Z\nNext meeting',citation:'Fastmail · message1'}])
  assert.equal(fastmailItems('mail',JSON.stringify(Array(20).fill(envelope))).length,5)
})

test('calendar recurrences are distinguishable without disclosing attendees or server URLs',()=>{
  const event={id:'book-1',url:'https://private.example.com',title:'Reading group',location:'Library',
    description:'Select a book',participants:[{email:'omitted@example.com'}]}
  const items=fastmailItems('calendar',JSON.stringify([{...event,start:'2026-12-17'},{...event,start:'2026-12-24'}]))
  assert.equal(items.length,2)
  assert.notEqual(items[0].citation,items[1].citation)
  assert.match(items[0].text,/Library/)
  assert.doesNotMatch(JSON.stringify(items),/example.com/)
})

test('provider failures are classified with fixed public codes only',()=>{
  assert.equal(sourceProblem('calendar',Error('CalDAV not configured. Detail')),'calendar_setup')
  assert.equal(sourceProblem('calendar',Error('401 Unauthorized')),'calendar_auth')
  assert.equal(sourceProblem('mail',Error('unauthorized')),'mail_auth')
  assert.equal(sourceProblem('notes',Error('401')),'unavailable')
})

test('Fastmail MCP via authenticated Studio API reports only safe response types',
  {skip:process.env.STUDIO_CHECK_FASTMAIL!=='1'&&process.env.STUDIO_REQUIRE_FASTMAIL!=='1'},async t=>{
  const root=await mkdtemp(join(tmpdir(),'studio-fastmail-'))
  const config=schema.parse({codeRoot:root,knowledgeRoot:root,watchedProjects:[],bearerToken:randomBytes(32).toString('hex')})
  const app=await buildServer(config)
  t.after(async()=>{await app.close();await rm(root,{recursive:true,force:true})})
  const unavailable:string[]=[]
  for(const source of ['mail','calendar']){
    const res=await app.inject({url:'/api/v1/control/search',method:'POST',
      headers:{authorization:'Bearer '+config.bearerToken},payload:{source,query:'PiStudio-Integration-Check-0D791D6B'}})
    const body=res.json()
    if(res.statusCode===200){
      assert.ok(Array.isArray(body.items))
      assert.ok(body.items.every((i:any)=>i.citation.startsWith('Fastmail')))
      t.diagnostic(source+' responded successfully')
    }else{
      assert.equal(res.statusCode,503)
      assert.ok(['mail_auth','calendar_setup','calendar_auth','unavailable'].includes(body.problem))
      assert.deepEqual(Object.keys(body),['problem'])
      t.diagnostic(source+' unavailable: '+body.problem)
      unavailable.push(source)
    }
  }
  if(process.env.STUDIO_REQUIRE_FASTMAIL==='1')assert.equal(unavailable.length,0,'Live provider unavailable: '+unavailable.join(', '))
})

test('hosted events preserve the time zone without retaining attendees',()=>{
  const event={id:'event1',title:'Book club',start:'2026-12-20T15:00:00',timeZone:'America/Phoenix',
    participants:[{email:'private@example.com'}]}
  const [row]=fastmailItems('calendar',JSON.stringify([event]))
  assert.equal(row.text,'2026-12-20T15:00:00 · America/Phoenix')
  assert.equal(row.citation,'Fastmail Calendar · event1 · 2026-12-20T15:00:00')
})

test('live Fastmail watchers complete without exposing private results',
  {skip:process.env.STUDIO_REQUIRE_FASTMAIL!=='1',timeout:90000}, async t=>{
    const root=await mkdtemp(join(tmpdir(),'studio-provider-watch-'))
    t.after(()=>rm(root,{recursive:true,force:true}))
    const feed=new Heartbeat(schema.parse({knowledgeRoot:root,watchedProjects:[],bearerToken:randomBytes(32).toString('hex'),
      briefings:{calendar:true,mailQueries:['PiStudio-Integration-Check-0D791D6B']}}))
    await feed.scanSources()
    assert.deepEqual(feed.unavailable,[])
    const cards=await feed.list()
    for(const card of cards){
      const {seed}=await feed.change(card.id,'opened')
      assert.ok(seed?.includes('Fastmail'))
    }
    t.diagnostic(cards.some(c=>c.category==='calendar')?'Calendar seed verified':'Calendar returned an empty range')
})

test('a hosted event has its end and its place, and a slot in the middle of it is not free',()=>{
  const event={id:'e1',title:'Swim class',start:'2027-01-04T16:00:00',duration:'PT2H',isAllDay:false,timeZone:'America/Phoenix',locations:['Pool, 5th Avenue'],participants:[{email:'private@example.com'}]}
  const items=fastmailItems('calendar',JSON.stringify([event]))
  assert.equal(items[0].text,'2027-01-04T16:00:00 · 2027-01-04T18:00:00 · America/Phoenix · Pool, 5th Avenue')
  assert.equal(overlaps(busyFrom(items),'2027-01-04T17:00:00','2027-01-04T17:30:00'),true)
  assert.equal(overlaps(busyFrom(items),'2027-01-04T18:00:00','2027-01-04T18:30:00'),false)
  // No duration: half an hour, and the time zone is no end.
  const open=busyFrom(fastmailItems('calendar',JSON.stringify([{...event,duration:'',locations:[]}])))
  assert.deepEqual(open,[{start:'2027-01-04T16:00:00',title:'Swim class'}])
  assert.equal(overlaps(open,'2027-01-04T16:15:00','2027-01-04T16:45:00'),true)
})

test('an all-day event is named as one, with its last day, and does not take the day',()=>{
  const day=(duration:string)=>fastmailItems('calendar',JSON.stringify([{id:'d',title:'Break',start:'2026-12-21T00:00:00',duration,isAllDay:true,timeZone:'',locations:[]}]))
  assert.equal(day('P12D')[0].text,'2026-12-21 · 2027-01-01 · all day'); assert.equal(day('P1D')[0].text,'2026-12-21 · all day')
  assert.deepEqual([...busyFrom(day('P12D')),...busyFrom(day('P1D'))],[])
})

test('ends are reckoned on the clock of the event',()=>{
  assert.equal(endOf('2027-03-14T01:30:00','PT1H30M'),'2027-03-14T03:00:00')
  assert.equal(endOf('2026-12-31T23:30:00','PT45M'),'2027-01-01T00:15:00')
  for(const [start,duration] of [['x','PT1H'],['2027-01-01','P'],['2027-01-01',''],[null,'PT1H']] as const)assert.equal(endOf(start,duration),null)
})
