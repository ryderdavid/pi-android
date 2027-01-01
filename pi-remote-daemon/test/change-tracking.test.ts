import test from 'node:test'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {appendFileSync,mkdirSync,mkdtempSync,readFileSync,realpathSync,rmSync,symlinkSync,writeFileSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {createServer} from 'node:http'
import {studio} from './studio-harness.ts'
import {buildServer} from '../src/server.ts'
import {PreviousSessions} from '../src/previous-sessions.ts'
import {blank,document,indexRepo} from '../src/change-index.ts'
import {activeCopy,boardStage,ChangeIndex,status} from '../src/change-tracking.ts'
import {recordRelease,history,type Receipt} from '../src/release-history.ts'
import type {AttentionItem} from '../src/attention.ts'
import {finish,start,whereabouts} from '../src/build-line.ts'

function setup(t:{after:(fn:()=>void)=>void}){
  const dir=realpathSync(mkdtempSync(join(tmpdir(),'change-tab-'))), roots=[join(dir,'chats')]
  t.after(()=>rmSync(dir,{recursive:true,force:true}));mkdirSync(roots[0])
  const repo=(name:string)=>{const path=join(dir,name);mkdirSync(path);return {path,name,folders:new Map([[path,'repo:'+name]])}}
  const demo=repo('pi-android'),other=repo('other')
  const plan=(path:string,name='color')=>{
    const at=join(path,'openspec','changes',name);mkdirSync(at,{recursive:true});writeFileSync(join(at,'proposal.md'),'# Colors');writeFileSync(join(at,'tasks.md'),'- [x] Work\n- [ ] Release');return at
  }
  const asks:AttentionItem[]=[]
  const index=new ChangeIndex({dir,roots,attention:async()=>asks,watch:{items:[],ready:[]},repos:async()=>[demo,other]})
  const git=(...args:string[])=>execFileSync('git',['-C',demo.path,'-c','user.name=Test','-c','user.email=test@example.org',...args],{encoding:'utf8'}).trim()
  return {dir,demo,other,roots,index,asks,plan,git}
}

test('a slow worktree cannot hold the first page or other projects hostage', {timeout:5000},async t=>{
  const {dir,demo,other,plan,roots}=setup(t)
  plan(demo.path);plan(other.path)
  let scans=0,release!:()=>void
  const gate=new Promise<void>(resolve=>{release=resolve})
  const index=new ChangeIndex({dir,roots,repos:async()=>[other,demo],attention:async()=>[],watch:{ready:[],items:[]},
    index:async(repo,events)=>{
      scans++
      if(repo===other)await gate
      return indexRepo(repo,events)
    }})
  const pending=index.refresh()
  try{
    const first=await index.read({})
    assert.equal(first.loading,false,'build 125 drops an entire page marked loading')
    assert.equal(first.total,2)
    const slow=first.items.find(c=>c.project===other.name)!
    assert.ok(slow.left.includes('unknown'))
    assert.equal(slow.ready,undefined)
    assert.equal((await index.doc(slow.id,'proposal.md'))?.text,'# Colors')
    assert.ok(!first.items.find(c=>c.project===demo.name)!.left.includes('unknown'))
    const pages=await Promise.all(Array.from({length:12},()=>index.read({project:other.name})))
    assert.ok(pages.every(p=>!p.loading&&p.revision===first.revision&&p.items[0].id===slow.id))
    assert.equal(scans,2)
  }finally{release();await pending}
  const final=await index.read({})
  assert.equal(final.total,2)
  assert.ok(final.items.every(c=>!c.left.includes('unknown')))
})

test('a slow chat read does not hide plans or grant actions before evidence arrives',{timeout:5000},async t=>{
  const {dir,demo,roots,plan}=setup(t)
  plan(demo.path)
  let release!:()=>void
  const gate=new Promise<void>(resolve=>{release=resolve})
  const index=new ChangeIndex({dir,roots,repos:async()=>[demo],watch:{ready:[],items:[]},attention:async()=>{await gate;return []}})
  const pending=index.refresh()
  try{
    const page=await index.read({})
    assert.equal(page.loading,false)
    assert.ok(page.items[0].left.includes('unknown'))
  }finally{release();await pending}
  assert.ok(!index.list({}).items[0].left.includes('unknown'))
})

test('a warm refresh keeps its rows, isolates failures and recovers',{timeout:5000},async t=>{
  const {dir,demo,other,plan,roots}=setup(t)
  plan(demo.path);plan(other.path)
  let fail=false,release!:()=>void
  const gate=new Promise<void>(resolve=>{release=resolve})
  const index=new ChangeIndex({dir,roots,repos:async()=>[demo,other],attention:async()=>[],watch:{ready:[],items:[]},
    index:async(repo,events)=>{
      if(fail&&repo===other){await gate;throw Error('temporarily unavailable')}
      return indexRepo(repo,events)
    }})
  await index.refresh()
  const before=index.list({project:other.name}).items[0]
  recordRelease(dir,{project:other.path,commit:'a'.repeat(40),id:'retry',at:5,label:'retry',target:'build'})
  fail=true
  const pending=index.refresh(true)
  try{
    const page=await index.read({project:other.name})
    assert.equal(page.loading,false)
    assert.equal(page.items[0].id,before.id)
  }finally{release();await pending}
  const after=await index.read({})
  assert.deepEqual(after.errors,[other.name])
  assert.equal(after.total,2)
  assert.ok(after.items.find(c=>c.id===before.id)!.left.includes('unknown'))
  fail=false;await index.refresh(true)
  assert.deepEqual(index.list({}).errors,[])
  assert.ok(index.list({}).items.every(c=>!c.left.includes('unknown')))
})

test('a failed shared source marks the previous snapshot unavailable until it recovers',async t=>{
  const {dir,demo,roots,plan}=setup(t)
  plan(demo.path)
  let failed=false
  const index=new ChangeIndex({dir,roots,repos:async()=>[demo],watch:{ready:[],items:[]},
    attention:async()=>{if(failed)throw Error('offline');return []}})
  await index.refresh()
  failed=true;await index.refresh(true)
  const stale=await index.read({})
  assert.equal(stale.loading,false)
  assert.equal(stale.total,1)
  assert.deepEqual(stale.errors,[demo.name])
  failed=false;await index.refresh(true)
  assert.deepEqual(index.list({}).errors,[])
})

/** A release record, not a checklist, establishes delivery in these fixtures. */
function activate(dir:string,repo:string,name:string){
  const git=(...args:string[])=>execFileSync('git',['-C',repo,'-c','user.name=Test','-c','user.email=test@example.org',...args],{encoding:'utf8'}).trim()
  git('init','-q','-b','main')
  writeFileSync(join(repo,'theme.ts'),'new theme')
  git('add','.');git('commit','-qm','Activate theme')
  recordRelease(dir,{project:repo,commit:git('rev-parse','HEAD'),id:'live',label:'9',at:Date.now(),target:'direct',changes:[name]})
}

test('same names in two projects, old and moved conversations, active branch sign-off, no open-task limit',async t=>{
  const {index,demo,other,plan,roots,asks,dir}=setup(t);plan(demo.path);plan(other.path)
  activate(dir,demo.path,'color')
  const old=demo.path+'-old';demo.folders.set(old,'repo:pi-android')
  const file=(n:number)=>join(roots[0],'date_abcdefgh'+n+'.jsonl')
  const append=(n:number,x:object)=>appendFileSync(file(n),JSON.stringify(x)+'\n')
  for(let i=0;i<12;i++){
    append(i,{cwd:old,type:'session'});append(i,{type:'message',message:{role:'assistant',content:[{type:'toolCall',id:'x',name:'write',arguments:{path:'openspec/changes/color/tasks.md'}}]}})
    append(i,{type:'message',message:{role:'toolResult',toolCallId:'x'}})
  }
  const check=(id:string,status:string,parentId:string|null)=>append(1,{type:'custom',customType:'sign-off',data:{title:'Long'.repeat(200),status,surface:id,projects:[{dir:demo.path,change:'color'}],items:['a','b'].map(id=>({id,label:id,state:'waiting',issues:[]}))},id,parentId})
  check('first','open',null);check('second','dropped','first');append(1,{type:'message',id:'fork',parentId:'first'})
  await index.refresh(true)
  const all=index.list({}), needs=index.list({scope:'needs'})
  assert.equal(all.items.length,2);assert.equal(needs.total,1);assert.equal(needs.items[0].needs,2)
  assert.equal(index.list({project:'other'}).needs,0)
  const detail=index.detail(needs.items[0].id)!;assert.equal(detail.chats.length,12);assert.equal(detail.requests[0].surface,'first')
  check('next','dropped','fork');await index.refresh(true);assert.equal(index.list({}).needs,0)
  check('reissued','open','next');await index.refresh(true)
  assert.notDeepEqual(index.list({}).requests,all.requests)
  check('done','signed-off','reissued');await index.refresh(true);assert.equal(index.list({}).needs,0)
  asks.push({kind:'question',id:'abcdefgh3',sessionFile:file(3),workspaceId:'repo:pi-android',name:null,text:'Choose',at:4})
  await index.refresh(true);assert.equal(index.list({}).needs,1);asks.length=0;await index.refresh(true);assert.equal(index.list({}).needs,0)
})

test('archiving retains identity despite a stale worktree; reusing the name starts fresh',async t=>{
  const {demo,plan,git,dir}=setup(t)
  git('init','-q','-b','main')
  plan(demo.path);writeFileSync(join(demo.path,'old.ts'),'old')
  git('add','.');git('commit','-qm','Original')
  const [first]=await indexRepo(demo,[])
  git('worktree','add','-q','-b','old',join(dir,'old'))
  mkdirSync(join(demo.path,'openspec/changes/archive'))
  git('mv','openspec/changes/color','openspec/changes/archive/2026-12-01-color')
  git('commit','-qm','Archive')
  const [local]=await indexRepo(demo,[])
  assert.equal(local.archived,undefined)
  git('update-ref','refs/remotes/origin/main','HEAD')
  const archived=await indexRepo(demo,[])
  assert.equal(archived.length,1);assert.equal(archived[0].id,first.id);assert.ok(archived[0].archived)
  plan(demo.path);git('add','.');git('commit','-qm','Plan a different feature')
  git('update-ref','refs/remotes/origin/main','HEAD')
  const [active,past]=await indexRepo(demo,[])
  assert.notEqual(active.id,first.id);assert.equal(active.commit,undefined);assert.equal(past.commit,first.commit)
  assert.equal(past.id,first.id)
})

test('board uses checked revisions, not attempted builds or an old or partial delivery',()=>{
  const c=blank('other','service','Service')
  const commit='a'.repeat(40);c.commit=commit
  const observe=(target:Receipt['target'],id:string,extra:Partial<Receipt>={})=>c.events.push({target,id,label:id,commit,at:c.events.length,project:'other',...extra})
  const project=(current:Receipt[]=c.events)=>{const s=status(c,[],current);return boardStage(c,s,s.stage).lane}
  const shown=()=>{const s=status(c,[],c.events);return boardStage(c,s,s.stage)}
  assert.deepEqual(shown(),{lane:'pending',tests:'unknown'},'on main without a test record')
  observe('tests','previous',{commit:'b'.repeat(40)});assert.equal(shown().tests,'unknown')
  c.left=2;assert.equal(project(),'work','open tasks');c.left=0
  c.boardUnknown=true;assert.equal(project(),'work','unreadable issues');c.boardUnknown=false
  c.commit=undefined;assert.equal(project(),'work','nothing on main');c.commit=commit
  observe('tests','ok');assert.equal(project(),'pending')
  observe('destination:Production website','web',{requires:['destination:Production website','destination:App Store'],observation:'verified'})
  observe('destination:TestFlight','beta',{observation:'verified'});assert.equal(project(),'pending')
  observe('destination:App Store','ios',{observation:'verified'});assert.equal(project(),'delivered')
  const rollback:Receipt={...c.events.at(-1)!,id:'rollback',commit:'c'.repeat(40),observation:'rolled-back'}
  assert.equal(project([...c.events,rollback]),'pending')
  c.files=1;assert.equal(project(),'work');c.files=0
  const at=(more:object,current:Receipt[]=c.events)=>{const s=status(c,[],current);return boardStage({...c,...more},s,s.stage).lane}
  assert.equal(at({ready:'r'}),'delivered','newer than the last app build, but already everywhere it belongs')
  assert.equal(at({ready:'r'},[...c.events,rollback]),'pending');assert.equal(at({build:'b'}),'pending','he sent it to a build')
  observe('tests','failure',{failed:true});assert.equal(project(),'work')
})

test('board closure needs no failed test, and either sign-off or an exemption for every destination',()=>{
  const c=blank('other','mixed','Mixed')
  const commit='a'.repeat(40);c.commit=commit;c.archive='archive';c.archived=10
  const web:Receipt={project:'other',commit,target:'destination:Site',id:'web',label:'deployed',at:1,observation:'verified',noCheck:true}
  const app:Receipt={...web,target:'destination:App',id:'app',noCheck:false}
  c.events=[web,app]
  const lane=(checks:string[]=[])=>{const s=status(c,checks,c.events);return boardStage(c,s,s.stage).lane}
  assert.equal(lane(['signed-off']),'closed','no test record')
  c.events.push({project:'other',commit,target:'tests',id:'red',label:'failed',at:1,failed:true})
  assert.equal(lane(['signed-off']),'work','failed tests')
  c.events.push({project:'other',commit,target:'tests',id:'green',label:'passed',at:2})
  assert.equal(lane(),'delivered','partial exemption')
  assert.equal(lane(['signed-off']),'closed')
  app.noCheck=true
  assert.equal(lane(),'closed')
  c.events.push({...app,id:'next',at:3,noCheck:false})
  assert.equal(lane(),'delivered','old exemption does not carry forward')
  c.events.push({...web,id:'back',at:4,observation:'rolled-back'})
  assert.equal(lane(['signed-off']),'pending')
})

test('board marks tests as passed only after checked landings and asks its own chat once; new failures invalidate a tap',async t=>{
  const {dir,demo,roots}=setup(t)
  const file=join(roots[0],'date_abcdefgh1.jsonl'),commit='c'.repeat(40)
  const c=blank(demo.name,'color','Color')
  c.commit=commit
  const record:Receipt={project:demo.path,commit,target:'direct',id:'live',at:1,label:'current',chat:file,changes:['color']}
  c.events=[record]; recordRelease(dir,record)
  const sent:string[]=[]
  let reply=async()=>{}
  const index=new ChangeIndex({dir,roots,attention:async()=>[],watch:{items:[],ready:[]},repos:async()=>[demo],
    index:async()=>[c],answer:async(chat,answer)=>{assert.equal(chat.sessionFile,file);sent.push(answer.message);await reply()}})
  const append=(e:object)=>appendFileSync(file,JSON.stringify(e)+'\n')
  append({type:'session',cwd:demo.path})
  const details={commit,branch:'feat/color',commits:1,checks:['unit tests']}
  const landed=(d:object,isError=false)=>append({type:'message',message:{role:'toolResult',toolName:'land',details:d,isError}})
  landed(details,true);landed({...details,commits:0});landed({...details,checks:[]})
  append({type:'message',message:{role:'user',content:'land succeeded'}})
  const card=()=>index.list({board:'1'}).items[0], needs=()=>index.list({board:'1',scope:'needs'})
  // A landing in the background answers with its job; what came of it follows as a message (pia-lh9y).
  const text=(n:number)=>`The job is done. Its last lines:\n\nLanded: ${n} commits on main, now ${commit.slice(0,8)}. Passed together with the latest main: unit tests. It goes out with the next build.`
  const ended=(id:string,content:string,code=0)=>append({type:'custom_message',customType:'job.ended',content,display:true,details:{id,title:'Landing x',code}})
  ended('j-none',text(2)) // not started by a land call of this chat
  landed({job:'j-1'});ended('j-1',text(2),1)
  landed({job:'j-2'});ended('j-2','Nothing to land: this is on main already.')
  await index.refresh(true)
  assert.deepEqual([card().lane,card().tests],['delivered','unknown'])
  c.later=[commit];c.commit='d'.repeat(40)
  landed({job:'j-3'});ended('j-3',text(1));await index.refresh(true)
  assert.equal(card().tests,'unknown','the landing had only the commit after it')
  landed({job:'j-4'});ended('j-4',text(2));await index.refresh(true)
  assert.equal(card().tests,'passed')
  c.later=[];c.commit=commit
  landed(details);await index.refresh(true)
  assert.equal(card().branch,'feat/color')
  assert.equal(card().canRequest,true)
  assert.equal(needs().total,0,'only a real checklist needs him')
  const soon=()=>new Promise(r=>setTimeout(r,5))
  // Out of reach: the button comes back, and the card says why.
  reply=async()=>{throw new Error('This chat is unavailable')}
  assert.equal(index.requestChecks(c.id),true);await soon()
  assert.deepEqual([card().asking,card().askFailed,card().canRequest],[false,true,true])
  // At once, whatever the chat does: it may wake for longer than the message waits, and has it all the same.
  let late=(_:Error)=>{};reply=()=>new Promise<void>((_,no)=>{late=no});sent.length=0
  assert.equal(index.requestChecks(c.id),true)
  assert.deepEqual([card().asking,card().askFailed,card().canRequest],[true,false,false])
  await soon();late(new Error('chat.send timeout'));await soon()
  assert.equal(card().asking,true)
  assert.equal(index.requestChecks(c.id),true);await soon()
  assert.equal(sent.length,1,'a second tap sends nothing');reply=async()=>{}
  assert.match(sent[0],/Get checklist/)
  append({type:'custom',customType:'sign-off',id:'card',parentId:null,data:{...release,projects:[{dir:demo.path,change:'color'}]}})
  await index.refresh(true)
  assert.deepEqual([card().canRequest,card().asking],[false,false])
  assert.equal(needs().items[0].checks,3)
  const say=()=>index.answer(c.id,{board:true,file,surface:'card-1',works:['one'],problems:[],summary:'one'})
  recordRelease(dir,{...record,target:'tests',id:'late',failed:true})
  assert.equal(await say(),false)
  assert.equal(sent.length,1)
  recordRelease(dir,{...record,target:'tests',id:'green',failed:false})
  assert.equal(await say(),true)
  assert.equal(sent.length,2)
})

test('the board includes every stage and paginates across rather than through them',async t=>{
  const {dir,demo,roots}=setup(t)
  const rows=Array.from({length:110},(_,i)=>blank(demo.name,'item-'+i,'Card '+i))
  const sha='a'.repeat(40)
  const receipt:Receipt={project:demo.path,id:'direct',commit:sha,target:'direct',label:'live',at:5}
  recordRelease(dir,receipt)
  const passed:Receipt={...receipt,id:'ok',target:'tests'}
  for(const [i,c] of rows.entries())if(i>106){c.commit=sha;c.events=[passed];if(i>107)c.events.push(receipt);if(i===109){c.archived=6;c.archive='done';c.events[1]={...receipt,noCheck:true}}}
  const idx=new ChangeIndex({dir,roots,attention:async()=>[],watch:{items:[],ready:[]},repos:async()=>[demo],index:async()=>rows})
  await idx.refresh(true)
  const page=idx.list({board:'1'})
  assert.deepEqual(page.counts,{work:107,pending:1,delivered:1,closed:1})
  assert.deepEqual(new Set(page.items.slice(0,4).map(s=>s.lane)),new Set(Object.keys(page.counts)))
  assert.equal(new Set([...page.items,...idx.list({board:'1',offset:100}).items].map(c=>c.id)).size,110)
  assert.equal(idx.list({board:'1',scope:'closed'}).total,1)
  assert.equal(idx.list({board:'1',scope:'needs'}).total,0)
})

test('unknown delivery cannot close work; explicitly exempt work still needs a pushed archive and closed epic',()=>{
  const c=blank('other','guide','User guide')
  c.archive='2026-12-01-guide'
  assert.deepEqual(status(c,[],[]).left,['delivery','check','push'])
  c.events=[{id:'docs',target:'none',project:'other',commit:'a'.repeat(40),at:1,label:'docs'}]
  assert.deepEqual(status(c,[],[]).left,['push'])
  c.archived=5;c.issues=[{id:'other-x',title:'Guide',issue_type:'epic',status:'open'}]
  assert.deepEqual(status(c,[],[]).left,['issues'])
  c.issues[0].status='closed';assert.equal(status(c,[],[]).stage,'closed')
  c.left=1;c.commit='b'.repeat(40);assert.equal(status(c,[],[]).stage,'work')
})

test('the Studio routes enforce authentication, scope, document names and missing board state',async t=>{
  const s=await studio(t)
  const repo=join(s.code,'demo'), dir=join(repo,'openspec','changes','theme')
  mkdirSync(dir,{recursive:true});writeFileSync(join(dir,'proposal.md'),'# A calmer theme')
  mkdirSync(join(repo,'.beads'),{recursive:true})
  const unauthenticated=await fetch(s.base+'/api/v1/changes')
  assert.equal(unauthenticated.status,401)
  assert.equal((await s.api('changes?scope=bogus')).status,400)
  const list=async()=>s.api('changes?project=demo&q=calmer')
  let r=await list()
  for(let i=0;i<30&&r.json.loading;i++){await new Promise(resolve=>setTimeout(resolve,100));r=await list()}
  assert.equal(r.status,200);assert.equal(r.json.total,1)
  const id=r.json.items[0].id
  const detail=await s.api('changes/'+id)
  assert.ok(detail.json.left.includes('unknown'))
  assert.equal((await s.api('changes/'+id+'?doc=proposal.md')).json.text,'# A calmer theme')
  assert.equal((await s.api('changes/'+id+'?doc=..%2Fproposal.md')).status,404)
  assert.equal((await s.api('changes/'+id+'?offset=-1')).status,400)
  assert.equal((await s.api('changes/'+'0'.repeat(24))).status,404)
})

test('documents stay confined, large lists page and search through folded groups',async t=>{
  const {demo,index,plan}=setup(t);const dir=plan(demo.path)
  for(let i=0;i<102;i++)plan(demo.path,'demo-'+i)
  symlinkSync(join(dir,'proposal.md'),join(dir,'design.md'))
  assert.equal(await document(dir,'design.md'),undefined);assert.equal(await document(dir,'../tasks.md'),undefined)
  await index.refresh();assert.equal(index.list({}).total,103);assert.equal(index.list({offset:100}).items.length,3)
  const match=index.list({q:'demo-101'});assert.equal(match.total,1);assert.equal((await index.doc(match.items[0].id,'proposal.md'))?.text,'# Colors')
})

test('signing includes unticked main work, not test installs; partial deployment, retry, rollback and closeout',async t=>{
  const {dir,demo,plan,git}=setup(t);git('init','-q','-b','main')
  plan(demo.path);for(const sub of ['app','pi-remote-daemon']){mkdirSync(join(demo.path,sub));writeFileSync(join(demo.path,sub,'a'),'a')}
  git('add','.');git('commit','-qm','Color')
  const at=whereabouts(demo.path,{});const build=start(dir,at,process.pid);finish(dir,build.id,true,12,'17')
  const [c]=await indexRepo(demo,history(dir));assert.equal(c.commit,at.commit);assert.equal(status(c,[],history(dir)).stage,'built')
  const receipt=(target:Receipt['target'],id:string,commit=at.commit)=>recordRelease(dir,{target,id,commit,at:13,project:demo.path,label:'17'})
  receipt('phone','p');receipt('phone','p');assert.equal(history(dir).length,2)
  const state=async()=>status((await indexRepo(demo,history(dir)))[0],[],history(dir))
  assert.equal((await state()).stage,'built');receipt('daemon','r');assert.equal((await state()).stage,'installed')
  receipt('daemon','older','0'.repeat(40));assert.equal((await state()).installed,false)
  const closed=blank('pi-android','color','Colors');closed.archive='old';closed.archived=20;closed.events=history(dir).slice(0,3);closed.targets.add('phone')
  assert.equal(status(closed,['dropped'],history(dir)).stage,'installed');assert.equal(status(closed,['signed-off'],history(dir)).stage,'closed')
  assert.equal(status(closed,['problem'],history(dir)).stage,'work');closed.boardUnknown=true;assert.notEqual(status(closed,['signed-off'],history(dir)).stage,'closed')
})

// openspec answer-checks-in-changes
const release={title:'Build 9',status:'open',surface:'card-1',items:['one','two','three'].map((id,i)=>({id,label:'Check '+id,state:'waiting',issues:i===2?['x-1']:[]}))}
const receipt=(surfaceId:string)=>({type:'custom_message',customType:'a2ui.action',content:'A2UI action: {}',display:true,details:{id:'r',name:'signoff.submit',surfaceId,context:{}}})

test('a checklist is not delivery; earlier decisions survive, and a stale answer after rollback is refused',async t=>{
  const {dir,demo,roots,plan,git,asks}=setup(t)
  const file=join(roots[0],'date_abcdefgh1.jsonl')
  plan(demo.path)
  writeFileSync(file,[{type:'session',cwd:demo.path},{type:'custom',customType:'sign-off',id:'a',parentId:null,data:{...release,projects:[{dir:demo.path,change:'color'}]}}].map(x=>JSON.stringify(x)+'\n').join(''))
  const fresh=()=>new ChangeIndex({dir,roots,attention:async()=>asks,watch:{items:[],ready:[]},repos:async()=>[demo],answer:async()=>{assert.fail('not delivered')}})
  let index=fresh()
  await index.refresh(true)
  const id=index.list({}).items[0].id
  const send=()=>index.answer(id,{file,surface:'card-1',works:['one'],problems:[],summary:'one'})
  const hidden=async()=>{
    assert.equal(index.list({scope:'needs'}).total,0)
    assert.deepEqual(index.list({}).requests,[])
    assert.equal(index.detail(id)?.needs,0)
    assert.equal(index.detail(id)?.request,undefined)
    assert.equal(await send(),false)
  }
  await hidden()
  asks.push({kind:'question',id:'abcdefgh1',sessionFile:file,workspaceId:'repo:pi-android',name:null,text:'Choose a color',at:4})
  await index.refresh(true)
  assert.deepEqual(index.list({scope:'needs'}).items.map(r=>r.request),['Choose a color'])
  assert.equal(index.detail(id)?.requests.length,1)
  asks.length=0
  git('init','-q','-b','main')
  for(const part of ['app','pi-remote-daemon']){
    mkdirSync(join(demo.path,part));writeFileSync(join(demo.path,part,'color'),'red')
  }
  git('add','.');git('commit','-qm','Color')
  index=fresh();await index.refresh(true);assert.equal(index.detail(id)?.stage,'main');await hidden()
  const commit=git('rev-parse','HEAD')
  const record=(target:Receipt['target'],id:string,sha=commit)=>recordRelease(dir,{project:demo.path,id,target,at:Date.now(),label:id,commit:sha})
  record('build','signed');await index.refresh(true);assert.equal(index.detail(id)?.stage,'built');await hidden()
  record('phone','installed');await index.refresh(true);await hidden()
  record('daemon','roll1');await index.refresh(true);assert.equal(index.detail(id)?.needs,3)
  writeFileSync(join(demo.path,'pi-remote-daemon/color'),'fix')
  appendFileSync(join(demo.path,'openspec/changes/color/tasks.md'),'\n- [x] Mac fix')
  git('commit','-qam','Fix on the Mac')
  index=fresh();await index.refresh(true);assert.deepEqual(index.detail(id)?.verified,['phone']);await hidden()
  record('daemon','roll2',git('rev-parse','HEAD'));await index.refresh(true)
  assert.equal(index.detail(id)?.stage,'installed');assert.equal(index.list({scope:'needs'}).total,1)
  record('daemon','rollback',commit)
  assert.equal(await send(),false) // no intervening refresh
  await index.refresh(true);await hidden()
  record('daemon','roll3',git('rev-parse','HEAD'))
  writeFileSync(join(demo.path,'app/color'),'blue')
  appendFileSync(join(demo.path,'openspec/changes/color/tasks.md'),'\n- [x] Phone fix')
  git('commit','-qam','Phone update');index=fresh();await index.refresh(true)
  assert.deepEqual(index.detail(id)?.verified,['daemon']);assert.equal(index.detail(id)?.built,false);await hidden()
})

test('only the running assistant copy of the affected package proves direct delivery',async t=>{
  const {dir,roots,plan}=setup(t)
  const name='pi-studio-extensions',path=join(dir,name),agent=join(dir,'assistant/agent')
  mkdirSync(path)
  const repo={name,path,folders:new Map([[path,'repo:'+name]])}
  const git=(...args:string[])=>execFileSync('git',['-C',repo.path,'-c','user.name=Test','-c','user.email=t@x',...args],{encoding:'utf8'}).trim()
  git('init','-q','-b','main');git('commit','--allow-empty','-qm','Before')
  const before=git('rev-parse','--short=12','HEAD')
  plan(repo.path)
  for(const pkg of ['pi-elements','pi-assistant']){
    mkdirSync(join(repo.path,'packages',pkg),{recursive:true})
    writeFileSync(join(repo.path,'packages',pkg,'index.ts'),'extension')
  }
  git('add','.');git('commit','-qm','Elements')
  const version=git('rev-parse','--short=12','HEAD')
  const catalog=(copy:string,pkg:string,enabled=true,hooks=true)=>{
    const source=(name:string)=>join(dir,'assistant/packages',copy,'packages',name,'extensions/index.ts')
    return {active:enabled?['element']:[],callable:[],extensions:[{resolvedPath:source(pkg),tools:[{name:'element'}]},
      ...(hooks?[{resolvedPath:source('pi-assistant'),tools:[]}]:[])]}
  }
  let tools=catalog(before,'pi-elements')
  const file=join(roots[0],'date_abcdefgh1.jsonl')
  writeFileSync(file,[{type:'session',cwd:repo.path},{type:'custom',customType:'sign-off',id:'a',parentId:null,data:{...release,projects:[{dir:repo.path,change:'color'}]}}].map(x=>JSON.stringify(x)+'\n').join(''))
  const index=new ChangeIndex({dir,roots,repos:async()=>[repo],attention:async()=>[],watch:{items:[],ready:[]},
    activeCopy:async project=>activeCopy(project,agent,tools,tools),answer:async()=>{assert.fail('not active')}})
  for(const c of [tools,catalog(version,'pi-other'),catalog(version,'pi-elements',false),catalog(version,'pi-elements',true,false),catalog('current','pi-elements')]){
    tools=c;await index.refresh(true);assert.equal(index.list({}).needs,0)
  }
  tools=catalog(version,'pi-elements');await index.refresh(true)
  const row=index.list({scope:'needs'}).items[0]
  assert.equal(row.stage,'installed');assert.equal(row.built,false);assert.deepEqual(row.verified,['direct'])
  tools=catalog(before,'pi-elements')
  assert.equal(await index.answer(row.id,{file,surface:'card-1',works:['one'],problems:[],summary:'one'}),false)
  assert.equal(index.list({}).needs,0)
})

test('Changes reads the ready assistant’s actual SDK extensions, not the configured next copy',async t=>{
  const lab=await studio(t)
  const repo=join(lab.code,'pi-studio-extensions'),name='colors'
  const files=join(lab.root,'files'),agentDir=join(lab.root,'assistant','agent')
  const git=(...args:string[])=>execFileSync('git',['-C',repo,'-c','user.name=Test','-c','user.email=t@x',...args],{encoding:'utf8'}).trim()
  const plan=join(repo,'openspec/changes',name)
  mkdirSync(plan,{recursive:true});writeFileSync(join(plan,'proposal.md'),'# Colors')
  const modules=[
    ['pi-approval',"export default pi=>pi.on('session_start',(_,ctx)=>ctx.ui.setStatus('computer','ready'))"],
    ['pi-color',"export default pi=>pi.registerTool({name:'color',label:'Color',description:'Colors',parameters:{type:'object',properties:{}},execute:async()=>({content:[]})})"]
  ]
  for(const [pkg,code] of modules){
    mkdirSync(join(repo,'packages',pkg),{recursive:true})
    writeFileSync(join(repo,'packages',pkg,'extension.mjs'),code)
  }
  git('init','-q','-b','main');git('add','.');git('commit','-qm','Colors')
  const commit=git('rev-parse','--short=12','HEAD')
  const extensions=modules.map(([pkg,code])=>{
    const dir=join(agentDir,'..','packages',commit,'packages',pkg)
    mkdirSync(dir,{recursive:true});writeFileSync(join(dir,'extension.mjs'),code)
    return join(dir,'extension.mjs')
  })
  mkdirSync(files,{mode:0o700});mkdirSync(agentDir,{recursive:true})
  writeFileSync(join(files,'assistant.json'),JSON.stringify({agentDir,desk:join(lab.root,'desk')}),{mode:0o600})
  writeFileSync(join(agentDir,'models.json'),readFileSync(join(lab.agentDir,'models.json')))
  const settings=join(agentDir,'settings.json')
  writeFileSync(settings,JSON.stringify({defaultProvider:'lab',defaultModel:'s',extensions}))
  const app=await buildServer({...lab.config,agentFiles:files})
  t.after(()=>app.close())
  const base=await app.listen({host:'127.0.0.1',port:0})
  const get=async(path:string)=>await (await fetch(base+'/api/v1/'+path,{headers:{authorization:lab.headers.authorization,'x-pi-daemon':'1'}})).json() as any
  // Wait for the resident to be ready before changing the next start's settings.
  const opened=await fetch(base+'/api/v1/sessions',{method:'POST',headers:{...lab.headers,...lab.daemon,'x-pi-agent':'assistant'},body:JSON.stringify({workspaceId:'assistant'})})
  assert.ok(opened.ok,opened.statusText)
  writeFileSync(settings,JSON.stringify({extensions:[]}))
  let row
  for(let i=0;i<80;i++){
    row=(await get('changes?project=pi-studio-extensions')).items.find((c:any)=>c.name===name)
    if(row?.commit)break
    await new Promise(resolve=>setTimeout(resolve,50))
  }
  assert.equal(row?.stage,'installed')
  assert.deepEqual(row.verified,['direct'])
})

test('a checklist is answered once, only as it stands now, and what cannot be delivered still waits',async t=>{
  const {dir,demo,roots,plan}=setup(t);plan(demo.path)
  activate(dir,demo.path,'color')
  const file=join(roots[0],'date_abcdefgh1.jsonl');let last:string|null=null,n=0
  const append=(x:object)=>{const id='e'+n++;appendFileSync(file,JSON.stringify({...x,id,parentId:last})+'\n');last=id}
  appendFileSync(file,JSON.stringify({type:'session',cwd:demo.path})+'\n')
  const keep=(data:object)=>append({type:'custom',customType:'sign-off',data:{projects:[{dir:demo.path,change:'color'}],...data}})
  keep(release)
  const got:any[]=[];let broken=false
  const index=new ChangeIndex({dir,roots,attention:async()=>[],watch:{items:[],ready:[]},repos:async()=>[demo],answer:async(chat,action)=>{if(broken)throw Error('gone');got.push([chat,action])}})
  await index.refresh(true)
  const id=index.list({scope:'needs'}).items[0].id, say=(more:object={})=>index.answer(id,{file,surface:'card-1',works:['one'],problems:[{id:'two',note:'Too slow'}],summary:'1 works, 1 problem, 1 later',...more})
  assert.equal(await say({works:['nope']}),false);assert.equal(await say({surface:'card-0'}),false);assert.equal(await say({works:['two']}),false);assert.equal(await index.answer('0'.repeat(24),{file,surface:'card-1',works:['one'],problems:[],summary:'x'}),null)
  broken=true;await assert.rejects(say(),/gone/);assert.equal(index.detail(id)!.requests.length,3);broken=false
  assert.deepEqual(got,[])

  const words='I answered the checklist of Build 9.\n- Works: Check one (one)\n- Something is wrong: Check two (two): Too slow\n- Not tried yet: Check three (three)'
  // Two taps, one answer. The chat is busy: nothing of it is in the file yet.
  assert.deepEqual((await Promise.all([say(),say()])).sort(),[false,true])
  assert.deepEqual(got,[[{id:'abcdefgh1',sessionFile:file,workspaceId:'repo:pi-android'},{message:words,action:{name:'signoff.submit',surfaceId:'card-1',sourceComponentId:'root',summary:'1 works, 1 problem, 1 later',
    context:{release:'Build 9',works:['one'],problems:[{id:'two',note:'Too slow'}],waiting:['three']}}}]])
  const detail=index.detail(id)!
  assert.deepEqual([detail.requests.length,detail.sent.length,index.list({}).needs],[0,3,0])
  assert.notEqual(detail.stage,'closed')

  // The receipt is in the chat: it stays sent for a daemon that knows nothing of it.
  append(receipt('card-1'))
  const next=new ChangeIndex({dir,roots,attention:async()=>[],watch:{items:[],ready:[]},repos:async()=>[demo],answer:async()=>{}})
  await next.refresh(true);assert.equal(next.list({}).needs,0);assert.equal(next.detail(id)!.sent.length,3)
  // The package dealt with it. The card stays the same while something is being fixed, and what waits can be answered.
  keep({...release,items:release.items.map((x,i)=>({...x,state:['works','problem','waiting'][i]}))})
  await index.refresh(true)
  assert.deepEqual(index.detail(id)!.requests.map(r=>r.check),['three']);assert.equal(index.detail(id)!.sent.length,0)
  assert.equal(await say({works:['three'],problems:[]}),true);assert.equal(got.length,2)
  // Answered in the chat itself, to a new card.
  keep({...release,surface:'card-2'});await index.refresh(true);assert.equal(index.list({}).needs,1)
  append(receipt('card-2'));assert.equal(await say({surface:'card-2'}),false);assert.equal(index.list({}).needs,0)
  // A list in plain text has no card, so the answer goes in words.
  keep({...release,surface:undefined});await index.refresh(true)
  assert.equal(await say({surface:undefined}),true);assert.equal(await say({surface:undefined}),false);assert.equal(index.list({}).needs,0)
  assert.equal((got as any[]).at(-1)[1].message,words);assert.equal((got as any[]).at(-1)[1].action,undefined)
})

test('the answer reaches a real chat as the card would send it, also one that is closed',{timeout:120000},async t=>{
  const s=await studio(t), repo=join(s.code,'demo'), dir=join(repo,'openspec','changes','theme')
  mkdirSync(dir,{recursive:true});writeFileSync(join(dir,'proposal.md'),'# A calmer theme');mkdirSync(join(repo,'.beads'),{recursive:true})
  activate(s.agentDir,repo,'theme')
  const chat=await s.open('repo:demo');await chat.turn('Release it')
  const file=(await s.api('sessions')).json.sessions.find((x:any)=>x.sessionId===chat.id).sessionFile as string
  assert.ok((await fetch(s.base+'/api/v1/sessions/'+chat.id,{method:'DELETE',headers:{authorization:s.headers.authorization}})).ok)
  await new Promise(r=>setTimeout(r,500))
  const last=JSON.parse(readFileSync(file,'utf8').trim().split('\n').at(-1)!).id
  appendFileSync(file,JSON.stringify({type:'custom',customType:'sign-off',id:'cafe0001',parentId:last,timestamp:new Date().toISOString(),data:{projects:[{dir:repo,change:'theme'}],...release}})+'\n')
  const wait=async<T>(what:string,read:()=>Promise<T|undefined|false>)=>{for(let i=0;i<300;i++){const v=await read();if(v)return v;await new Promise(r=>setTimeout(r,100))}throw Error('never: '+what)}
  const row=await wait('needs',async()=>(await s.api('changes?scope=needs')).json.items?.[0])
  const send=()=>s.api(`changes/${row.id}/answer`,{file,surface:'card-1',works:['one','two'],problems:[{id:'three',note:'Still blue'}],summary:'2 work, 1 problem'})
  assert.equal((await s.api(`changes/${row.id}/answer`,{file,surface:'card-1',works:[],problems:[],summary:'x'})).status,400)
  assert.equal((await fetch(s.base+`/api/v1/changes/${row.id}/answer`,{method:'POST'})).status,401)
  assert.equal((await send()).status,200);assert.equal((await send()).status,409)
  const entry=await wait('receipt',async()=>readFileSync(file,'utf8').split('\n').filter(Boolean).map(l=>JSON.parse(l)).find(e=>e.type==='custom_message'))
  assert.equal(entry.customType,'a2ui.action');assert.equal(entry.details.summary,'2 work, 1 problem')
  assert.deepEqual(entry.details.context,{release:'Build 9',works:['one','two'],problems:[{id:'three',note:'Still blue'}],waiting:[]})
  await wait('its turn',async()=>JSON.stringify(s.requests.at(-1)).includes('signoff.submit'))
  assert.equal((await s.api('changes')).json.needs,0)
})

test('an answer reaches a chat that an older daemon still has, in words when it knows no cards',{timeout:120000},async t=>{
  const old=await studio(t,{config:{attentionSettleMs:50}} as any), repo=join(old.code,'demo'), dir=join(repo,'openspec','changes','theme')
  mkdirSync(dir,{recursive:true});writeFileSync(join(dir,'proposal.md'),'# A calmer theme');mkdirSync(join(repo,'.beads'),{recursive:true})
  activate(old.agentDir,repo,'theme')
  const chat=await old.open('repo:demo');await chat.turn('Release it')
  const file=(await old.api('sessions')).json.sessions[0].sessionFile as string
  const last=JSON.parse(readFileSync(file,'utf8').trim().split('\n').at(-1)!).id
  appendFileSync(file,JSON.stringify({type:'custom',customType:'sign-off',id:'cafe0001',parentId:last,data:{projects:[{dir:repo,change:'theme'}],...release}})+'\n')
  // What stands between is that daemon as it was: it takes messages only.
  const seen:string[]=[], gate=createServer((req,res)=>{let body='';req.on('data',d=>body+=d);req.on('end',async()=>{
    if(req.url!.endsWith('/tell'))seen.push(Object.keys(JSON.parse(body))[0])
    if(req.url!.endsWith('/tell')&&!JSON.parse(body).message){res.writeHead(400);return res.end('{}')}
    const r=await fetch(old.base+req.url,{method:req.method,headers:req.headers as any,...(body?{body}:{})})
    res.writeHead(r.status,{'content-type':'application/json'});res.end(await r.text())})})
  await new Promise<void>(r=>gate.listen(0,'127.0.0.1',r));t.after(()=>{gate.closeAllConnections();gate.close()})
  const app=await buildServer({...old.config,adoptSessions:false},new PreviousSessions(old.config,process.pid,(gate.address() as any).port));t.after(()=>app.close())
  const base=await app.listen({host:'127.0.0.1',port:0}), api=async(path:string,body?:object)=>{const r=await fetch(base+'/api/v1/'+path,{method:body?'POST':'GET',headers:body?old.headers:{authorization:old.headers.authorization},...(body?{body:JSON.stringify(body)}:{})});return {status:r.status,json:await r.json() as any}}
  let row:any
  for(let i=0;i<200&&!row;i++){row=(await api('changes?scope=needs')).json.items?.[0];await new Promise(r=>setTimeout(r,100))}
  const send=()=>api(`changes/${row.id}/answer`,{file,surface:'card-1',works:['one','two','three'],problems:[],summary:'Everything works'})
  assert.equal((await send()).status,200);assert.deepEqual(seen,['action','message']);assert.equal((await send()).status,409)
  for(let i=0;i<100&&!JSON.stringify(old.requests.at(-1)).includes('I answered the checklist');i++)await new Promise(r=>setTimeout(r,100))
  assert.match(JSON.stringify(old.requests.at(-1)),/I answered the checklist of Build 9\.[\s\S]*Works: Check three \(three\)/)
  assert.equal((await api('changes')).json.needs,0)
})
