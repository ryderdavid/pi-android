// The one card of the coding sessions in the assistant's chat (openspec coding-sessions-card D5). It is worked out from
// the records each time. Kept is only where it stands and which calls for the owner it has already made.
import { existsSync } from 'node:fs'
import { join } from 'node:path'
import { z } from 'zod'
import { chatId } from './attention.ts'
import { load, save } from './assistant.ts'
import { nameOf, statusOf, waits, type CodingRecord, type CodingStatus, type PlaceKind } from './coding-sessions.ts'
import type { AgentMessage } from './rakazo.ts'

/** How long a session that needs nothing more is listed. */
const SHOWN_MS=24*3600_000
export type CodingRow={id:string,name:string,status:CodingStatus,/** He has to do something. */ waits:boolean,/** Where its button leads. */ place:PlaceKind,
  text?:string,/** The step that a question is about. */ command?:string,try?:string,tests?:string,untested?:string,left?:string,title:string,project:string,branch:string}
const kept=z.object({/** The entry of the conversation that it follows. Null: it is not there. */ after:z.number().nullable(),told:z.record(z.string(),z.number())})

const WORDS:Record<CodingStatus,string>={working:'Working',ok:'Needs your OK',try:'Ready to try',drawings:'Mockup to review',answer:'Needs your answer',stopped:'Stopped',done:'Done'}
const ORDER:CodingStatus[]=['ok','answer','try','drawings','stopped','working','done']
function rowOf(r:CodingRecord):CodingRow{
  const status=statusOf(r), {owner}=r, text=r.asking?r.asking.text:owner?.text
  const place:PlaceKind=status==='ok'?'approval':status==='try'&&r.checklist!==undefined?'checklist':status==='drawings'&&r.board?'drawings':'session'
  return {id:r.id,name:nameOf(r),status,waits:waits(r),place,...(text?{text}:{}),...(r.asking?.command?{command:r.asking.command}:{}),...(status==='try'&&owner?.try?{try:owner.try}:{}),
    ...(r.tests&&r.state!=='running'?{tests:r.tests}:{}),...(owner?.untested?{untested:owner.untested}:{}),...(owner?.left?{left:owner.left}:{}),title:r.title,project:r.project,branch:r.branch}
}
/** What a notification or a line of an older app says. */
export const lineOf=(r:CodingRow)=>`${r.name}: ${WORDS[r.status]}.${r.waits&&r.text?' '+r.text:''}`

export class CodingCard {
  private readonly file:string
  private readonly now:()=>number
  /** [dir]: where the assistant's records are. */
  constructor(dir:string,now=Date.now){ this.file=join(dir,'coding-card.json'); this.now=now }
  // Read each time: another daemon may have had him since.
  private state(){ return load(this.file,kept as z.ZodType<z.infer<typeof kept>>,{after:null,told:{}}) }

  /** The sessions it shows, those that wait for him first. */
  private shown(records:CodingRecord[],archived:(chat:string)=>boolean){
    return records.filter(r=>existsSync(r.cwd)&&!archived(chatId(r.sessionFile)??'')&&(waits(r)||r.state==='running'||this.now()-r.changed<SHOWN_MS))
      .map(r=>({r,row:rowOf(r)})).sort((a,b)=>Number(b.row.waits)-Number(a.row.waits)||ORDER.indexOf(a.row.status)-ORDER.indexOf(b.row.status)||b.r.changed-a.r.changed)
  }
  /** Gives it its place, and says for whom it has to call now. [last]: the newest entry of the conversation. */
  update(records:CodingRecord[],last:number,archived:(chat:string)=>boolean):{row:CodingRow,at:number}[]{
    const all=this.shown(records,archived), {after,told}=this.state()
    const calls=all.filter(({r,row})=>row.waits&&r.called!==undefined&&r.called>(told[r.id]??0))
    const next=!all.length?null:calls.length||after===null?last:after
    if(next!==after||calls.length)save(this.file,{after:next,told:{...Object.fromEntries(records.flatMap(r=>told[r.id]?[[r.id,told[r.id]]]:[])),...Object.fromEntries(calls.map(({r})=>[r.id,r.called!]))}})
    return calls.map(({r,row})=>({row,at:r.called!}))
  }
  /** Its line among the messages, or null when there is nothing to show. [first]: the number of the first entry of this conversation. */
  message(records:CodingRecord[],first:number,archived:(chat:string)=>boolean):AgentMessage|null{
    const {after}=this.state(), all=this.shown(records,archived)
    if(after===null||!all.length)return null
    const sessions=all.map(a=>a.row), wait=sessions.filter(s=>s.waits).length, place=Math.max(after,first-1)
    // An app from before the card draws the words. A new name for each place, so that it never has two lines of one name.
    return {id:'sessions:'+place,seq:place+0.2,role:'agent',at:Math.max(...all.map(({r})=>r.called??r.at)),runId:'auto:sessions',
      blocks:[{kind:'text',text:[`**Coding sessions**${wait?`: ${wait} ${wait===1?'needs':'need'} you`:''}`,...sessions.map(s=>'- '+lineOf(s))].join('\n'),sessions}]}
  }
}
