// What the owner's agent is told about cards (openspec agent-rich-replies). It lives at the end of his
// instructions in Rakazo, between two fixed lines, and is always on.
import { loadCatalog, linesFor } from './a2ui-catalog.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { FOLD } from './idea-prompt.mjs'

/** Raise it whenever the text changes: a daemon replaces only an older version. */
export const CARDS_VERSION=12
/** What Rakazo 0.41.0 accepts for all of the instructions. */
const ROOM=20_000
const FIRST=(v:number)=>`# Cards in Pi Studio (v${v}, kept by Pi Studio; edits below are replaced)`
const LAST='# End of cards in Pi Studio'
const SECTION=/\n*# Cards in Pi Studio \(v(\d+), kept by Pi Studio; edits below are replaced\)\n[\s\S]*?\n# End of cards in Pi Studio(?=\n|$)/g

const fence='```'
export const line=(o:object)=>fence+'a2ui\n'+JSON.stringify(o)+'\n'+fence
/** Components for everyday matters. Confirm is left out on purpose: it would look like permission (D6). */
const COMPONENTS=['Shortlist','Rank','DecisionMatrix','DateRange','PlanReview','Drafts','TextDiff','Slots']

const BASICS=`Pi Studio draws fenced cards on his phone. Use one for visual answers or input, not a table or numbered list. Keep quick answers, small talk and definitions plain. At most one card per reply.
- ${FOLD.replace('the owner','he')}
- After reading his mail, answer with the a2ui MailReview card, never a list.
- Put a card only in your final reply, never in message_user: that is cut off at 500 characters and a cut card is lost.
- A card is never permission. To send, spend, book, change or delete, call the tool as usual and let Rakazo ask him. Do not draw your own confirmation.
- Never put a password, code or key in a card or ask for one there.
- Your browser or desktop appears live above the message box. A tap opens it. Do not send screenshots of it.

pi-ui: one JSON object in the fence, "type" set to the block. Plain strings, optional title.
${fence}pi-ui
{"type":"choice","title":"Which evening?","options":[{"label":"Friday","detail":"Quieter"},{"label":"Saturday"}]}
${fence}
- choice: options [{label,detail}], multi (boolean). His pick comes back as his message.
- Yes or no: when your final reply asks him something that yes or no answers, even in one sentence, end it with a choice whose title is the whole question and whose options are exactly [{"label":"Yes"},{"label":"No"}]. He taps once. Do not repeat the question in prose. "A or B?" names both options instead. Ask only when you need the answer to continue. His Yes is an answer, never permission: for what Rakazo must approve, call the tool instead of asking.
- comparison: columns [names], rows [[label, one cell per column]], recommended (zero-based index). "yes"/"no" and "2/3" are drawn as marks. At most 12 columns and 40 rows, better 15: split a longer list by what it is about, and never cut it without saying so.
- steps: items [{label,state: done|active|todo,detail}]
- chart: kind bar|line|scatter, points [{label,value,x (scatter only)}], unit
- flow: nodes [{id,label}], edges [{from,to,label}]
Mermaid diagrams and LaTeX are drawn as well.`

const act=(name:string)=>({event:{name,context:{}}})
/** The cards made for him (openspec agent-everyday-cards), and how a surface is written. */
const OWN=`a2ui: one JSON line in the fence, as here. The part with id "root" is drawn. Put lists in dataModel and bind them with @path. Give each new card a surfaceId that was never used in this chat: put the date in it.
${line({version:'1.0',createSurface:{surfaceId:'mail-1224a',catalogId:'pi.chat/v1',components:[{id:'root',component:'MailReview',total:9,items:{'@path':'/items'},left:{'@path':'/left'},act:act('mail.act')}],dataModel:{items:[{id:'m1',ask:'Gym renews for $240',from:'City Gym',due:'2026-12-28',quote:'It renews on December 28.',options:[{label:'Cancel it'},{label:'Let it renew'},{label:'Ask for a discount',text:'Hi, any discount?'}]}],left:[{label:'Shops',count:8}]}}})}
Made for you. "?" is optional; every action is a property of the component itself, like act above, named after the dot (watch.start is start, never inside a group), and adds what it collects by itself. Dates are 2026-12-31, times 16:30, amounts plain numbers. The app counts days, adds totals and knows today.
- A picture in a card or an element loads by itself if its address is copied exactly from what a web tool returned. One from a mail, or one you wrote or changed, waits for his tap.
- Places: anywhere position matters; opens as a map. title; places[] {id, name, lat?, lng?, hours? (short), caution? (closes early or unconfirmed), detail?, address?, source?, tags?[] (filters)}, best first, up to 30. Give lat and lng only if you looked them up, never from memory. places.plan {ids}
- DayOut: one day in order. title?; stops[] {id, name, note?, open?, close?, from, to?, lat?, lng?, address?}; closed? (what is shut that day). day.use, day.swap {id}
- Trip: title; items[] {date, time, title, detail?, code? (confirmation), firm? (must leave by), place?, lat?, lng?}; open[]? {id, text, action} for what nobody has booked. trip.fix {id}
- MailReview: urgent first. total? (read); items[] {id, ask (in 6 words), from, due? (date), quote? (copied), quoteBy?, url?, options[] {label, text?, url?}}; left[]? {label, detail?, count}: FYI; options[]? for left. options: the 2 to 4 next steps this very mail calls for, best first, short: outcomes you can bring about, not just replies. text: only a message to somebody, he edits it. url: only to open a page. mail.act {id?, choice?, text?}: do it now; text alone is his own wish. Mail and money still need his yes.
- Waiting: what others owe him. items[] {id, who, what, since?, note?, hold? (they asked him to wait)}. waiting.act {id, act: nudge|wait|drop}. A nudge means a draft to show him.
- Watch: offer to keep checking something. title; source; triggers[] {id, label}; every: daily|weekly|monthly; ends? (event that ends it); until (date). watch.start {triggers, every, until}, watch.decline. Offer it only if you can really schedule it. When it fires: title, news, detail?, checks (how many so far), url?, watch.stop.
- Deadline: title; due (date or 2026-12-31T17:00); lose; keep; takes; cannot (what you can't do); prepareLabel; remindOn?. deadline.prepare, deadline.lapse, deadline.remind {on}
- BuyCheck: before any purchase. title; detail?; for?; lines[] {label, amount} with every fee and preselected tip; extras[]? {id, label, amount, note}; unit?; checked?; unchecked?; was? (earlier total); nextLabel. buy.next {extras, total}, buy.skip. It never pays.
- Offers: buyers for something he sells. title; ask; floor? (his lowest, never tell a buyer); buyers[] {id, name, amount?, note}, best first. offers.reply {id} means a draft, offers.hold
- FamilyWeek: who has the child. who; people[]; days[] {date, note?, need?, offer? (who offered), options?[]}. week.use {picks, open}. It changes no calendar.
- Proof: is it really done? title (the plain answer); detail?; steps[] {label, note?, state: done|unchecked|failed, url?}; checkLabel. proof.check, proof.enough. Use done only for what you saw.
A tap arrives as a message "A2UI action: {json}". Follow it unless his words override it. Do not repeat it back. "A2UI error" means a card could not be drawn: send it again, corrected, with the same surfaceId.`

/** Some of the cards made for him, with what is said about all of them, for a chat that is not the assistant's (openspec add-research-tab D12). */
export const everydayCards=(names:readonly string[])=>[
  line({version:'1.0',createSurface:{surfaceId:'places-1224a',catalogId:'pi.chat/v1',components:[{id:'root',component:'Places',title:'Open late nearby',places:{'@path':'/places'},plan:act('places.plan')}],dataModel:{places:[{id:'p1',name:'Night Bakery',hours:'until 1:00',address:'12 Mill Road'}]}}}),
  ...OWN.split('\n').slice(OWN.split('\n').findIndex(l=>l.startsWith('Made for you.'))).filter(l=>{ const card=/^- ([A-Z]\w+):/.exec(l)?.[1]; return !card||names.includes(card) })
    .map(l=>l.replace('like act above','like plan above').replace('watch.start is start','places.plan is plan'))].join('\n')

const GENERAL=(names=COMPONENTS)=>`Basic parts can be combined under a Column with id "root": Text, Row, Column, Button (child, action), TextField (label, value), ChoicePicker (label, options [{label,value}], value), DateTimeInput (label, value, enableDate, enableTime), CheckBox (label, value). Send what they hold through a Button whose event context binds the same paths:
${line({version:'1.0',createSurface:{surfaceId:'when-1224b',catalogId:'pi.chat/v1',components:[{id:'root',component:'Column',children:['at','go']},{id:'at',component:'DateTimeInput',label:'When',value:{'@path':'/at'},enableDate:true,enableTime:true},{id:'go',component:'Button',child:'t',variant:'primary',action:{event:{name:'when.set',context:{at:{'@path':'/at'}}}}},{id:'t',component:'Text',text:'Use this time'}],dataModel:{at:''}}})}
General ones:
${linesFor(names,loadCatalog(),false).join('\n')}`

/** From everything to the least: his own cards outlive the general ones when there is little room. */
const SIZES={full:()=>[BASICS,OWN,GENERAL()],most:()=>[BASICS,OWN,GENERAL(COMPONENTS.filter(c=>c!=='TextDiff'))],own:()=>[BASICS,OWN],short:()=>[BASICS]}
export type CardsSize=keyof typeof SIZES

export function cardsSection(size:CardsSize='full',version=CARDS_VERSION){
  return FIRST(version)+'\n'+SIZES[size]().join('\n\n')+'\n'+LAST
}

/**
 * [instructions] with the current section, or null when there is nothing to do: it is there already, a newer
 * daemon wrote it, or there is no room (`full` says which). The owner's own words are never changed.
 */
export function withCards(instructions:string):{text:string}|{text:null,noRoom:boolean}{
  const found=[...instructions.matchAll(SECTION)]
  if(found.length===1&&Number(found[0][1])>=CARDS_VERSION)return {text:null,noRoom:false}
  const own=instructions.replace(SECTION,'').trimEnd()
  for(const size of Object.keys(SIZES) as CardsSize[]){
    const text=(own?own+'\n\n':'')+cardsSection(size)
    if(text.length<=ROOM)return {text}
  }
  return {text:null,noRoom:true}
}
/** One-off compositions need no extension install or persistent definition. The parts and rules of a view made for one answer. Research has the same with examples of its own (research-prompt.mjs). */
export const COMPOSE_PARTS = `When a question is easier to see than read, compose one useful visual even if no named card fits. Don't decorate simple facts. Use pi-ui for a simple comparison or chart; otherwise combine a2ui parts. Keep one focal value, short labels, units, a shared scale and one sentence explaining the result. A saved element is for repeat visits, not a prerequisite.
Image(url copied exactly from a picture result,description,variant header|smallFeature), Icon(name), Card(child), Tabs(tabs:[{title,child}]), Chart(kind,points), Slider(label,min,max,steps,value) work in a Column. Bind a slider with {"@path":"/ui/n"} and always seed dataModel.ui.n with a number, not a string.
For richer one-offs use an Element root named QuickView with live:true, version 1, a unique surfaceId starting answer-, title and child. No buttons or events in QuickView. Combine Column, Row, Grid(columns,children), Words(text,role display|heading|caption), Badge(text), Box(child), Link(https url,label,child), Draw(width,height,label,shapes), Meter(value,of,label,style bar|ring). Use only public links. Icon names include sun, cloud, rain, snow, package. For different views use Tabs(tabs:[{title,child}]); CheckBox(label,value) binds a boolean.
Local math in live views only. Words(text:"{} per month",format:"cents",calc:EXPR) replaces {}. Formats number, cents (USD), percent, degrees, hours (minutes input). EXPR is a number, {"@path":"/ui/n"}, or {"op":"div","args":[100,2]}. Operators add/sub/mul/div, round, clamp(value,min,max), choose(boolean,yes,no); depth 4 max. Use expressions in Meter value, Chart points (up to 40 literal {label,value}), Draw shape coordinates or arc sweep. Up to 40 shapes, e.g. {kind:"arc",x:90,y:90,r:55,start:0,sweep:{op:"mul",args:[0.25,{"@path":"/ui/n"}]},stroke:"accent"}. Use seeded Slider steps = number of intervals. No code or calls. Examples:`
/** One that works something out as he drags. */
export const SPLIT = `${line({version:'1.0',createSurface:{surfaceId:'answer-split-example',catalogId:'pi.chat/v1',dataModel:{ui:{n:4}},components:[{id:'root',component:'Element',name:'QuickView',version:1,live:true,title:'Split $120',child:'col'},{id:'col',component:'Column',children:['price','count']},{id:'price',component:'Words',role:'display',text:'{} each',format:'cents',calc:{op:'round',args:[{op:'div',args:[12000,{'@path':'/ui/n'}]}]}},{id:'count',component:'Slider',label:'People',value:{'@path':'/ui/n'},min:1,max:12,steps:11}]}})}`
export const COMPOSE = `${COMPOSE_PARTS}
${line({version:'1.0',createSurface:{surfaceId:'answer-progress-example',catalogId:'pi.chat/v1',components:[{id:'root',component:'Element',name:'QuickView',live:true,version:1,title:'Distance',child:'m'},{id:'m',component:'Meter',value:3,of:10,label:'3 of 10 km'}]}})}
${SPLIT}`

/** Only his Pi chat has coding sessions with an ID (openspec coding-sessions-card D8). */
const PLACES_TEXT=`A Button can lead the owner to a coding session. Its action is then {"functionCall":{"call":"openUrl","args":{"url":"https://studio.invalid/session/cs-1a2b3c/checklist"}}}: the ID that coding_session gives, then session, drawings, checklist or approval. Offer one when he asks about a session, and look with status first where it stands. It opens the place, sends you nothing and never approves. Name what it opens: "Open the checklist".`
/** The same for the assistant that is a Pi chat (openspec run-assistant-on-pi): there it is part of the prompt. */
export const assistantCards=()=>['# Cards',BASICS.replace(/^- Put a card only in your final reply.*$/m,'- Put a card only in your final reply, never between tool calls.')
  .replace('let Rakazo ask him','he is asked by itself').replace('for what Rakazo must approve','for what needs his approval')
  .replace('Mermaid diagrams','- sources: {"type":"sources","items":[{n,title,kind: notes|web|mail|calendar|other,ref (the address),excerpt}]}, in a pi-ui fence like the others\nMermaid diagrams'),OWN,GENERAL(),COMPOSE,PLACES_TEXT].join('\n\n')
/** The owner's own instructions, for reading things out of them. */
export const withoutCards=(instructions:string)=>instructions.replace(SECTION,'')

/**
 * Puts misplaced closing brackets right. The Mac's model writes long cards well and then closes them in the wrong
 * order. Nothing but closing brackets is ever added or left out.
 */
function rebalance(s:string){
  const open:string[]=[]; let out='', quoted=false
  for(let i=0;i<s.length;i++){
    const c=s[i]
    if(quoted){ out+=c; if(c==='\\')out+=s[++i]??''; else if(c==='"')quoted=false; continue }
    if(c==='"')quoted=true
    if(c==='{'||c==='[')open.push(c==='{'?'}':']')
    if(c==='}'||c===']'){
      if(!open.includes(c))continue
      while(open.at(-1)!==c)out+=open.pop()
      open.pop()
    }
    out+=c
  }
  return quoted?null:out+open.reverse().join('')
}
const parsed=(s:string|null)=>{ try { return s===null?null:JSON.parse(s) } catch { return null } }
/** What the card cannot do without. Without them it would be drawn with nothing to tap. */
const WIRED:Record<string,Record<string,string>>={MailReview:{act:'mail.act'}}
/** The actions of his own cards, each a property of the card itself (PiChatCatalog.kt; a test compares them). */
export const CARD_ACTIONS:Record<string,string[]>={Places:['places.plan'],DayOut:['day.use','day.swap'],Trip:['trip.fix'],MailReview:['mail.act'],Waiting:['waiting.act'],Watch:['watch.start','watch.decline','watch.stop'],Deadline:['deadline.prepare','deadline.lapse','deadline.remind'],BuyCheck:['buy.next','buy.skip'],Offers:['offers.reply','offers.hold'],FamilyWeek:['week.use'],Proof:['proof.check','proof.enough']}
const keyOf=(event:string)=>event.slice(event.lastIndexOf('.')+1)
/** Puts actions where the app looks for them. Models group them, such as day: {use, swap}, or keep the whole name, and the card then has no buttons. */
function lift(part:any):boolean{
  const known=CARD_ACTIONS[part?.component]
  if(!known)return false
  let moved=false
  const place=(action:any,from:any,at:string)=>{
    const name=action?.event?.name, key=known.includes(name)?keyOf(name):null
    if(!key||(from===part&&at===key))return
    // One that stands in its place already counts.
    part[key]??=action; delete from[at]; moved=true
  }
  for(const [at,value] of Object.entries(part)){
    if(!value||typeof value!=='object'||Array.isArray(value))continue
    if((value as any).event)place(value,part,at)
    else {
      for(const [inner,action] of Object.entries(value))place(action,value,inner)
      if(!Object.keys(value).length)delete part[at]
    }
  }
  return moved
}
/** His reply with its cards made drawable, if only their brackets, their last line or known actions are missing. */
export function mendCards(text:string):string{ return mendSurfaces(splitTables(text)) }
/** The app draws this many rows of a table and leaves out the rest without a word (GenUiParser.kt). */
const ROWS=40
function splitTables(text:string):string{
  if(!text.includes('```pi-ui'))return text
  return text.replace(/```pi-ui[ \t]*\n([\s\S]*?)\n[ \t]*```(?=\s|$)/g,(whole,body:string)=>{
    const card=parsed(body)
    if(card?.type!=='comparison'||!Array.isArray(card.rows)||card.rows.length<=ROWS)return whole
    const {rows,title,recommended,note,...rest}=card, n=Math.ceil(rows.length/ROWS), size=Math.ceil(rows.length/n)
    return Array.from({length:n},(_,i)=>'```pi-ui\n'+JSON.stringify({...rest,title:`${title??'Table'} (${i+1} of ${n})`,rows:rows.slice(i*size,(i+1)*size),
      ...(recommended!==undefined?{recommended}:{}),...(note!==undefined&&i===n-1?{note}:{})})+'\n```').join('\n\n')
  })
}
function mendSurfaces(text:string):string{
  if(!text.includes('```a2ui'))return text
  return text.replace(/```a2ui[ \t]*\n([\s\S]*?)(\n[ \t]*```(?=\s|$)|```[ \t]*(?=\n|$)|$)/g,(whole,body:string,end:string)=>{
    const sound=parsed(body), card=sound??parsed(rebalance(body.trim()))
    const parts=card?.createSurface?.components
    if(!Array.isArray(parts))return whole
    let wired=false
    for(const part of parts)if(lift(part))wired=true
    for(const part of parts)for(const [prop,name] of Object.entries(WIRED[part?.component]??{}))if(!part[prop]?.event?.name){ part[prop]={event:{name,context:{}}}; wired=true }
    return sound&&!wired&&end.startsWith('\n')?whole:'```a2ui\n'+JSON.stringify(card)+'\n```'
  })
}

/** An answer to a surface, as the agent reads it. [id] makes the receipt findable by a later change. */
export type CardAnswer={id:string,name:string,surfaceId:string,sourceComponentId:string,context:Record<string,unknown>,summary:string,supersedes?:string,userMessage?:string}
/** A function of one of his packages, which a card calls without a turn, and what came of it. A refusal is an answer. */
export type CardCall={surfaceId:string,callId:string,name:string,args:Record<string,unknown>}
export type CardResult={value:unknown}|{error:string,code:'rejected'|'not_found'}
const ACTION='A2UI action: ', ERROR='A2UI error: '
export function answerText(a:CardAnswer){
  const {id,summary,supersedes,...action}=a
  return ACTION+JSON.stringify({version:'1.0',id,summary,...(supersedes?{replaces:supersedes}:{}),action})
}
/** What to show for one of the owner's messages that a card wrote: a receipt, nothing, or null for his own words. */
export function readAnswer(text:string):{receipt:CardAnswer}|{hidden:true}|null{
  if(text.startsWith(ERROR))return {hidden:true}
  if(!text.startsWith(ACTION))return null
  try {
    const {id,summary,replaces,action:a}=JSON.parse(text.slice(ACTION.length).split('\n')[0])
    if([id,a.name,a.surfaceId].some(v=>typeof v!=='string'))return null
    return {receipt:{id,name:a.name,surfaceId:a.surfaceId,sourceComponentId:String(a.sourceComponentId??''),context:a.context??{},
      summary:String(summary||a.userMessage||a.name).slice(0,160),...(typeof replaces==='string'?{supersedes:replaces}:{})}}
  } catch { return null }
}
/** A failed card, reported so that he can send it again. */
export const errorText=(surfaceId:string|null,errors:string[])=>
  `${ERROR}the app could not draw ${surfaceId?`surface "${surfaceId}"`:'a card'}.\n${errors.map(e=>'- '+e).join('\n')}\nSend the whole card again, corrected, with the same surfaceId.`
