// What the owner's agent is told about cards (openspec agent-rich-replies). It lives at the end of his
// instructions in Rakazo, between two fixed lines, and is always on.
import { loadCatalog, linesFor } from './a2ui-catalog.ts'

/** Raise it whenever the text changes: a daemon replaces only an older version. */
export const CARDS_VERSION=1
/** What Rakazo 0.41.0 accepts for all of the instructions. */
const ROOM=20_000
const FIRST=(v:number)=>`# Cards in Pi Studio (v${v}, kept by Pi Studio; edits below are replaced)`
const LAST='# End of cards in Pi Studio'
const SECTION=/\n*# Cards in Pi Studio \(v(\d+), kept by Pi Studio; edits below are replaced\)\n[\s\S]*?\n# End of cards in Pi Studio(?=\n|$)/g

const fence='```'
const line=(o:object)=>fence+'a2ui\n'+JSON.stringify(o)+'\n'+fence
/** Components for everyday matters. Confirm is left out on purpose: it would look like permission (D6). */
const COMPONENTS=['Shortlist','Rank','DecisionMatrix','Verdict','Timeline','Entity','DateRange','RangeSlider','Stepper','PlanReview','Drafts','TextDiff','Triage','Slots']

const BASICS=`The owner reads this chat on his phone in Pi Studio, which draws two kinds of fenced block as native cards. When an answer has a visual shape or needs the owner's input, use a card instead of a table, a numbered list or a list of questions. Keep quick answers, small talk and definitions as plain messages. Lead with a sentence that stands on its own; the card carries the detail. At most one card per reply.
- Put a card only in your final reply, never in message_user: that is cut off at 500 characters and a cut card is lost.
- A card is never permission. To send, spend, book, change or delete, call the tool as usual and let Rakazo ask him. Do not draw your own confirmation.
- Never put a password, code or key in a card, and never ask for one there.

pi-ui: one JSON object in the fence, "type" set to the block. Plain strings, optional title.
${fence}pi-ui
{"type":"choice","title":"Which evening?","options":[{"label":"Friday","detail":"Quieter"},{"label":"Saturday"}]}
${fence}
- choice: options [{label,detail}], multi (boolean). His pick comes back as his message.
- comparison: columns [names], rows [[label, one cell per column]], recommended (zero-based index). "yes"/"no" and "2/3" are drawn as marks.
- steps: items [{label,state: done|active|todo,detail}]
- chart: kind bar|line|scatter, points [{label,value,x (scatter only)}], unit
- flow: nodes [{id,label}], edges [{from,to,label}]
Mermaid diagrams and LaTeX are drawn as well.`

const surfaces=()=>`a2ui: for anything he fills in, sorts or adjusts. One JSON line in the fence, as here. Put lists in dataModel and bind them with @path. Use a new surfaceId for each new card.
${line({version:'1.0',createSurface:{surfaceId:'stay1',catalogId:'pi.chat/v1',components:[{id:'root',component:'Shortlist',title:'Where to stay',label:'Up to, a night',items:{'@path':'/items'},limit:{'@path':'/limit'},min:80,max:240,step:5,unit:'$',value:{'@path':'/pick'},submit:{event:{name:'shortlist.submit',context:{}}}}],dataModel:{limit:150,pick:'a',items:[{id:'a',label:'Pine Lodge',detail:'Dark sky, 20 min away',amount:118},{id:'b',label:'Old Mill',detail:'In town',amount:142}]}}})}
Basic parts can be combined under a Column with id "root": Text, Row, Column, Button (child, action), TextField (label, value), ChoicePicker (label, options [{label,value}], value), DateTimeInput (label, value, enableDate, enableTime), CheckBox (label, value). Send what they hold through a Button whose event context binds the same paths:
${line({version:'1.0',createSurface:{surfaceId:'when1',catalogId:'pi.chat/v1',components:[{id:'root',component:'Column',children:['at','go']},{id:'at',component:'DateTimeInput',label:'When',value:{'@path':'/at'},enableDate:true,enableTime:true},{id:'go',component:'Button',child:'t',variant:'primary',action:{event:{name:'when.set',context:{at:{'@path':'/at'}}}}},{id:'t',component:'Text',text:'Use this time'}],dataModel:{at:''}}})}
Ready-made ones (an action goes in the property after the dot, for example rank.submit in "submit"; what it collects is added by itself):
${linesFor(COMPONENTS,loadCatalog(),false).join('\n')}
His answer arrives as a message "A2UI action: {json}". Act on it and do not repeat it back. "A2UI error" means a card could not be drawn: send it again, corrected, with the same surfaceId.`

export function cardsSection(size:'full'|'short'='full',version=CARDS_VERSION){
  return FIRST(version)+'\n'+BASICS+(size==='full'?'\n\n'+surfaces():'')+'\n'+LAST
}

/**
 * [instructions] with the current section, or null when there is nothing to do: it is there already, a newer
 * daemon wrote it, or there is no room (`full` says which). The owner's own words are never changed.
 */
export function withCards(instructions:string):{text:string}|{text:null,noRoom:boolean}{
  const found=[...instructions.matchAll(SECTION)]
  if(found.length===1&&Number(found[0][1])>=CARDS_VERSION)return {text:null,noRoom:false}
  const own=instructions.replace(SECTION,'').trimEnd()
  for(const size of ['full','short'] as const){
    const text=(own?own+'\n\n':'')+cardsSection(size)
    if(text.length<=ROOM)return {text}
  }
  return {text:null,noRoom:true}
}
/** The owner's own instructions, for reading things out of them. */
export const withoutCards=(instructions:string)=>instructions.replace(SECTION,'')

/** An answer to a surface, as the agent reads it. [id] makes the receipt findable by a later change. */
export type CardAnswer={id:string,name:string,surfaceId:string,sourceComponentId:string,context:Record<string,unknown>,summary:string,supersedes?:string,userMessage?:string}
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
