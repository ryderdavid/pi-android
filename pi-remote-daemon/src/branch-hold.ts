// Why a branch stays off main, as the package pi-mainline keeps it with the branch, and what follows when the issues it
// waits for are closed (openspec settle-finished-branches in pi-studio-extensions, D5 to D8).
import { execFile } from 'node:child_process'
import { readFileSync, renameSync, writeFileSync } from 'node:fs'
import { basename, join } from 'node:path'
import { promisify } from 'node:util'
import { MAIN_REFS, type BuildChat } from './build-line.ts'
import { locked } from './lock.ts'
import { bd, boardOf } from './plan-progress.ts'

const run=promisify(execFile)
export type Hold={why:'unfinished'|'owner'|'waits',text:string,issues:{id:string,repo:string}[],/** The newest commit with work when it was given. */ commit:string,at:string,/** The file of the chat that gave it. */ chat:string|null}
/** For the phone. free: what it waited for is done. none: no reason that counts. */
export type Why={kind:Hold['why']|'free'|'none',text:string,issues:string[]}
const ISSUE=/^[A-Za-z][\w-]*-[a-z0-9]+(?:\.\d+)*$/
/** As in pi-mainline: plans, boards, notes and drawings are nothing to decide about. A skill is text that does something. */
const aside=(file:string)=>/^(?:\.beads|openspec|docs|design)\//.test(file)||/\.md$/i.test(file)&&!/(?:^|\/)skills\//.test(file)
const git=async(repo:string,...args:string[])=>(await run('/usr/bin/git',['--no-optional-locks','-C',repo,...args],{timeout:20000,maxBuffer:32*1024*1024})).stdout

function parse(text:string):Hold|null{
  try {
    const h=JSON.parse(text), issues=(Array.isArray(h.issues)?h.issues:[]).filter((i:any)=>ISSUE.test(i?.id)&&typeof i.repo==='string'&&i.repo.startsWith('/'))
    if(!['unfinished','owner','waits'].includes(h.why)||typeof h.text!=='string'||typeof h.commit!=='string'||h.why==='waits'&&!issues.length)return null
    return {why:h.why,text:h.text.slice(0,300),issues:issues.map((i:any)=>({id:i.id,repo:i.repo})),commit:h.commit,at:String(h.at??''),chat:typeof h.chat==='string'?h.chat:null}
  } catch { return null }
}
/** The reasons in [repo], by branch. */
export async function holdsIn(repo:string):Promise<Map<string,Hold>>{
  const out=new Map<string,Hold>()
  // Exit 1: there is none.
  for(const entry of (await git(repo,'config','--local','-z','--get-regexp','^branch\\..*\\.pi-hold$').catch(()=>'')).split('\0')){
    const at=entry.indexOf('\n'), hold=at>0?parse(entry.slice(at+1)):null
    if(hold)out.set(entry.slice('branch.'.length,at-'.pi-hold'.length),hold)
  }
  return out
}
/** The newest commit with work that [ref] has and [main] lacks, by content. */
export async function newestWork(repo:string,main:string,ref:string):Promise<string|null>{
  const log=await git(repo,'log','--cherry-pick','--right-only','--no-merges','--format=%x01%H','--name-only',`${main}...${ref}`,'--')
  for(const part of log.split('\x01').slice(1)){
    const [commit,...files]=part.split('\n').filter(Boolean)
    if(files.some(f=>!aside(f)))return commit
  }
  return null
}
/** Null: there is nothing to give a reason for. */
export function whyOf(hold:Hold|undefined,work:string|null,free:boolean):Why|null{
  if(!work)return null
  if(hold?.commit!==work)return {kind:'none',text:'',issues:[]}
  return {kind:free?'free':hold.why,text:hold.text,issues:hold.issues.map(i=>i.id)}
}

export const doneMessage=(project:string,branch:string,hold:Hold)=>
  `The Mac says: what the branch ${branch} of ${project} waited for is done. ${hold.issues.map(i=>i.id).join(', ')} ${hold.issues.length===1?'is':'are'} closed.${hold.text?` You had written: "${hold.text}"`:''}

Go to that branch, look at what came of it, take in the latest main, and land it with the tool land. If it cannot land yet, record the new reason with land, action hold. Then tell the owner in a sentence. This is no yes to build, install or roll out.`

export type WaitHost={
  /** The main checkouts. */ repos():Promise<string[]>
  chatIn(cwd:string):Promise<BuildChat|null>
  place(chat:BuildChat):Promise<{sessionFile:string,workspaceId:string|null}>
  busy():Promise<Set<string>>
  send(chat:{id:string,sessionFile:string,workspaceId:string},text:string):Promise<void>
}
const TRIES=3
type Told=Record<string,{tries:number,told:boolean}>

/** Looks whether branches can go on, and tells their chats once. */
export class BranchWaits {
  private readonly file:string
  private readonly host:WaitHost
  private readonly command:string
  private free=new Set<string>()
  private looking:Promise<void>|undefined
  constructor(agentDir:string,host:WaitHost,command='bd'){ this.file=join(agentDir,'branch-waits.json'); this.host=host; this.command=command }
  /** What [hold] of the branch waited for is done. */
  isFree(repo:string,branch:string,hold:Hold){ return this.free.has(this.key(repo,branch,hold)) }
  /** Without the path: ~/Code is reached in two ways. */
  private key(repo:string,branch:string,hold:Hold){ return [basename(repo),branch,hold.commit,hold.at].join(' ') }

  look():Promise<void>{ return this.looking??=this.all().finally(()=>{this.looking=undefined}) }
  private async all(){
    const states=new Map<string,Promise<boolean>>(), free=new Set<string>(), known=new Set<string>()
    /** False also when the board cannot be read. */
    const closed=({id,repo}:{id:string,repo:string})=>{
      const key=repo+' '+id
      let state=states.get(key)
      if(!state)states.set(key,state=(async()=>{
        const board=await boardOf(repo), found=board?await bd(this.command,repo,board,['show',id]):undefined
        return found?.find(i=>i.id===id)?.status==='closed'
      })().catch(()=>false))
      return state
    }
    for(const repo of await this.host.repos())for(const [branch,hold] of await holdsIn(repo)){
      const key=this.key(repo,branch,hold)
      known.add(key)
      if(hold.why!=='waits')continue
      try {
        const main=await this.main(repo)
        if(!main||await newestWork(repo,main,'refs/heads/'+branch)!==hold.commit)continue
        if(!(await Promise.all(hold.issues.map(closed))).every(Boolean))continue
        free.add(key)
        await this.tell(repo,branch,hold,key)
      } catch(e){ console.warn('waiting branch:',(e as Error).message.slice(0,200)) }
    }
    this.free=free
    this.change(told=>{ for(const key of Object.keys(told))if(!known.has(key))delete told[key] })
  }
  private async main(repo:string){
    for(const ref of MAIN_REFS)if(await git(repo,'rev-parse','--verify','--quiet',ref+'^{commit}').catch(()=>''))return ref
    return null
  }
  private async chatOf(repo:string,branch:string,hold:Hold){
    const id=hold.chat&&/_([A-Za-z0-9-]{8,128})\.jsonl$/.exec(hold.chat)?.[1]
    const cwd=(await git(repo,'worktree','list','--porcelain')).split('\n\n').find(t=>t.split('\n').includes('branch refs/heads/'+branch))?.split('\n')[0].slice('worktree '.length)
    // The one that gave the reason knows the work. It may be gone, and its folder too.
    for(const chat of [id?{id,file:hold.chat!}:null,cwd?await this.host.chatIn(cwd):null]){
      const at=chat&&await this.host.place(chat).catch(()=>null)
      if(at?.workspaceId)return {id:chat!.id,sessionFile:at.sessionFile,workspaceId:at.workspaceId}
    }
    return null
  }
  private async tell(repo:string,branch:string,hold:Hold,key:string){
    const may=(t:Told)=>!t[key]?.told&&(t[key]?.tries??0)<TRIES
    if(!may(this.read()))return
    const chat=await this.chatOf(repo,branch,hold)
    if(!chat||(await this.host.busy()).has(chat.id))return
    // Taken first, so that another daemon does not say it too.
    if(!this.change(t=>{ if(!may(t))return false; t[key]={tries:(t[key]?.tries??0)+1,told:true}; return true }))return
    try { await this.host.send(chat,doneMessage(basename(repo),branch,hold)) }
    catch(e){ this.change(t=>{ if(t[key])t[key].told=false }); throw e }
  }
  private read():Told{ try { const t=JSON.parse(readFileSync(this.file,'utf8')); return t&&typeof t==='object'&&!Array.isArray(t)?t:{} } catch { return {} } }
  private change<T>(work:(told:Told)=>T):T{
    return locked(this.file,()=>{
      const told=this.read(), before=JSON.stringify(told), result=work(told)
      if(JSON.stringify(told)!==before){ writeFileSync(this.file+'.tmp',JSON.stringify(told),{mode:0o600}); renameSync(this.file+'.tmp',this.file) }
      return result
    })
  }
}
