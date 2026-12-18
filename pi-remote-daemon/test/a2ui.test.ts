import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { knowledgeRequest } from '../src/knowledge-policy.ts'
import { A2UI_COMPONENTS, A2UI_FUNCTIONS, a2uiInstructions, componentLines } from '../src/a2ui-catalog.ts'
import { confirmCard, confirmGate, confirmMatcher, DEFAULT_CONFIRM_TOOLS, parseConfirmList } from '../src/confirm-gate.ts'
import { schema } from '../src/config.ts'

const req=(cmd:string,args?:unknown,open=false)=>JSON.parse(knowledgeRequest({cmd,id:'x',args},undefined,open)).args

test('policy accepts the A2UI commands with declared context only',()=>{
  const action=req('a2ui.action',{name:'trip.submit',surfaceId:'trip',sourceComponentId:'go',context:{name:'Ada'},
    summary:'Sent Ada',supersedes:'r1',steer:false,timestamp:'2026-12-17T00:00:00Z',dataModel:{secret:'x'}})
  assert.equal(action.name,'trip.submit')
  assert.deepEqual(action.context,{name:'Ada'})
  assert.equal(action.dataModel,undefined,'a whole data model never passes')
  const error=req('a2ui.error',{surfaceId:'trip',fence:'m1#0',attempt:2,errors:['Unknown component "Marquee"'],source:'{}'})
  assert.equal(error.attempt,2)
  const call=req('a2ui.call',{surfaceId:'people',callId:'c1',name:'searchContacts',args:{q:'ann'}})
  assert.deepEqual(call.args,{q:'ann'})
  assert.deepEqual(req('a2ui.cancel',{callId:'c1'}),{callId:'c1'})
  // Same in open Chat: the whitelist is shared.
  assert.equal(req('a2ui.action',{name:'x',surfaceId:'s',sourceComponentId:'b'},true).name,'x')
})

test('policy denies oversize, malformed and undeclared A2UI commands',()=>{
  const base={name:'x',surfaceId:'s',sourceComponentId:'b'}
  assert.throws(()=>req('a2ui.action',{...base,context:{blob:'x'.repeat(17*1024)}}))
  assert.throws(()=>req('a2ui.action',{...base,name:'bad name with spaces'}))
  assert.throws(()=>req('a2ui.action',{...base,surfaceId:''}))
  assert.throws(()=>req('a2ui.action',{...base,userMessage:'x'.repeat(3000)}))
  assert.throws(()=>req('a2ui.error',{surfaceId:'s',errors:[]}))
  assert.throws(()=>req('a2ui.error',{surfaceId:'s',errors:['x'],source:'x'.repeat(13*1024)}))
  assert.throws(()=>req('a2ui.call',{surfaceId:'s',callId:'c',name:'deleteEverything',args:{}}),'only catalog-declared functions')
  assert.throws(()=>req('a2ui.call',{surfaceId:'s',callId:'c',name:'searchContacts',args:{q:'x'.repeat(5000)}}))
  assert.throws(()=>req('a2ui.cancel',{}))
})

test('D14 confirm list matches send, calendar, spend and delete tools only',()=>{
  const m=confirmMatcher(DEFAULT_CONFIRM_TOOLS)
  for(const name of ['send_email','fastmail_send_email','reply_to_thread','create_event','delete_event','rsvp_event','purchase','delete_file','trash_email'])
    assert.ok(m(name),name)
  for(const name of ['knowledge_search','read','write','edit','search_email','list_calendar_events','grep'])
    assert.ok(!m(name),name)
  assert.deepEqual(parseConfirmList('["only_this"]'),['only_this'])
  assert.deepEqual(parseConfirmList('not json'),[...DEFAULT_CONFIRM_TOOLS])
  assert.deepEqual(schema.parse({bearerToken:'a'.repeat(64)}).chatConfirmTools,[...DEFAULT_CONFIRM_TOOLS])
})

test('D14 card is built from the real call, never from surface text',async()=>{
  // The surface's button said "Save draft"; the agent called a send tool.
  const card=confirmCard('send_email',{subject:'Q3 numbers',to:'boss@example.com',body:'Attached.',label:'Save draft'})
  assert.equal(card.title,'Send this message?')
  const lines=card.message.split('\n')
  assert.equal(lines[0],'Tool: send_email')
  assert.equal(lines[1],'to: boss@example.com','recipient first')
  assert.ok(card.message.includes('subject: Q3 numbers'))
  assert.ok(card.message.includes('body: Attached.'))
  const nested=confirmCard('delete_file',{path:'/notes/a.md'},'call_1')
  assert.equal(nested.title,'Delete this?')
  assert.ok(nested.message.includes('called from a script'))
  assert.ok(confirmCard('send_email',{body:'x'.repeat(10_000)}).message.length<=2400)
})

test('D14 gate asks once, runs only on approval, blocks on denial, and never asks for reads',async()=>{
  const gate=confirmGate(DEFAULT_CONFIRM_TOOLS)
  const asked:string[]=[]
  const ctx=(answer:boolean)=>({hasUI:true,ui:{confirm:async(title:string,message:string)=>{asked.push(title+'|'+message);return answer}}})
  assert.equal(await gate({toolName:'send_email',input:{to:'a@b.c',subject:'Hi'}},ctx(true)),undefined)
  assert.equal(asked.length,1)
  assert.ok(asked[0].includes('to: a@b.c'))
  assert.deepEqual(await gate({toolName:'send_email',input:{to:'a@b.c'}},ctx(false)),{block:true,reason:'The owner declined'})
  assert.equal(await gate({toolName:'knowledge_search',input:{source:'notes',query:'x'}},ctx(false)),undefined)
  assert.equal(asked.length,2,'no confirmation for a read')
  const blocked:any=await gate({toolName:'send_email',input:{}},{hasUI:false})
  assert.equal(blocked.block,true,'no app attached means no consent')
  const thrown:any=await gate({toolName:'send_email',input:{}},{hasUI:true,ui:{confirm:async()=>{throw Error('closed')}}})
  assert.equal(thrown.block,true)
})

test('taught catalog matches what the app draws',()=>{
  const kotlin=readFileSync(resolve(import.meta.dirname,'../../protocol/src/main/kotlin/app/pi/protocol/a2ui/PiChatCatalog.kt'),'utf8')
  const appNames=[...kotlin.matchAll(/Spec\("([A-Za-z]+)"/g)].map(m=>m[1])
  assert.deepEqual([...A2UI_COMPONENTS],appNames,'daemon A2UI_COMPONENTS must equal PiChatCatalog.CUSTOM')
  const appFunctions=new Set([...kotlin.matchAll(/functions = listOf\(([^)]*)\)/g)].flatMap(m=>[...m[1].matchAll(/"([A-Za-z]+)"/g)].map(x=>x[1])))
  for(const name of appFunctions) assert.ok((A2UI_FUNCTIONS as readonly string[]).includes(name),`app function ${name} is not declared to the daemon`)
})

test('instructions teach every component and a valid example',()=>{
  const text=a2uiInstructions()
  for(const name of A2UI_COMPONENTS) assert.ok(text.includes(`- ${name}`),name)
  assert.ok(componentLines().every(line=>line.includes('Props:')),'every component has its props from catalog.json')
  const example=text.split('```a2ui\n')[1].split('\n```')[0]
  for(const line of example.split('\n')) {
    const msg=JSON.parse(line)
    assert.equal(msg.version,'1.0')
  }
  assert.ok(text.includes('"/final"'))
  // Composite-first and the visuals rules (D9).
  assert.ok(text.includes('at most one surface per answer'))
  assert.ok(text.length<24_000,`instructions are ${text.length} chars`)
})

test('D11 handlers: claim declared names, answer on a2ui:result, honour cancel, never invent',async()=>{
  const { registerA2uiFunctions, busyFrom, overlaps } = await import('../src/a2ui-functions.ts')
  const handlers=new Map<string,((d:any)=>void)[]>()
  const results:any[]=[]
  const bus={on:(c:string,h:(d:any)=>void)=>{handlers.set(c,[...(handlers.get(c)??[]),h])},
    emit:(c:string,d:any)=>{if(c==='a2ui:result')results.push(d);for(const h of handlers.get(c)??[])h(d)}}
  const calls:string[]=[]
  const retrieve=async(input:{source:string,query:string},signal?:AbortSignal)=>{
    calls.push(input.source+':'+input.query)
    if(input.query==='slow') await new Promise((r,j)=>{signal?.addEventListener('abort',()=>j(Error('aborted')))})
    if(input.query==='boom') throw Error('private detail')
    if(input.source==='contacts') return {items:[{title:'Ann Lee',text:'ann@example.com',citation:'c1'}]}
    return {items:[{title:'Standup',text:'2026-12-18T10:00:00Z · 2026-12-18T10:30:00Z · UTC',citation:'e1'}]}
  }
  registerA2uiFunctions(bus,retrieve)
  const req=(name:string,args:any,callId:string)=>{const r={surfaceId:'s',callId,name,args,claimed:false};bus.emit('a2ui:call',r);return r}
  assert.equal(req('searchContacts',{q:'ann'},'c1').claimed,true)
  assert.equal(req('deleteEverything',{},'c2').claimed,false,'undeclared names are never claimed')
  await new Promise(r=>setTimeout(r,10))
  assert.deepEqual(results.find(r=>r.callId==='c1').value,{items:[{id:'ann@example.com',name:'Ann Lee',email:'ann@example.com'}]})
  req('revalidateSlot',{start:'2026-12-18T10:15:00Z',end:'2026-12-18T10:45:00Z'},'c3')
  req('revalidateSlot',{start:'2026-12-18T11:00:00Z',end:'2026-12-18T11:30:00Z'},'c4')
  req('searchContacts',{q:'boom'},'c5')
  await new Promise(r=>setTimeout(r,10))
  assert.equal(results.find(r=>r.callId==='c3').value.free,false)
  assert.equal(results.find(r=>r.callId==='c4').value.free,true)
  assert.equal(results.find(r=>r.callId==='c5').error,'Source unavailable','errors carry no source detail')
  req('searchContacts',{q:'slow'},'c6')
  bus.emit('a2ui:cancel',{callId:'c6'})
  await new Promise(r=>setTimeout(r,10))
  assert.equal(results.find(r=>r.callId==='c6'),undefined,'a cancelled call answers nothing')
  assert.ok(calls.every(c=>/^(contacts|calendar):/.test(c)),'handlers only read contacts and calendar')
  assert.equal(busyFrom([{title:'x',text:'not a date'}]).length,0)
  assert.equal(overlaps([],'2026-12-18T10:00:00Z'),false)
})
