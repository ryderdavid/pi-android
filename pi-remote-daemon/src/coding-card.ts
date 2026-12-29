// What the Coding area shows of the sessions that the assistant opened (openspec coding-updates-in-coding). It is worked
// out from the records each time and travels with the attention list. Nothing of it goes into the assistant's chat.
import { existsSync } from 'node:fs'
import { chatId, type FinishedKind } from './attention.ts'
import { linkOf, nameOf, statusOf, type CodingLink, waits, WORDS, type CodingRecord, type CodingStatus, type PlaceKind } from './coding-sessions.ts'

/** How long a session that needs nothing more is listed. */
const SHOWN_MS=24*3600_000
export type CodingRow={id:string,/** Its chat, by the key that archives and pins use. */ chat:string,name:string,status:CodingStatus,/** He has to do something. */ waits:boolean,/** Where its button leads. */ place:PlaceKind,
  text?:string,/** The step that a question is about. */ command?:string,try?:string,tests?:string,untested?:string,left?:string,title:string,project:string,branch:string,
  /** Its connection to the assistant, and how many messages went over it. */ link:CodingLink,said:number}

const ORDER:CodingStatus[]=['ok','answer','try','drawings','stopped','working','done']
function rowOf(r:CodingRecord,chat:string):CodingRow{
  const status=statusOf(r), {owner}=r, text=r.asking?r.asking.text:owner?.text
  const place:PlaceKind=status==='ok'?'approval':status==='try'&&r.checklist!==undefined?'checklist':status==='drawings'&&r.board?'drawings':'session'
  return {id:r.id,chat,name:nameOf(r),status,waits:waits(r),place,...(text?{text}:{}),...(r.asking?.command?{command:r.asking.command}:{}),...(status==='try'&&owner?.try?{try:owner.try}:{}),
    ...(r.tests&&r.state!=='running'?{tests:r.tests}:{}),...(owner?.untested?{untested:owner.untested}:{}),...(owner?.left?{left:owner.left}:{}),title:r.title,project:r.project,branch:r.branch,link:linkOf(r),said:r.said??0}
}
/** The sessions to show, those that wait for him first. */
export function codingRows(records:CodingRecord[],archived:(chat:string)=>boolean,now=Date.now()):CodingRow[]{
  return records.flatMap(r=>{
    const chat=chatId(r.sessionFile)
    return chat&&!archived(chat)&&(waits(r)||r.state==='running'||now-r.changed<SHOWN_MS)&&existsSync(r.cwd)?[{r,row:rowOf(r,chat)}]:[]
  }).sort((a,b)=>Number(b.row.waits)-Number(a.row.waits)||ORDER.indexOf(a.row.status)-ORDER.indexOf(b.row.status)||b.r.changed-a.r.changed).map(a=>a.row)
}
/** What the chat's own entry says. It is quiet if there is nothing for him to do (D5). */
export function entryOf(r:CodingRecord):{kind:FinishedKind,name:string,text:string,quiet?:true}{
  const status=statusOf(r), call=waits(r), text=r.asking?[r.asking.text,r.asking.command].filter(Boolean).join(' '):r.owner?.text
  return {kind:status==='stopped'?'failed':call?'answer':'done',name:nameOf(r),text:`${WORDS[status]}.${text?' '+text:''}`,...(call?{}:{quiet:true as const})}
}
