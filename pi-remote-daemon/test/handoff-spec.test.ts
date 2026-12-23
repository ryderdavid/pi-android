// openspec fix-openspec-brief-handoff: selecting, checking and writing one brief. No daemon, no network.
import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { cards, changeName, correctionsFor, draftSpec, fingerprint, onlyCard, readBrief, resolveRepository, selectCard } from '../src/handoff-spec.ts'

const load=(name:string)=>JSON.parse(readFileSync(new URL('./fixtures/'+name,import.meta.url),'utf8'))
const contract=load('handoff-contract.json')
const {original,reading}=load('handoff-briefs.json')
const fence=(card:unknown)=>'```pi-ui\n'+(typeof card==='string'?card:JSON.stringify(card))+'\n```'
const say=(text:string)=>({role:'assistant',text})
const print=(card:object)=>fingerprint(JSON.stringify(card))
const problems=(card:unknown)=>{
  const result=readBrief(typeof card==='string'?card:JSON.stringify(card))
  return 'diagnostics' in result?result.diagnostics.map(d=>d.code+' '+d.field):[]
}
const complete=(card:object)=>{
  const result=readBrief(JSON.stringify(card))
  assert.ok('brief' in result,JSON.stringify(result))
  return result.brief
}
const file=(files:{path:string,body:string}[],path:string)=>files.find(f=>f.path===path)?.body??assert.fail('no '+path)

test('names, repositories and fingerprints follow the contract shared with the phone',()=>{
  for(const name of contract.changeNames.valid)assert.ok(changeName.safeParse(name).success,name)
  for(const name of contract.changeNames.invalid)assert.ok(!changeName.safeParse(name).success,name)
  for(const {to} of contract.suggestions)if(to)assert.ok(changeName.safeParse(to).success,to)
  for(const {from,to} of contract.repositories.cases)
    assert.equal(resolveRepository(from,contract.repositories.offered)??null,to,from)
  for(const {body,sha256} of contract.fingerprints)assert.equal(fingerprint(body),sha256,body)
})

test('the original brief keeps its whole plan through both identifier corrections',()=>{
  const name='enable-editorial-visuals-with-shared-spend'
  assert.equal(original.change.length,49)
  const b=complete(original)
  assert.deepEqual(correctionsFor(b,'thought-journal',name,contract.repositories.offered),[
    {field:'repo',from:original.repo,to:'thought-journal',accept:false},
    {field:'change',from:original.change,to:name,accept:true}])
  const files=draftSpec(b,name,new Set())
  const all=files.map(f=>f.body).join('\n')
  for(const text of [original.why,original.summary,original.impact,...original.decisions,...original.tasks,
    ...original.requirements.flatMap((r:any)=>[r.name,r.behavior,r.when,r.then])])assert.ok(all.includes(text),text)
  assert.ok(!all.includes(original.repo)&&!all.includes(original.change),'no uncorrected identifier is written')
  assert.deepEqual(files.map(f=>f.path),['proposal.md','design.md',`specs/${name}/spec.md`,'tasks.md'])
})

test('another repository must be accepted; one the brief leaves out is only shown',()=>{
  const offered=contract.repositories.offered
  assert.deepEqual(correctionsFor(complete(reading),'thought-journal',reading.change,offered),
    [{field:'repo',from:'reader',to:'thought-journal',accept:true}])
  const {repo,change,...rest}=reading
  assert.deepEqual(correctionsFor(complete(rest),'reader','add-x',offered),
    [{field:'repo',from:null,to:'reader',accept:false},{field:'change',from:null,to:'add-x',accept:false}])
  assert.deepEqual(correctionsFor(complete(reading),'reader',reading.change,offered),[])
})

test('files are grouped by capability and state what the brief left open',()=>{
  const files=draftSpec(complete(reading),reading.change,new Set(['library']))
  assert.deepEqual(files.map(f=>f.path),['proposal.md','design.md','specs/reading-history/spec.md','specs/library/spec.md','tasks.md'])
  const proposal=file(files,'proposal.md')
  assert.match(proposal,/### New Capabilities\n\n- `reading-history`: Offline history; Bounded history\n/)
  assert.match(proposal,/### Modified Capabilities\n\n- `library`: Offline notice\n/)
  assert.match(proposal,/## Out of Scope\n\n- Syncing history between phones\./)
  assert.match(file(files,'design.md'),/## Decisions\n\n- Use a local index[^\n]*\n- Keep 500 entries/)
  const history=file(files,'specs/reading-history/spec.md'),library=file(files,'specs/library/spec.md')
  assert.match(history,/^## Purpose\n/)
  assert.doesNotMatch(history,/Offline notice/)
  assert.match(library,/^## ADDED Requirements\n/,'an existing capability keeps its own purpose')
  assert.match(library,/The system SHALL say that the list is from this phone\.\n\n#### Scenario: Offline notice\n- \*\*WHEN\*\* the library opens offline\n- \*\*THEN\*\* a notice/)
  const tasks=file(files,'tasks.md')
  assert.deepEqual([...tasks.matchAll(/^- \[(.)\] (\d\.\d)/gm)].map(m=>m[1]+m[2]),[' 1.1',' 1.2',' 1.3',' 2.1'])
  const {exclusions,...open}=reading
  assert.match(file(draftSpec(complete(open),'x-y',new Set()),'proposal.md'),/None were stated in the approved brief\./)
})

test('every problem is reported at once, by field',()=>{
  const without=(...keys:string[])=>Object.fromEntries(Object.entries(reading).filter(([k])=>!keys.includes(k)))
  assert.deepEqual(problems(reading),[])
  assert.deepEqual(problems(without('requirements','why')),['missing why','missing requirements'])
  assert.deepEqual(problems({...reading,tasks:[],decisions:'one'}),['wrong_type decisions','empty tasks'])
  const [first,...rest]=reading.requirements
  assert.deepEqual(problems({...reading,requirements:[{...first,when:undefined,then:' '},...rest]}),
    ['missing requirements[0].when','empty requirements[0].then'])
  assert.deepEqual(problems({...reading,requirements:[first,{...first,name:'offline  HISTORY'}]}),['duplicate requirements[1].name'])
  assert.deepEqual(problems({...reading,requirements:[{...first,capability:'Reading History'}]}),['invalid_name requirements[0].capability'])
  assert.deepEqual(problems({...reading,tasks:['One\n- [x] injected','under <5 MB']}),['unsafe_text tasks[0]','unsafe_text tasks[1]'])
  assert.deepEqual(readBrief(JSON.stringify({...reading,title:'x'.repeat(201)})),{diagnostics:[{code:'too_long',field:'title',limit:200}]})
  assert.deepEqual(readBrief(JSON.stringify({...reading,tasks:Array(41).fill('x')})),{diagnostics:[{code:'too_many',field:'tasks',limit:40}]})
  assert.deepEqual(problems('{"type":"brief",'),['malformed brief'])
  assert.deepEqual(problems('{"type":"steps","items":[]}'),['malformed brief'])
  assert.deepEqual(problems('[]'),['malformed brief'])
  assert.deepEqual(problems({...reading,why:'x'.repeat(70000)}),['too_large brief'])
})

test('only the tapped card is used, and never after it was replaced',()=>{
  const old={...reading,title:'First idea'},other={...original}
  const chat=[{role:'user',text:'Plan it'},say('Here:\n'+fence(reading)),{role:'user',text:'And pictures?'},say(fence(other)),say('Anything else?')]
  assert.deepEqual(selectCard(chat,print(reading)),{body:JSON.stringify(reading)},'later replies and briefs change nothing')
  assert.deepEqual(selectCard(chat,print(old)),{diagnostics:[{code:'not_found',field:'brief'}]})
  assert.deepEqual(selectCard([{role:'user',text:fence(reading)}],print(reading)),{diagnostics:[{code:'not_found',field:'brief'}]},'the owner pasting a card is not a plan')
  assert.deepEqual(selectCard([say('```pi-ui\n'+JSON.stringify(reading))],print(reading)),{diagnostics:[{code:'not_found',field:'brief'}]},'cut off before its end')
  for(const newer of [{...reading,summary:'Changed.'},{...reading,change:'offline-history'}])
    assert.deepEqual(selectCard([...chat,say(fence(newer))],print(reading)),{diagnostics:[{code:'superseded',field:'brief'}]})
  assert.deepEqual(selectCard([...chat,say(fence(reading))],print(reading)),{body:JSON.stringify(reading)},'the same card again is the same plan')
})

test('cards survive indentation and quoting; examples inside a longer fence are not cards',()=>{
  const text='1. Plan\n\n   ```pi-ui\n   {"type":"brief",\n   "title":"A"}\n   ```\n\n> ~~~pi-ui\n> {"type":"steps"}\n> ~~~\n\n````md\n```pi-ui\n{"type":"brief"}\n```\n````\n```json\n{}\n```'
  assert.deepEqual(cards(text).map(fingerprint),[fingerprint('{"type":"brief",\n"title":"A"}'),fingerprint('{"type":"steps"}')])
  assert.ok('body' in selectCard([say(text)],fingerprint('{"type":"brief",\n"title":"A"}')))
})

test('an older phone gets the newest reply only when it holds exactly one brief',()=>{
  assert.equal(onlyCard([say(fence(reading))]),JSON.stringify(reading))
  assert.equal(onlyCard([say(fence({type:'steps',items:[]})+'\n'+fence(reading))]),JSON.stringify(reading))
  assert.equal(onlyCard([say(fence(reading)+'\n'+fence(original))]),undefined)
  assert.equal(onlyCard([say(fence(reading)),say('Fine.')]),undefined)
  assert.equal(onlyCard([say(fence(reading)),{role:'user',text:'Go'}]),undefined)
})
