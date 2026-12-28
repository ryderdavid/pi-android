// Which chat a handoff began in, and which chat works on it (openspec link-handoff-chats D1 to D4).
// A daemon that still drains older sessions writes the same file, so each change is made under a lock.
import { existsSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { z } from 'zod'
import { locked } from './library-state.ts'

const place=z.object({workspaceId:z.string(),file:z.string().nullable()})
const linkShape=z.object({
  /** The reserved session of the worker. */
  sessionId:z.string(),
  kind:z.enum(['new_change','continue_change']),
  title:z.string(),change:z.string(),
  /** The card it was set up from (handoff-spec.ts fingerprint). */
  brief:z.string().nullable(),
  at:z.number(),
  source:place,worker:place,
  /** The worker's first turn has begun, so its conversation no longer changes. */
  started:z.boolean(),
})
export type HandoffLink=z.infer<typeof linkShape>
export type NewLink=Pick<HandoffLink,'sessionId'|'kind'|'title'|'change'|'brief'|'source'>&{workspaceId:string}
const KEEP=300
const linksFile=(agentDir:string)=>join(agentDir,'studio-handoffs.json')

export function readLinks(agentDir:string):HandoffLink[] {
  try { return z.array(linkShape).parse(JSON.parse(readFileSync(linksFile(agentDir),'utf8'))) }
  catch(error:any){ if(error.code==='ENOENT')return []; throw error }
}
function change(agentDir:string,to:(links:HandoffLink[])=>HandoffLink[]|null) {
  const file=linksFile(agentDir)
  locked(file,()=>{
    const next=to(readLinks(agentDir))
    if(!next)return
    writeFileSync(file+'.tmp',JSON.stringify(next.slice(-KEEP)),{mode:0o600})
    renameSync(file+'.tmp',file)
  })
}
/** One line that fits a title. */
export const titleOf=(text:string)=>text.replace(/\s+/g,' ').trim().slice(0,100)

export function addLink(agentDir:string,{workspaceId,...link}:NewLink) {
  change(agentDir,links=>[...links.filter(l=>l.sessionId!==link.sessionId),
    {...link,title:titleOf(link.title),at:Date.now(),worker:{workspaceId,file:null},started:false}])
}
/**
 * The worker's process opened a conversation. Until its first turn the newest unsaved one counts, since a client may
 * open one and then another. An older conversation that is opened there is not the worker. Returns the name to give it.
 */
export function bindWorker(agentDir:string,sessionId:string,file:string):string|null {
  let name:string|null=null
  if(existsSync(file))return null
  change(agentDir,links=>{
    const link=links.find(l=>l.sessionId===sessionId)
    if(!link||link.started)return null
    name=link.title
    return links.map(l=>l===link?{...l,worker:{...l.worker,file}}:l)
  })
  return name
}
/** Its first turn begins in [file]. From here the link holds, whatever the process opens later. */
export function startWorker(agentDir:string,sessionId:string,file:string|undefined) {
  change(agentDir,links=>{
    const link=links.find(l=>l.sessionId===sessionId)
    if(!link||link.started||!file||link.worker.file!==file)return null
    return links.map(l=>l===link?{...l,started:true}:l)
  })
}
