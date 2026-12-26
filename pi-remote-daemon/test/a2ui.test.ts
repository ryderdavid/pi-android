import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { A2UI_COMPONENTS, AGENT_COMPONENTS, PACKAGE_COMPONENTS, PACKAGE_FUNCTIONS, A2UI_FUNCTIONS, a2uiInstructions, componentLines, loadCatalog } from '../src/a2ui-catalog.ts'
import { confirmCard, confirmGate, confirmMatcher, DEFAULT_CONFIRM_TOOLS, parseConfirmList } from '../src/confirm-gate.ts'
import { schema } from '../src/config.ts'

// The A2UI command limits are enforced by the host itself (sdk-host/commands/a2ui.mjs, covered by
// tools/sdk-host/test.mjs); the daemon no longer filters client commands.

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

const kotlin = readFileSync(resolve(import.meta.dirname, '../../protocol/src/main/kotlin/app/pi/protocol/a2ui/PiChatCatalog.kt'), 'utf8')
const appActions = new Map<string, string[]>()
for (const [, name, actions] of kotlin.matchAll(/Spec\("(\w+)".*?actions = listOf\(([^)]*)\)/g)) {
  appActions.set(name, [...actions.matchAll(/"([\w.]+)"/g)].map(match => match[1]))
}

test('taught catalog matches what the app draws',()=>{
  const appNames=[...kotlin.matchAll(/Spec\("([A-Za-z]+)"/g)].map(m=>m[1])
  assert.deepEqual([...A2UI_COMPONENTS,...AGENT_COMPONENTS,...PACKAGE_COMPONENTS],appNames,'the daemon must know exactly PiChatCatalog.CUSTOM')
  for(const name of [...AGENT_COMPONENTS,...PACKAGE_COMPONENTS]) assert.ok(!a2uiInstructions().includes(`- ${name}:`),`${name} is not for coding chats`)
  const appFunctions=new Set([...kotlin.matchAll(/functions = listOf\(([^)]*)\)/g)].flatMap(m=>[...m[1].matchAll(/"([A-Za-z]+)"/g)].map(x=>x[1])))
  for(const name of appFunctions) assert.ok(([...A2UI_FUNCTIONS,...PACKAGE_FUNCTIONS] as readonly string[]).includes(name),`app function ${name} is not declared to the daemon`)
})

test('the full catalog keeps clean useWhen triggers, props and app actions in catalog order', () => {
  const lines = componentLines()
  assert.deepEqual(lines.map(line => line.match(/^- (\w+):/)?.[1]), A2UI_COMPONENTS)
  for (const line of lines) {
    assert.match(line, /When: \S.+ Props: \S/)
    assert.doesNotMatch(line, /existing (steps )?block|gains column pick/i)
  }
  assert.match(lines[0], /When: 2 to 4 options on shared criteria\. Props:/)
  for (const [name, actions] of appActions) {
    if (AGENT_COMPONENTS.includes(name)||PACKAGE_COMPONENTS.includes(name)) continue
    const line = lines.find(line => line.startsWith(`- ${name}:`))!
    for (const action of actions) assert.ok(line.includes(action), action)
  }
  const entries = loadCatalog()
  entries.find(e => e.component === 'pi.Rank')!.useWhen = 'Sort priorities. Existing block; old notes.'
  assert.match(a2uiInstructions(entries), /When: Sort priorities\. Props:/)
})

test('instructions group by intent and teach the eight shared blocks only in one note', () => {
  const text = a2uiInstructions()
  const shared = ['Comparison', 'Steps', 'Choice', 'Chart', 'Flow', 'Sketch', 'Brief', 'Sources']
  assert.ok(text.includes(shared.join(', ')))
  assert.match(text, /Chart kinds: bar\|line\|area\|scatter\|stack/)
  assert.doesNotMatch(text, /Use a pi-ui block to show something|existing (steps )?block/i)
  const groups = [...text.matchAll(/^### (.+)\n((?:- \w+: .*\n)+)/gm)]
  assert.deepEqual(groups.map(([, title]) => title), [
    'Decide & compare', 'Collect input', 'Plan, review & approve', 'Evidence & timelines', 'Tasks & daily life', 'Custom artifacts',
  ])
  const listed = groups.flatMap(([, , body]) => body.trim().split('\n'))
  assert.deepEqual(listed.sort(), componentLines().filter(line => !shared.some(name => line.startsWith(`- ${name}:`))).sort())
  for (const name of shared) assert.ok(!text.includes(`- ${name}:`), name)
  assert.ok(text.includes('"/final"'))
  assert.ok(text.includes('at most one surface per answer'))
  assert.ok(text.length < 24_000, `instructions are ${text.length} chars`)
})

test('variant props and triggers stay with their Entity, Chart and Quadrant variants', () => {
  const lines = componentLines()
  const text = a2uiInstructions()
  const entries = loadCatalog()
  for (const [name, variants] of Object.entries({
    Entity: ['kind=person', 'kind=org', 'kind=place', 'kind=product'],
    Chart: ['kind=bar', 'kind=line|area', 'kind=scatter', 'kind=stack'],
    Quadrant: ['input=true', 'input=false'],
  })) {
    const line = lines.find(line => line.startsWith(`- ${name}:`))!
    if (name !== 'Chart') assert.ok(text.includes(line), name)
    for (const variant of variants) {
      const component = variant === 'input=false' ? 'pi.Quadrant' : `pi.${name} ${variant}`
      const entry = entries.find(e => e.component === component)!
      assert.ok(line.includes(`${variant}: When: ${entry.useWhen.split(' Existing block')[0]} Props: ${entry.props}`), component)
    }
  }
  assert.match(text, /^- Quadrant: .*input=true.*positions \(@path\).*quadrant\.submit \{positions\}/m)
})

test('on-device instructions omit only PeoplePick and retain the no-agent guidance', () => {
  const device = { agentFunctions: false }
  const text = a2uiInstructions(undefined, device)
  assert.doesNotMatch(text, /PeoplePick|searchContacts|checkSlot/)
  assert.match(text, /There are no agent functions/)
  assert.deepEqual(componentLines(undefined, device), componentLines().filter(line => !line.startsWith('- PeoplePick:')))
  assert.match(text, /^- Slots: .*slot\.book/m)
})

test('each composite example is a self-contained v1.0 surface with wired actions', () => {
  const basic = kotlin.match(/val BASIC: .*?linkedSetOf\(([^)]*)\)/)![1]
  const known = new Set(A2UI_COMPONENTS)
  for (const [, name] of basic.matchAll(/"(\w+)"/g)) known.add(name)
  const entries = loadCatalog()
  const sketchProps: Record<string, string[]> = {
    Rank: ['items', 'order'], DecisionMatrix: ['options', 'criteria', 'scores'], PlanReview: ['steps'],
    Confirm: ['title', 'facts'], Timeline: ['events'], DateRange: ['start', 'end'],
  }
  const seen = new Set<string>()
  const surfaces = new Set<string>()
  for (const [, body] of a2uiInstructions().matchAll(/```a2ui\n([\s\S]*?)\n```/g)) {
    assert.ok(!body.includes('\n'), 'one JSONL message per example')
    const { version, createSurface } = JSON.parse(body)
    assert.equal(version, '1.0')
    const { surfaceId, catalogId, components, dataModel } = createSurface
    assert.equal(catalogId, 'pi.chat/v1')
    assert.ok(surfaceId && !surfaces.has(surfaceId))
    surfaces.add(surfaceId)
    const ids = new Set(components.map((c: { id: string }) => c.id))
    assert.equal(ids.size, components.length, 'unique component ids')
    assert.ok(ids.has('root'))
    for (const c of components) {
      assert.ok(c.id && known.has(c.component), c.component)
      for (const ref of c.children ?? (c.child ? [c.child] : [])) assert.ok(ids.has(ref), `missing child ${ref}`)
      if (!sketchProps[c.component]) continue
      seen.add(c.component)
      const sketch = JSON.parse(entries.find(e => e.component === `pi.${c.component}`)!.a2uiSketch)
      for (const prop of sketchProps[c.component]) {
        assert.ok(prop in sketch && prop in c, `${c.component}.${prop}`)
        const path = c[prop]['@path']
        if (path) assert.notEqual(path.slice(1).split('/').reduce((v: any, k: string) => v?.[k], dataModel), undefined, `${path} is in dataModel`)
      }
      for (const event of appActions.get(c.component) ?? []) {
        const wire = c[event.split('.')[1]]?.event
        assert.equal(wire?.name, event)
        assert.ok(wire.context && typeof wire.context === 'object' && !Array.isArray(wire.context))
      }
      if (c.component === 'DateRange') {
        const button = components.find((item: { component: string }) => item.component === 'Button')
        assert.equal(button.action.event.name, 'trip.dates')
        assert.deepEqual(button.action.event.context, { start: c.start, end: c.end })
        assert.deepEqual([c.start, c.end], [sketch.start, sketch.end])
      }
    }
  }
  assert.equal(surfaces.size, 6)
  assert.deepEqual(seen, new Set(Object.keys(sketchProps)))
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
