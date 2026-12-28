import { createHash, randomUUID } from 'node:crypto'
import { execFile } from 'node:child_process'
import { lstat, mkdir, realpath, writeFile, readFile, readdir, rename, rm, unlink, rmdir } from 'node:fs/promises'
import { basename, dirname, join } from 'node:path'
import { promisify } from 'node:util'
import { z } from 'zod'
import { changeName, correctionsFor, draftSpec, onlyCard, readBrief, selectCard } from './handoff-spec.ts'
import type { Artifact, Correction, Diagnostic, Repository } from './handoff-spec.ts'
import { openspec } from './continue.ts'
import type { ContinueHandoffs } from './continue.ts'
import type { Config } from './config.ts'
import type { Session } from './session.ts'
import type { FastifyInstance } from 'fastify'

const run=promisify(execFile)
const repoName=z.string().regex(/^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$/).refine(s=>!s.includes('..')&&!s.endsWith('.git'))
// Checkouts that already exist. New ones follow the stricter changeName.
const slug=z.string().regex(/^[a-z][a-z0-9-]{1,47}$/)
export const planSchema=z.object({
  sourceSessionId:z.string().regex(/^sess_[a-zA-Z0-9_-]+$/),
  targetMode:z.enum(['existing_repo','new_repo']),targetRepo:repoName,
  branchOrWorktree:changeName,
  // Which card the owner tapped (handoff-spec.ts fingerprint). Phones from before 2026-12-23 do not send it.
  briefFingerprint:z.string().regex(/^[a-f0-9]{64}$/).optional(),
  createOpenSpecSeed:z.literal(true),initBeadsGraph:z.literal(true),
  autoStartGoalLoop:z.literal(false)
}).strict()
type Input=z.infer<typeof planSchema>
/** `local`: the repository already has its own Beads board. Otherwise setup creates one. */
type Plan={title:string,repo:string,head:string|null,local:boolean,input:Input,nonce:string,hash:string,artifacts:Artifact[],corrections:Correction[],expires:number}
const fail=(statusCode:number)=>Object.assign(new Error('Could not prepare project'),{statusCode})

// Any owned session can be the source of a new change (unify-chat-into-idea-mode: there is no Chat-only path).
async function conversation(session:Session){
  const snapshot=await session.snapshot() as {state:{isStreaming:boolean,isCompacting:boolean},history:any[]}
  if(snapshot.state.isStreaming||snapshot.state.isCompacting)throw fail(409)
  const messages=snapshot.history.filter(row=>['assistant','user'].includes(row.role)).map(row=>{
    const text=typeof row.content==='string'?row.content:(row.content??[]).filter((c:any)=>c.type==='text')
      .map((c:any)=>c.text).join('\n')
    return {role:row.role,text:String(text).trim()}
  }).filter(row=>row.text)
  if(!messages.some(m=>m.role==='user'))throw fail(422)
  return {messages,hash:createHash('sha256').update(JSON.stringify(messages)).digest('hex')}
}

type Planned={diagnostics:Diagnostic[],corrections:Correction[],artifacts:Artifact[],title:string}
/** The files for the selected brief, or what is wrong with it. Never a different brief or an excerpt. */
async function planned(messages:{role:string,text:string}[],input:Input,target:{repo:string,head:string|null},
    repositories:()=>Promise<Repository[]>):Promise<Planned> {
  const only=input.briefFingerprint?undefined:onlyCard(messages)
  const chosen=input.briefFingerprint?selectCard(messages,input.briefFingerprint):
    only?{body:only}:{diagnostics:[{code:'not_found' as const,field:'brief'}]}
  const read='body' in chosen?readBrief(chosen.body):chosen
  if('diagnostics' in read)return {diagnostics:read.diagnostics,corrections:[],artifacts:[],title:''}
  const known=target.head?await git(target.repo,'ls-tree','-d','--name-only',target.head,'openspec/specs/'):''
  return {title:read.brief.title,diagnostics:[],corrections:correctionsFor(read.brief,input.targetRepo,input.branchOrWorktree,await repositories()),
    artifacts:draftSpec(read.brief,input.branchOrWorktree,new Set(known.split('\n').map(path=>basename(path))))}
}

type Readiness={state:'ready'|'blocked',diagnostics:string[]}
/** Whether OpenSpec itself accepts the prepared change. An answer it did not give is never "ready". */
async function readiness(config:Config,cwd:string,name:string):Promise<Readiness> {
  const blocked=(...diagnostics:string[]):Readiness=>({state:'blocked',diagnostics:diagnostics.slice(0,20).map(d=>d.slice(0,400))})
  try {
    const checked=await openspec(config.openspecCli,cwd,['validate',name,'--strict','--json'])
    const item=checked?.items?.find((i:any)=>i?.id===name)
    if(item?.valid!==true){
      const issues=(Array.isArray(item?.issues)?item.issues:[]).map((i:any)=>[i?.path,i?.message].filter(Boolean).join(': ')).filter(Boolean)
      return blocked(...(issues.length?issues:['OpenSpec did not confirm that the change is valid.']))
    }
    const apply=await openspec(config.openspecCli,cwd,['instructions','apply','--change',name,'--json'])
    if(apply?.changeName!==name||apply.state!=='ready')return blocked('OpenSpec does not consider the change ready to apply'+
      (typeof apply?.state==='string'?' (state: '+apply.state+').':'.'))
    return {state:'ready',diagnostics:[]}
  } catch { return blocked('OpenSpec gave no usable answer, so the change could not be checked.') }
}

export async function exactDir(path:string) {
  if(!(await lstat(path)).isDirectory()||await realpath(path)!==path)throw fail(403)
  return path
}
async function missing(path:string,status=409){
  try { await lstat(path) } catch(e:any){ if(e.code==='ENOENT')return; throw e }
  throw fail(status)
}
/** A new-change request whose change, branch or worktree already exists. The client offers to continue it. */
export const COLLISION=412

export async function git(repo:string,...args:string[]){
  const {stdout}=await run('/usr/bin/git',['-c','core.hooksPath=/dev/null',
    '-c','core.fsmonitor=false','-C',repo,...args],{timeout:30000,env:{...process.env,GIT_TERMINAL_PROMPT:'0'}})
  return stdout.trim()
}

const record=z.object({id:z.string(),/** None for a session that the owner's assistant opened. */ epic:z.string().regex(/^[A-Za-z0-9][A-Za-z0-9.-]{0,99}$/).optional(),
  local:z.boolean(),checkout:z.string(),
  /** The rules of such a session (coding-guard.ts). They stay with the worktree. */
  coding:z.object({session:z.string(),branch:z.string(),public:z.boolean(),text:z.string()}).optional()})
export function registry(config:Config,id:string){
  return join(config.agentDir,'studio-projects',createHash('sha256').update(id).digest('hex')+'.json')
}
async function checkoutId(cwd:string){
  const path=join(cwd,'.git')
  const info=await lstat(path)
  if(!info.isFile()||info.size>4096)throw fail(403)
  return createHash('sha256').update(await readFile(path)).update(String(info.ino)).digest('hex')
}
/** Makes a worktree known as a project of its own. */
export async function keepRecord(config:Config,{cwd,...item}:{id:string,epic?:string,local:boolean,cwd:string,coding?:{session:string,branch:string,public:boolean,text:string}}){
  const dir=join(config.agentDir,'studio-projects'), temp=join(dir,randomUUID())
  await mkdir(dir,{recursive:true,mode:0o700})
  await writeFile(temp,JSON.stringify({...item,cwd,checkout:await checkoutId(cwd)}),{mode:0o600,flag:'wx'})
  await rename(temp,registry(config,item.id))
}
export async function projectRecord(config:Config,id:string){
  const [,repo,name]=z.tuple([z.literal('worktree'),repoName,slug]).parse(id.split(':'))
  const root=await realpath(config.codeRoot)
  const cwd=await exactDir(join(root,repo,'.worktrees',name))
  const item=record.parse(JSON.parse(await readFile(registry(config,id),'utf8')))
  if(item.id!==id||await checkoutId(cwd)!==item.checkout)throw fail(409)
  return {...item,cwd,repo:join(root,repo),name:repo+' / '+name}
}
export async function worktreeRoot(config:Config,id:string){
  return (await projectRecord(config,id)).cwd
}
export async function preparedProjects(config:Config){
  const dir=join(config.agentDir,'studio-projects')
  const entries=await readdir(dir,{withFileTypes:true}).catch(()=>[])
  const projects=[]
  for(const entry of entries){
    if(!entry.isFile()||!/^[a-f0-9]{64}\.json$/.test(entry.name))continue
    try {
      const {id}=record.parse(JSON.parse(await readFile(join(dir,entry.name),'utf8')))
      const {cwd,name}=await projectRecord(config,id)
      projects.push({id,name,path:cwd})
    }catch{ /* A retired checkout must not prevent discovery of the others. */ }
  }
  return projects
}

async function destination(config:Config,input:Input){
  const repo=join(await realpath(config.codeRoot),input.targetRepo)
  if(input.targetMode==='new_repo'){await missing(repo);return {repo,head:null,local:false}}
  await exactDir(repo)
  await exactDir(join(repo,'.git'))
  const parent=join(repo,'.worktrees')
  const board=join(repo,'.beads')
  for(const path of [parent,board]){
    const info=await lstat(path).catch((e)=>{if(e.code!=='ENOENT')throw e})
    if(info&&!info.isDirectory())throw fail(403)
  }
  await missing(join(parent,input.branchOrWorktree),COLLISION)
  await missing(join(repo,'openspec','changes',input.branchOrWorktree),COLLISION)
  if(await git(repo,'branch','--list','feat/'+input.branchOrWorktree))throw fail(COLLISION)
  return {repo,head:await git(repo,'rev-parse','--verify','HEAD'),local:!!(await lstat(board).catch(()=>null))}
}

/** Issue prefix for a new board: initials of a name with several words, else the start of the name. */
export function boardPrefix(repo:string){
  const words=repo.toLowerCase().split(/[^a-z0-9]+/).filter(Boolean)
  const short=words.length>1?words.map(w=>w[0]).join(''):words[0]??''
  const prefix=short.replace(/^[0-9]+/,'').slice(0,8)
  return prefix.length>1?prefix:'proj'
}
/**
 * Gives the repository its own Beads board. `bd init` in the checkout would commit to its current branch,
 * with whatever is staged, so the board is made where bd finds no repository and moved in when complete.
 * No remote is configured: nothing leaves this Mac.
 */
async function createBoard(repo:string,parent:string,env:NodeJS.ProcessEnv){
  const board=join(repo,'.beads')
  const temp=join(parent,'.board-'+randomUUID())
  await mkdir(temp,{mode:0o700})
  try {
    await run('bd',['init','--non-interactive','--quiet','--skip-agents','--skip-hooks','--role','maintainer',
      '--prefix',boardPrefix(basename(repo))],{cwd:temp,timeout:60000,env:{...env,GIT_CEILING_DIRECTORIES:parent}})
    await exactDir(join(temp,'.beads'))
    await missing(board)
    await rename(join(temp,'.beads'),board)
  } finally { await rm(temp,{recursive:true,force:true}) }
}

async function prepare(config:Config,plan:Plan) {
  const {targetRepo,targetMode,branchOrWorktree:name}=plan.input
  const {repo,head,local}=await destination(config,plan.input)
  if(repo!==plan.repo||head!==plan.head||local!==plan.local)throw fail(409)
  const branch='feat/'+name
  const parent=join(repo,'.worktrees')
  const cwd=join(parent,name)
  const workspaceId='worktree:'+targetRepo+':'+name
  const files=new Map<string,string>()
  const dirs:string[]=[]
  const issued:string[]=[]
  const env={...process.env}
  delete env.BEADS_DIR
  const bd=(...args:string[])=>run('bd',args,{cwd:repo,timeout:30000,env:{...env,BEADS_DIR:join(repo,'.beads')}})
  async function create(...args:string[]){
    const {stdout}=await bd('create','--silent',...args)
    const id=stdout.trim()
    if(!/^[a-zA-Z0-9][a-zA-Z0-9.-]{0,99}$/.test(id))throw fail(500)
    issued.push(id)
    return id
  }
  let checkedOut=false
  let base=head
  let madeParent=false
  try {
    if(targetMode==='new_repo'){
      await mkdir(repo,{mode:0o700})
      await git(repo,'init','-q','-b','main')
      await git(repo,'commit','--allow-empty','-m','Initialize project')
      base=await git(repo,'rev-parse','HEAD')
    }
    await exactDir(repo)
    await exactDir(join(repo,'.git'))
    madeParent=!!await mkdir(parent,{recursive:true,mode:0o700})
    await exactDir(parent)
    await missing(cwd)
    await git(repo,'worktree','add','-b',branch,cwd,base!)
    checkedOut=true
    await exactDir(cwd)
    const change=join(cwd,'openspec','changes',name)
    const enter=async(from:string,...parts:string[])=>{
      let target=from
      for(const part of parts){
        target=join(target,part)
        if(target===change)await missing(target)
        if(await mkdir(target,{recursive:true,mode:0o700}))dirs.push(target)
        await exactDir(target)
      }
    }
    await enter(cwd,'openspec','changes',name)
    for(const {path} of plan.artifacts)await enter(change,...path.split('/').slice(0,-1))
    const save=async(file:string,body:string)=>{
      const path=join(change,file)
      await writeFile(path,body,{flag:'wx',mode:0o600})
      files.set(path,body)
    }
    if(!local)await createBoard(repo,parent,env)
    const parentId=await create('--type=epic','--title='+targetRepo+' · '+name,'--description=Review '+change)
    const review=await create('--type=task','--title=Confirm '+name+' requirements and acceptance evidence','--parent='+parentId)
    const implementation=await create('--type=task','--title=Implement approved scope in '+branch,'--parent='+parentId)
    await bd('dep','add',implementation,'--blocked-by',review)
    for(const {path:file,body} of plan.artifacts) {
      const tracking=file==='tasks.md'?'\n## Execution tracking\n\nUse the repository\'s own Beads board (bd) for epic '+parentId+
        '. Review '+review+' blocks implementation '+implementation+'. Preparation alone does not authorize execution.\n':''
      await save(file,body+tracking)
    }
    await save('handoff.json',JSON.stringify({parentId,review,implementation,board:'bd',base,branch})+'\n')
    await keepRecord(config,{id:workspaceId,epic:parentId,local:true,cwd})
    return {workspaceId,cwd,branch,epic:parentId,review,implementation}
  }catch(error){
    // Compensate only our writes. Preserve any concurrent user changes and the Beads audit trail.
    for(const id of issued.reverse())await bd('close',id,'--reason=Preparation failed before activation').catch(()=>{})
    if(checkedOut){
      try{
        for(const [path,body] of files){
          await exactDir(dirname(path))
          if((await lstat(path)).isFile()&&await readFile(path,'utf8')===body)await unlink(path)
        }
        for(const path of dirs.reverse())await rmdir(path).catch(()=>{})
        if(!(await git(cwd,'status','--porcelain','--ignored'))&&await git(cwd,'rev-parse','HEAD')===base){
          await git(repo,'worktree','remove',cwd)
          await git(repo,'update-ref','-d','refs/heads/'+branch,base!)
        }
      }catch{ /* Retain a dirty or changed checkout for owner inspection. */ }
    }
    if(madeParent)await rmdir(parent).catch(()=>{})
    throw error
  }
}

/** What the new session is for, so that it can be named and tied to the chat it came from (handoff-links.ts). */
export type Provision={source:string,kind:'new_change'|'continue_change',title:string,change:string,brief:string|null}

export function registerHandoff(app:FastifyInstance,config:Config,lookup:(id:string)=>Session,
    provision:(workspace:string,plan:Provision)=>string,repositories:()=>Promise<Repository[]>,continued?:ContinueHandoffs) {
  const plans=new Map<string,Plan>()
  const isContinue=(body:unknown)=>!!continued&&typeof body==='object'&&body!==null&&(body as any).intent==='continue_change'
  app.post('/api/v1/control/handoff/preview',async req=>{
    if(isContinue(req.body))return continued!.preview(req.body)
    const input=planSchema.parse(req.body)
    const target=await destination(config,input)
    const {messages,hash}=await conversation(lookup(input.sourceSessionId))
    const {diagnostics,corrections,artifacts,title}=await planned(messages,input,target,repositories)
    // A phone that cannot show problems or corrections gets a refusal, not a preview that hides them.
    if(!input.briefFingerprint&&(diagnostics.length||corrections.some(c=>c.accept)))throw fail(400)
    const folder='openspec/changes/'+input.branchOrWorktree+'/'
    const preview={planning:diagnostics.length?'blocked':'complete',diagnostics,corrections,
      artifacts:artifacts.map(a=>({path:folder+a.path,body:a.body})),
      head:target.head,board:'local',createsBoard:!target.local,
      destination:join(target.repo,'.worktrees',input.branchOrWorktree),branch:'feat/'+input.branchOrWorktree}
    if(diagnostics.length)return {...preview,nonce:null}
    const nonce=randomUUID()
    for(const plan of plans.values())if(plan.expires<Date.now())plans.delete(plan.nonce)
    if(plans.size>=32)throw fail(429)
    plans.set(nonce,{...target,title,input,hash,artifacts,corrections,nonce,expires:Date.now()+600000})
    // `files` and `brief` are what phones without `artifacts` show.
    return {...preview,nonce,files:[...preview.artifacts.map(a=>a.path),folder+'handoff.json'],
      brief:artifacts.map(a=>a.path+'\n\n'+a.body).join('\n')}
  })
  app.post('/api/v1/control/handoff',async req=>{
    if(isContinue(req.body))return continued!.confirm(req.body)
    const {nonce,accepted}=z.object({nonce:z.uuid(),approvePreparation:z.literal(true),autoStartGoalLoop:z.literal(false),
      accepted:z.object({repo:z.string(),change:z.string()}).partial().strict().optional()}).strict().parse(req.body)
    const plan=plans.get(nonce)
    plans.delete(nonce)
    if(!plan||plan.expires<Date.now())throw fail(409)
    if(plan.corrections.some(c=>c.accept&&accepted?.[c.field]!==c.to))throw fail(428)
    if((await conversation(lookup(plan.input.sourceSessionId))).hash!==plan.hash)throw fail(409)
    const result=await prepare(config,plan)
    // A change OpenSpec rejects is kept: the owner needs its files to fix it, and the review still blocks the work.
    return {...result,readiness:await readiness(config,result.cwd,plan.input.branchOrWorktree),
      sessionId:provision(result.workspaceId,{source:plan.input.sourceSessionId,kind:'new_change',title:plan.title,
        change:plan.input.branchOrWorktree,brief:plan.input.briefFingerprint??null}),started:false}
  })
}
