// A throwaway daemon for the side conversations of the assistant's specialists (openspec assistant-crew): real chat
// processes, a scripted model and a crew that is made up. For CrewLiveTest and for looking at it on a phone.
//
//   node scripts/crew-lab.ts [port]        LAB_CREW=<folder with crew.json, <id>.md and artwork/> shows that crew instead
//   LAB_CHATS=1   saved coding chats in three projects, new and old, for the list in Coding (openspec app-tabs D6)
//   LAB_CARDS=1   the chats of the board chat-cards: "where is <words>" finds one and shows its card (openspec chat-cards)
//   LAB_REPORTS=<folder with <id>.md>   "show <id>" brings back that text as the report of that specialist
//
// In his chat: "night" → one specialist works for a while and reports with a card · "both" → two at once, and he goes on with
// the results · "ask" → a specialist needs an answer · "allow" → one asks for permission · "fail" → one cannot work
import { chmodSync, cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { studio } from '../test/studio-harness.ts'

const ends:(()=>unknown)[]=[], port=Number(process.argv[2]??4297)
const PACKAGE=`export default pi => { pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))
  pi.registerTool({ name:'mail_read', label:'m', description:'m', parameters:{type:'object',properties:{}}, execute:async(_i,_p,signal,_u,c)=>({content:[{type:'text',text:'answer: '+await c.ui.confirm('Run this in his computer?','python3 plan.py --site club',{signal})}],details:{}}) })
  pi.registerTool({ name:'notes', label:'n', description:'n', parameters:{type:'object',properties:{}}, execute:async()=>{ await new Promise(r=>setTimeout(r,Number(process.env.LAB_SLOW??5000))); return {content:[{type:'text',text:'Looked.'}],details:{}} } }) }`
const l=await studio({after:f=>ends.push(f)},{assistant:{times:{pauses:[0,50,50],steadyMs:60_000,readyMs:20_000,lockMs:100},extension:PACKAGE},config:{port}} as any)
const crew=join(l.assistantDir,'crew'), from=process.env.LAB_CREW
mkdirSync(crew,{mode:0o700})
const members=[{id:'maple',name:'Maple',role:'Gardens',when:'Plants.'},{id:'reed',name:'Reed',role:'Boats',when:'Boats.'}]
writeFileSync(join(l.assistantDir,'access.json'),'{}',{mode:0o600})
if(from){
  cpSync(from,crew,{recursive:true,filter:f=>!/artwork|tools/.test(f.slice(from.length))})
  const art=join(from,'artwork'), to=join(l.root,'files','agent-artwork')
  if(existsSync(art)){ cpSync(art,to,{recursive:true}); if(existsSync(join(to,'captain'))){ cpSync(join(to,'captain'),to,{recursive:true}); rmSync(join(to,'captain'),{recursive:true}) } }
} else { writeFileSync(join(crew,'crew.json'),JSON.stringify({members})); for(const m of members)writeFileSync(join(crew,m.id+'.md'),'You know '+m.role) }
const roster=JSON.parse(readFileSync(join(crew,'crew.json'),'utf8')).members as {id:string,name:string}[]
for(const f of ['crew.json',...roster.map(m=>m.id+'.md')])chmodSync(join(crew,f),0o600)
// Something to read under what it remembers.
for(const m of roster.slice(0,2)){ mkdirSync(join(crew,m.id),{recursive:true,mode:0o700}); writeFileSync(join(crew,m.id,'notebook.jsonl'),['The north gate opens at 5 PM.','The big bag stays in the car.'].map((fact,i)=>JSON.stringify({at:`2026-12-2${i+1}T18:00:00.000Z`,fact})).join('\n')+'\n',{mode:0o600}) }
const said=(m:any)=>typeof m.content==='string'?m.content:(m.content??[]).map((c:any)=>c.text??'').join('')
const card='```pi-ui\n{"type":"steps","title":"Saturday","items":[{"label":"Leave at 3:30 PM","state":"todo"},{"label":"Dark at 6:52 PM","state":"todo"},{"label":"Pack up by 1:00 AM","state":"todo","detail":"High cloud moves in"}]}\n```'
const REPORT=`**Go.** Saturday is clear until about 1 AM, with almost no wind.\n\nBoth forecasts agree, as of 6 PM today. The target stands above 40° from 7:10 PM, and the moon rises after you have packed.\n\n${card}\n\nI would look again on Friday at noon: if high cloud arrives before 11 PM, stay home.`
const start=(i:number,title:string,goal:string,more={})=>({tool:{name:'crew',args:{action:'start',who:roster[i%roster.length].id,title,goal,context:'He has one free evening. The club site is about an hour away.',answer:'A clear yes or no, then the plan for the evening.',...more}}})
l.scripts((r:any)=>{
  // The owner changes the team (openspec assistant-team): "impossible" cannot be done, anything else becomes a rule at the end.
  if(said(r.messages[0]).startsWith('You write the instructions')){
    const asked=JSON.parse(said(r.messages.filter((m:any)=>m.role==='user')[0]))
    if(/impossible/i.test(asked.wish??''))return {text:'{"cannot":"Sending mail stays with him."}',slowMs:600}
    if(asked.present){ const line=asked.present.text.split('\n').findLast((x:string)=>x.trim().length>20&&asked.present.text.split(x).length===2)??''
      return {text:JSON.stringify({edits:[{old:line,new:line?'- Look at what the family has planned before you suggest a day.':''},{old:'',new:'- At most 100 words beside cards.'}]}),slowMs:2500} }
    return {text:JSON.stringify({role:'Trips and routes',when:'Trips: routes, campsites, permits, what to pack.',text:`# Your work: trips\n\nYou are bold and well prepared.\n\n- Check the road and the weather for the day itself.\n- Name one way out if it goes wrong.`}),slowMs:2500}
  }
  const talk=r.messages.filter((m:any)=>m.role!=='system'&&m.role!=='developer'), last=talk.at(-1), users=talk.filter((m:any)=>m.role==='user'), brief=users.find((m:any)=>said(m).startsWith('Work from'))
  const calls=talk.slice(talk.lastIndexOf(users.at(-1))).filter((m:any)=>m.role==='tool').length
  if(brief){
    const all=said(brief), newest=said(users.at(-1))
    if(newest!==all)return calls===0&&/slow/i.test(newest)?{tool:{name:'notes',args:{}}}:{text:/north/i.test(newest)?'Then it is the north gate, and the plan holds.\n\nIt opens at 5 PM.':'The narrow filter: the moon is out of the way, but the town is not.',slowMs:700}
    const kept=/SHOW ([a-z0-9-]+)/.exec(all)?.[1]
    if(kept)return {text:readFileSync(join(process.env.LAB_REPORTS!,kept+'.md'),'utf8')}
    if(all.includes('ASK'))return {text:'Do you mean the north gate or the south gate?'}
    if(all.includes('ALLOW'))return calls?{text:'The plan is ready.'}:{tool:{name:'mail_read',args:{}}}
    if(calls===0)return {tool:{name:'notes',args:{}}}
    return {text:all.includes('SECOND')?'The small one is enough, and it is in stock.':REPORT}
  }
  const what=said(users.at(-1)??{})
  if(what.includes('Do it now.'))return {text:'Both are in: go on Saturday, and take the small one with you. Shall I put it on your calendar?'}
  // Any chat finds another one, and answers with its card.
  if(/^where /i.test(what))return last.role==='tool'?{text:'Here it is.\n\n'+(/```a2ui[\s\S]*?```/.exec(said(last))?.[0]??said(last))}:{tool:{name:'find_chat',args:{query:what.replace(/^where (is|was|are)/i,'')}}}
  if(/^carry on/i.test(what))return {text:'It is on main now, and all checks passed.',slowMs:9000}
  const shown=/^show ([a-z0-9-]+)/.exec(what)?.[1]
  if(shown&&last.role!=='tool')return start(roster.findIndex(m=>m.id===shown),'A kept report','SHOW '+shown)
  if(last.role==='tool'&&!(/both/i.test(what)&&calls<2))return {text:/both/i.test(what)?'Two of the crew are on it.':`${roster[/ask|allow/i.test(what)?1%roster.length:0].name} is looking at that.`}
  if(/both/i.test(what))return calls===0?start(0,'Saturday at the club site','Is Saturday worth the drive?',{then:'compare'}):start(2,'Which power bank','Which power bank lasts the night? SECOND',{then:'compare'})
  if(/night/i.test(what))return start(0,'Saturday at the club site','Is Saturday worth the drive, and what should he photograph?')
  if(/ask/i.test(what))return start(1,'The way in','Which entrance is open that evening? ASK')
  if(/allow/i.test(what))return start(1,'A plan for the day','Plan the day. ALLOW')
  // A coding chat that is at work for a while.
  if(/take your time/i.test(what))return {text:'That took a while.',slowMs:25_000}
  return {text:'Good evening.'}
})
if(process.env.LAB_CHATS){
  const code=join(l.root,'code'), to=join(l.root,'agent','sessions'); mkdirSync(join(code,'garden-planner'),{recursive:true}); mkdirSync(to,{recursive:true})
  for(const [project,title,days] of [['demo','Even gaps in the details',0.05],['demo','Notes open without the ending',2],['other','The keyboard lags on the first letter',0.2],['other','Fewer stories, better ones',12],
    ['garden-planner','Beds by season',1],['garden-planner','Print the plan',20],...['Read the calendar once','A quieter search','Links open in the right place','Pictures in the side chat','Undo for a wrong tap','Shorter names','The tide table','Where the time goes'].map((t,i)=>[['demo','other','garden-planner'][i%3],t,1.5+i/2]),['demo','A first sketch of the list, with a title that does not end where it should',30]] as [string,string,number][]){
    const id=randomUUID(), ms=Date.now()-days*86_400_000, at=new Date(ms).toISOString(), message=(n:number,m:object)=>({type:'message',id:id.slice(0,7)+n,parentId:n?id.slice(0,7)+(n-1):null,timestamp:at,message:{timestamp:ms,...m}})
    writeFileSync(join(to,at.replace(/[:.]/g,'-')+'_'+id+'.jsonl'),[{type:'session',version:3,id,timestamp:at,cwd:join(code,project)},message(0,{role:'user',content:[{type:'text',text:title}]}),
      message(1,{role:'assistant',api:'openai-completions',provider:'lab',model:'s',usage:{input:1,output:1,cacheRead:0,cacheWrite:0,totalTokens:2,cost:{input:0,output:0,cacheRead:0,cacheWrite:0,total:0}},stopReason:'stop',content:[{type:'text',text:'Done.'}]})].map(x=>JSON.stringify(x)+'\n').join(''))
  }
}
if(process.env.LAB_CARDS)(await import('./cards-seed.ts')).seedCards(l as any)
process.kill(l.assistantPid(),'SIGKILL')
console.log(JSON.stringify({base:l.base,token:l.config.bearerToken}))
for(const signal of ['SIGINT','SIGTERM'] as const)process.once(signal,async()=>{ for(const f of ends)await f(); process.exit(0) })
