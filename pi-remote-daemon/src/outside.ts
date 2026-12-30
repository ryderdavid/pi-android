// Text that others wrote, recognized by its words (openspec assistant-fixes-himself D4). What a tool returned is from
// outside, whoever passes it on: the assistant may copy a sentence of a mail without saying where it is from.
import { TALK } from './quiet-run.ts'

/** So many words in a row are no accident. */
const RUN=8
const words=(text:string)=>text.normalize('NFKC').toLowerCase().match(/[\p{L}\p{N}]+/gu)??[]
const runs=(text:string)=>{ const w=words(text), out=new Set<string>(); for(let i=0;i+RUN<=w.length;i++)out.add(w.slice(i,i+RUN).join(' ')); return out }
/** Whether [text] repeats eight words in a row from one of [sources]. */
export function repeats(text:string,sources:Iterable<string>):boolean{
  const wanted=runs(text)
  if(!wanted.size)return false
  for(const source of sources)for(const run of runs(source))if(wanted.has(run))return true
  return false
}

/** His own tools: what they return was made here. */
const OWN=new Set(['coding_session','self_update','routine','outbox','space','feed','activity','sign_off','remember','tool_search','ask_to_do'])
const textOf=(content:any):string=>typeof content==='string'?content:Array.isArray(content)?content.map(c=>c?.type==='text'?String(c.text):'').join('\n'):''
/** Everything that tools brought into a conversation, and what woke him with it. */
export function* outsideTexts(branch:any[]){
  for(const e of branch){
    const m=e?.type==='message'?e.message:null
    if(m?.role==='toolResult'&&!OWN.has(m.toolName))yield textOf(m.content)
    // What a coding session of his says was made here, unless its task came from outside.
    else if(e?.type==='custom_message'&&!(e.customType===TALK&&!e.details?.outside))yield textOf(e.content)
  }
}
