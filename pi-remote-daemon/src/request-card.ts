// A question about a request, as its parts (openspec draw-readable-approvals; the words are made in pi-studio-extensions,
// packages/pi-connections/src/describe.ts). Whatever does not fit is no card: then title and text ask, as before.
import { z } from 'zod'

const line=z.string().max(400), text=z.string().max(24_000)
const row=z.object({label:line,value:text,group:line.optional(),id:text.optional()})
const item=z.object({/** The call that waits for it. */ call:z.string().min(1).max(200),title:line,item:line,done:line,rows:z.array(row).max(400),about:text.optional(),warn:text.optional(),exact:text})
const shape=z.object({tone:z.enum(['add','change','send','delete','other']),place:line,service:line,note:text.optional(),yes:z.string().min(1).max(40),/** What a lasting yes allows, in the words of its button. */ always:z.string().min(1).max(120).optional(),/** Name of the fold with the exact text, and what it holds. */ fold:line.optional(),holds:line.optional(),items:z.array(item).min(1).max(20)})
/** [left]: the owner left it out. [doing]: approved. [unsure]: nobody said how it ended. */
export type ItemState='left'|'doing'|'done'|'failed'|'unsure'
export type RequestCard=Omit<z.infer<typeof shape>,'items'>&{items:(z.infer<typeof item>&{state?:ItemState})[]}
type Asked={kind:string,request?:RequestCard}

export function readRequest(card:unknown):RequestCard|undefined{
  const read=shape.safeParse(card)
  if(!read.success||new Set(read.data.items.map(i=>i.call)).size!==read.data.items.length)return undefined
  return read.data
}
/** What the owner's yes says to his process, or null if [left] does not belong to this card. */
export function yesTo(block:Asked,left:string[]=[],always=false):true|{yes:true,left:string[],always?:true}|null{
  // A lasting yes only where the card offers one, and never for a part of it.
  if(always)return block.request?.always&&!left.length?{yes:true,left:[],always:true}:null
  if(!left.length)return true
  const calls=block.request?.items.map(i=>i.call)??[]
  // Nothing at all is a no, and that has a button of its own.
  return left.every(l=>calls.includes(l))&&calls.some(c=>!left.includes(c))?{yes:true,left}:null
}
const put=<B extends Asked>(block:B,state:(i:RequestCard['items'][number])=>ItemState|undefined):B=>block.request?{...block,request:{...block.request,items:block.request.items.map(i=>({...i,...(state(i)?{state:state(i)}:{})}))}}:block
export const begun=<B extends Asked>(block:B,left:string[]=[])=>put(block,i=>left.includes(i.call)?'left':'doing')
/** One call has ended. The same block if it is not in it. */
export const callEnded=<B extends Asked>(block:B,call:unknown,failed:boolean):B=>block.request?.items.some(i=>i.call===call&&i.state==='doing')?put(block,i=>i.call===call?failed?'failed':'done':i.state):block
/** The work is over: what has not ended by now is not going to say so. */
export const allOver=<B extends Asked>(block:B):B=>block.request?.items.some(i=>i.state==='doing')?put(block,i=>i.state==='doing'?'unsure':i.state):block
