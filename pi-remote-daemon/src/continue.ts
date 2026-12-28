// Continue an existing OpenSpec change in a fresh session (openspec bridge-handoffs-across-workspaces).
//
// The new-change handoff (handoff.ts) creates a branch, worktree, planning files and Beads tasks.
// This intent creates nothing: it checks that an owned, idle session asks for it, that the
// destination is an authorized workspace holding the named change, shows what would be opened, and
// on a fresh, single confirmation reserves one session ID for the destination. The client opens that
// session and places the note as a draft. Nothing here sends a prompt or starts work.
import type { Provision } from './handoff.ts'
import { createHash, randomUUID } from 'node:crypto'
import { execFile } from 'node:child_process'
import { existsSync } from 'node:fs'
import { lstat, readFile, realpath } from 'node:fs/promises'
import { join, relative, sep } from 'node:path'
import { promisify } from 'node:util'
import { z } from 'zod'

const run=promisify(execFile)
const slug=z.string().regex(/^[a-z][a-z0-9-]{1,47}$/)
const workspaceId=z.string().max(300).regex(/^(repo:[A-Za-z0-9][A-Za-z0-9._-]{0,90}|worktree:[A-Za-z0-9][A-Za-z0-9._-]{0,90}:[a-z][a-z0-9-]{1,47})$/)
export const continuePreviewSchema=z.object({
  intent:z.literal('continue_change'),
  sourceSessionId:z.string().regex(/^sess_[A-Za-z0-9_-]{1,200}$/),
  targetWorkspace:workspaceId,
  change:slug,
}).strict()
export const continueConfirmSchema=z.object({intent:z.literal('continue_change'),nonce:z.uuid(),approveOpen:z.literal(true)}).strict()
export const changesSchema=z.object({workspaceId}).strict()

/** Status codes the client maps to its own messages. */
export const STATUS={
  unknownSource:404, sourceElsewhere:410, sourceBusy:423, missingChange:422, stale:409, tooling:503,
} as const
const fail=(statusCode:number)=>Object.assign(new Error('Request rejected'),{statusCode})

type Snapshot={state:{isStreaming:boolean,isCompacting:boolean}}
export type ContinueDeps={
  /** A live session this daemon owns, or undefined. */
  lookup:(id:string)=>{snapshot():Promise<object>}|undefined
  /** True when an earlier daemon process in the relay chain owns the session. */
  ownedElsewhere:(id:string)=>Promise<boolean>
  /** The confined working directory of a workspace ID; throws 403/404 like the rest of the daemon. */
  workspace:(id:string)=>Promise<string>
  /** Reserves one session ID for a workspace. */
  reserve:(workspace:string,plan:Provision)=>string
  /** OpenSpec CLI: a binary, or an openspec.js run with this Node. Default `openspec` from PATH. */
  openspecCli?:string
  now?:()=>number
}

/** The OpenSpec CLI this daemon ships (a pinned dependency), so releases never rely on PATH. */
export const BUNDLED_OPENSPEC=join(import.meta.dirname,'..','node_modules','@fission-ai','openspec','bin','openspec.js')

/** Runs the OpenSpec CLI and parses its JSON. Throws 503 when it gives no usable answer. */
export async function openspec(configured:string|undefined,cwd:string,args:string[]){
  const cli=configured??(existsSync(BUNDLED_OPENSPEC)?BUNDLED_OPENSPEC:undefined)
  const [command,prefix]=cli&&/\.(c|m)?js$/.test(cli)?[process.execPath,[cli]]:[cli??'openspec',[]]
  let stdout=''
  try { stdout=(await run(command,[...prefix,...args],{cwd,timeout:30000,maxBuffer:8*1024*1024,env:{...process.env,NO_COLOR:'1'}})).stdout }
  catch(error:any){ stdout=String(error?.stdout??'') ; if(error?.code==='ENOENT')throw fail(STATUS.tooling) }
  // Empty output or output that is not JSON means the tooling failed, never "no changes".
  if(!stdout.trim())throw fail(STATUS.tooling)
  try { return JSON.parse(stdout) } catch { throw fail(STATUS.tooling) }
}

async function git(cwd:string,...args:string[]){
  try {
    return (await run('/usr/bin/git',['--no-optional-locks','-c','core.fsmonitor=false','-c','core.hooksPath=/dev/null','-C',cwd,...args],
      {timeout:15000,maxBuffer:4*1024*1024,env:{...process.env,GIT_TERMINAL_PROMPT:'0'}})).stdout
  } catch { return undefined }
}

/** Lists a workspace's OpenSpec changes through the CLI. */
export async function listChanges(deps:ContinueDeps,id:string){
  const cwd=await deps.workspace(id)
  const data=await openspec(deps.openspecCli,cwd,['list','--json'])
  if(!data?.root?.path||!Array.isArray(data.changes))throw fail(STATUS.tooling)
  return {changes:data.changes.filter((c:any)=>typeof c?.name==='string').map((c:any)=>({
    name:c.name,completedTasks:Number(c.completedTasks)||0,totalTasks:Number(c.totalTasks)||0,status:String(c.status??'')}))}
}

async function sourceCheck(deps:ContinueDeps,id:string){
  const session=deps.lookup(id)
  if(!session) throw fail(await deps.ownedElsewhere(id).catch(()=>false)?STATUS.sourceElsewhere:STATUS.unknownSource)
  // A session that cannot report its state (still starting, or ending) is treated as busy.
  const snapshot=await session.snapshot().catch(()=>undefined) as Snapshot|undefined
  if(!snapshot||snapshot.state.isStreaming||snapshot.state.isCompacting)throw fail(STATUS.sourceBusy)
}

/** One or two sentences under "## Why" in a proposal (the same rule as pi-handoff's packet). */
export function objectiveFrom(proposal:string):string|undefined{
  const lines=proposal.split('\n')
  const start=lines.findIndex(l=>/^##\s+Why\s*$/.test(l))
  if(start>=0){
    const end=lines.findIndex((l,i)=>i>start&&/^##?\s/.test(l))
    const body=lines.slice(start+1,end<0?undefined:end).join('\n').replace(/<!--[\s\S]*?-->/g,'')
    const paragraph=body.split(/\n\s*\n/).map(p=>p.replace(/\s+/g,' ').trim()).find(Boolean)
    if(paragraph)return paragraph.slice(0,400)
  }
  const heading=/^#\s+(.+)$/m.exec(proposal)?.[1]?.trim()
  return heading&&heading.toLowerCase()!=='proposal'?heading.slice(0,200):undefined
}

type Facts={cwd:string,changeRoot:string,artifacts:string[],fingerprint:string,preview:Record<string,unknown>}

async function destinationFacts(deps:ContinueDeps,input:z.infer<typeof continuePreviewSchema>):Promise<Facts>{
  const cwd=await deps.workspace(input.targetWorkspace)
  const dir=join(cwd,'openspec','changes',input.change)
  const info=await lstat(dir).catch(()=>null)
  if(!info) throw fail(STATUS.missingChange)
  if(!info.isDirectory()||await realpath(dir)!==dir) throw fail(403)
  const status=await openspec(deps.openspecCli,cwd,['status','--change',input.change,'--json'])
  if(Array.isArray(status?.status)) throw fail(String(status.status[0]?.message??'').includes('not found')?STATUS.missingChange:STATUS.tooling)
  if(status?.changeName!==input.change||!status?.changeRoot) throw fail(STATUS.tooling)
  const listed=(await openspec(deps.openspecCli,cwd,['list','--json']))?.changes?.find((c:any)=>c?.name===input.change)
  const byId=Object.entries<any>(status.artifactPaths??{}).map(([id,a])=>[id,Array.isArray(a?.existingOutputPaths)?a.existingOutputPaths as string[]:[]] as const)
  const artifacts:string[]=byId.flatMap(([,paths])=>paths)
  const order=['proposal','design','specs','tasks']
  const documents=[...byId].sort(([a],[b])=>(order.indexOf(a)+1||99)-(order.indexOf(b)+1||99))
    .flatMap(([id,paths])=>paths.map(p=>({id,path:relative(cwd,p).split(sep).join('/')})))
  const proposalPath=status.artifactPaths?.proposal?.existingOutputPaths?.[0]
  const objective=proposalPath?objectiveFrom(await readFile(proposalPath,'utf8').catch(()=>'')):undefined
  const verify=['openspec validate '+input.change+' --strict']
  try {
    const scripts=JSON.parse(await readFile(join(cwd,'package.json'),'utf8')).scripts??{}
    if(typeof scripts.test==='string')verify.push('npm test')
    if(typeof scripts.check==='string')verify.push('npm run check')
  } catch { /* no package.json */ }
  for(const path of artifacts) if(relative(cwd,path).startsWith('..')||relative(cwd,path).startsWith(sep)) throw fail(403)
  const tasksPath=status.artifactPaths?.tasks?.existingOutputPaths?.[0]
  const tasks=tasksPath?await readFile(tasksPath,'utf8').catch(()=>''):''
  const pending=tasks.split('\n').map(l=>/^\s*- \[([^\]]?)\]\s+(.*)$/.exec(l)).filter(m=>m&&m[1].trim().toLowerCase()!=='x').map(m=>m![2].trim().slice(0,300))
  const head=(await git(cwd,'rev-parse','--verify','HEAD'))?.trim()??null
  const branch=(await git(cwd,'symbolic-ref','--quiet','--short','HEAD'))?.trim()||null
  const upstream=branch?(await git(cwd,'rev-parse','--abbrev-ref','--symbolic-full-name','@{upstream}'))?.trim()||null:null
  let ahead=0,behind=0
  if(upstream){const [b,a]=((await git(cwd,'rev-list','--left-right','--count','@{upstream}...HEAD'))??'0 0').trim().split(/\s+/).map(Number);behind=b||0;ahead=a||0}
  const changed=((await git(cwd,'status','--porcelain=v1','-z','--no-renames','--untracked-files=all'))??'').split('\0').filter(Boolean)
    .map(e=>({path:e.slice(3),untracked:e.startsWith('??')}))
  const changeRel=relative(cwd,dir).split(sep).join('/')
  const own=changed.filter(c=>c.path===changeRel||c.path.startsWith(changeRel+'/'))
  const warnings:string[]=[]
  if(!head) warnings.push('not a Git repository or no commits: revision and branch cannot be shown')
  else if(!branch) warnings.push('HEAD is detached at '+head.slice(0,8))
  else if(!upstream) warnings.push('branch '+branch+' has no upstream; its commits exist only on this Mac')
  if(upstream&&ahead&&behind) warnings.push(`branch ${branch} has diverged from ${upstream}: ${ahead} local and ${behind} upstream commit(s)`)
  else if(upstream&&ahead) warnings.push(`${ahead} commit(s) on ${branch} exist only locally (not on ${upstream})`)
  else if(upstream&&behind) warnings.push(`${branch} is ${behind} commit(s) behind ${upstream} as last fetched`)
  if(own.some(c=>c.untracked)) warnings.push(`${own.filter(c=>c.untracked).length} file(s) of this change are untracked`)
  if(own.some(c=>!c.untracked)) warnings.push(`${own.filter(c=>!c.untracked).length} file(s) of this change have uncommitted edits`)
  if(changed.length>own.length) warnings.push(`${changed.length-own.length} other file(s) have uncommitted changes`)
  const hash=createHash('sha256')
  for(const path of [...artifacts].sort()){hash.update(path+'\0');hash.update(await readFile(path).catch(()=>Buffer.from('(missing)')));hash.update('\0')}
  hash.update(String(head)+'\0'+String(branch))
  return {cwd,changeRoot:dir,artifacts,fingerprint:hash.digest('hex'),preview:{
    intent:'continue_change',workspaceId:input.targetWorkspace,path:cwd,change:input.change,
    branch,head,upstream,ahead,behind,
    completedTasks:Number(listed?.completedTasks)||0,totalTasks:Number(listed?.totalTasks)||0,pending,
    objective,documents,verify,
    artifacts:artifacts.map(p=>relative(cwd,p).split(sep).join('/')).sort(),warnings,creates:[] as string[],
  }}
}

type Result={intent:'continue_change',prepared:true,started:false,workspaceId:string,cwd:string,sessionId:string,change:string}
type Plan={nonce:string,input:z.infer<typeof continuePreviewSchema>,fingerprint:string,expires:number,confirm?:Promise<Result>}
const TTL=600000

/** Preview and confirmation state for continue handoffs. One instance per daemon. */
export class ContinueHandoffs {
  private plans=new Map<string,Plan>()
  private deps:ContinueDeps
  constructor(deps:ContinueDeps){this.deps=deps}
  private now(){return (this.deps.now??Date.now)()}

  async preview(body:unknown){
    const input=continuePreviewSchema.parse(body)
    await sourceCheck(this.deps,input.sourceSessionId)
    const facts=await destinationFacts(this.deps,input)
    for(const plan of this.plans.values()) if(plan.expires<this.now()) this.plans.delete(plan.nonce)
    if(this.plans.size>=32) throw fail(429)
    const nonce=randomUUID(), expires=this.now()+TTL
    this.plans.set(nonce,{nonce,input,fingerprint:facts.fingerprint,expires})
    return {...facts.preview,nonce,expiresAt:new Date(expires).toISOString()}
  }

  /** Same nonce, same result: a retry after a lost response never provisions a second session. */
  async confirm(body:unknown):Promise<Result>{
    const {nonce}=continueConfirmSchema.parse(body)
    const plan=this.plans.get(nonce)
    if(!plan) throw fail(STATUS.stale)
    if(plan.expires<this.now()){this.plans.delete(nonce);throw fail(STATUS.stale)}
    plan.confirm??=(async()=>{
      await sourceCheck(this.deps,plan.input.sourceSessionId)
      const facts=await destinationFacts(this.deps,plan.input)
      if(facts.fingerprint!==plan.fingerprint) throw fail(STATUS.stale)
      return {intent:'continue_change',prepared:true,started:false,workspaceId:plan.input.targetWorkspace,
        cwd:facts.cwd,sessionId:this.deps.reserve(plan.input.targetWorkspace,{source:plan.input.sourceSessionId,kind:'continue_change',
          title:plan.input.change,change:plan.input.change,brief:null}),change:plan.input.change}
    })()
    try { return await plan.confirm }
    catch(error){ this.plans.delete(nonce); throw error }
  }
}
