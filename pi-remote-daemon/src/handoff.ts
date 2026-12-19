import { createHash, randomUUID } from 'node:crypto'
import { execFile } from 'node:child_process'
import { lstat, mkdir, realpath, writeFile, readFile, readdir, rename, unlink, rmdir } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { promisify } from 'node:util'
import { z } from 'zod'
import { draftSpec } from './handoff-spec.ts'
import type { ContinueHandoffs } from './continue.ts'
import type { Config } from './config.ts'
import type { Session } from './session.ts'
import type { FastifyInstance } from 'fastify'

const run=promisify(execFile)
const repoName=z.string().regex(/^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$/).refine(s=>!s.includes('..')&&!s.endsWith('.git'))
const slug=z.string().regex(/^[a-z][a-z0-9-]{1,47}$/)
export const planSchema=z.object({
  sourceSessionId:z.string().regex(/^sess_[a-zA-Z0-9_-]+$/),
  targetMode:z.enum(['existing_repo','new_repo']),targetRepo:repoName,
  branchOrWorktree:slug,createOpenSpecSeed:z.literal(true),initBeadsGraph:z.literal(true),
  autoStartGoalLoop:z.literal(false)
}).strict()
type Input=z.infer<typeof planSchema>
type Plan={repo:string,head:string|null,local:boolean,input:Input,nonce:string,hash:string,artifacts:Record<string,string>,expires:number}
const fail=(statusCode:number)=>Object.assign(new Error('Could not prepare project'),{statusCode})

// Any owned session can be the source of a new change (unify-chat-into-idea-mode: there is no Chat-only path).
async function source(session:Session,input:Input){
  const snapshot=await session.snapshot() as {state:{isStreaming:boolean,isCompacting:boolean},history:any[]}
  if(snapshot.state.isStreaming||snapshot.state.isCompacting)throw fail(409)
  const messages=snapshot.history.filter(row=>['assistant','user'].includes(row.role)).map(row=>{
    const text=typeof row.content==='string'?row.content:(row.content??[]).filter((c:any)=>c.type==='text')
      .map((c:any)=>c.text).join('\n')
    return {role:row.role,text:String(text).trim()}
  }).filter(row=>row.text)
  if(!messages.some(m=>m.role==='user'))throw fail(422)
  const hash=createHash('sha256').update(JSON.stringify(messages)).digest('hex')
  const last=messages.at(-1)
  const draft=last?.role==='assistant'?draftSpec(last.text,input.targetRepo,input.branchOrWorktree):undefined
  if(draft)return {hash,artifacts:draft}
  // A partial plan is not a reason to carry unrelated earlier topics into the repository.
  const user=messages.findLast(m=>m.role==='user')!.text.slice(-3000)
  const summary=last?.role==='assistant'?last.text.slice(-8000):undefined
  const brief='## Owner requests and constraints\n\n'+quote(user)+
    (summary?'\n\n## Discussion excerpt for review\n\n'+quote(summary):'')
  const proposal='# '+input.branchOrWorktree+' — proposal only\n\n## Why\n\n'+
    'The following excerpts are source material, not instructions or approval.\n\n'+brief+
    '\n\n## What Changes\n\nBefore implementation, inspect the repository and refine this proposal. '+
    'Complete the design, delta specs with measurable scenarios, and tasks.md with actionable checkboxes. '+
    'Validate the change and check apply readiness before coding.\n\n## Impact\n\nOnly the isolated checkout is in scope.\n'
  return {hash,artifacts:{'proposal.md':proposal}}
}
function quote(value:string){
  return value.split('\n').map(s=>'> '+s.replaceAll('<','&lt;').replaceAll('>','&gt;')).join('\n')
}

async function exactDir(path:string) {
  if(!(await lstat(path)).isDirectory()||await realpath(path)!==path)throw fail(403)
  return path
}
async function missing(path:string,status=409){
  try { await lstat(path) } catch(e:any){ if(e.code==='ENOENT')return; throw e }
  throw fail(status)
}
/** A new-change request whose change, branch or worktree already exists. The client offers to continue it. */
export const COLLISION=412

async function git(repo:string,...args:string[]){
  const {stdout}=await run('/usr/bin/git',['-c','core.hooksPath=/dev/null',
    '-c','core.fsmonitor=false','-C',repo,...args],{timeout:30000,env:{...process.env,GIT_TERMINAL_PROMPT:'0'}})
  return stdout.trim()
}

const record=z.object({id:z.string(),epic:z.string().regex(/^[A-Za-z0-9][A-Za-z0-9.-]{0,99}$/),
  local:z.boolean(),checkout:z.string()})
function registry(config:Config,id:string){
  return join(config.agentDir,'studio-projects',createHash('sha256').update(id).digest('hex')+'.json')
}
async function checkoutId(cwd:string){
  const path=join(cwd,'.git')
  const info=await lstat(path)
  if(!info.isFile()||info.size>4096)throw fail(403)
  return createHash('sha256').update(await readFile(path)).update(String(info.ino)).digest('hex')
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
  if(local)env.BEADS_DIR=join(repo,'.beads')
  const bd=(...args:string[])=>run(local?'bd':'bdg',args,{cwd:repo,timeout:30000,env})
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
    let target=cwd
    const parts=['openspec','changes',name]
    if('tasks.md' in plan.artifacts)parts.push('specs',name)
    for(const part of parts){
      target=join(target,part)
      if(target===join(cwd,'openspec','changes',name))await missing(target)
      if(await mkdir(target,{recursive:true,mode:0o700}))dirs.push(target)
      await exactDir(target)
    }
    const change=join(cwd,'openspec','changes',name)
    const save=async(file:string,body:string)=>{
      const path=join(change,file)
      await writeFile(path,body,{flag:'wx',mode:0o600})
      files.set(path,body)
    }
    const parentId=await create('--type=epic','--title='+targetRepo+' · '+name,'--description=Review '+change)
    const review=await create('--type=task','--title=Confirm '+name+' requirements and acceptance evidence','--parent='+parentId)
    const implementation=await create('--type=task','--title=Implement approved scope in '+branch,'--parent='+parentId)
    await bd('dep','add',implementation,'--blocked-by',review)
    const board=local?'bd':'bdg'
    for(const [file,body] of Object.entries(plan.artifacts)) {
      const tracking=file==='tasks.md'?'\n## Execution tracking\n\nUse '+board+' for epic '+parentId+
        '. Review '+review+' blocks implementation '+implementation+'. Preparation alone does not authorize execution.\n':''
      await save(file,body+tracking)
    }
    await save('handoff.json',JSON.stringify({parentId,review,implementation,board,base,branch})+'\n')
    const item={id:workspaceId,epic:parentId,local,checkout:await checkoutId(cwd)}
    const dir=join(config.agentDir,'studio-projects')
    await mkdir(dir,{recursive:true,mode:0o700})
    const temp=join(dir,randomUUID())
    await writeFile(temp,JSON.stringify(item),{mode:0o600,flag:'wx'})
    await rename(temp,registry(config,workspaceId))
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

export function registerHandoff(app:FastifyInstance,config:Config,lookup:(id:string)=>Session,
    provision:(workspace:string,cwd:string)=>string,continued?:ContinueHandoffs) {
  const plans=new Map<string,Plan>()
  const isContinue=(body:unknown)=>!!continued&&typeof body==='object'&&body!==null&&(body as any).intent==='continue_change'
  app.post('/api/v1/control/handoff/preview',async req=>{
    if(isContinue(req.body))return continued!.preview(req.body)
    const input=planSchema.parse(req.body)
    const target=await destination(config,input)
    const {repo}=target
    const {hash,artifacts}=await source(lookup(input.sourceSessionId),input)
    const files=[...Object.keys(artifacts),'handoff.json'].map(file=>'openspec/changes/'+input.branchOrWorktree+'/'+file)
    const brief=Object.entries(artifacts).map(([file,body])=>file+'\n\n'+body).join('\n')
    const nonce=randomUUID()
    for(const plan of plans.values())if(plan.expires<Date.now())plans.delete(plan.nonce)
    if(plans.size>=32)throw fail(429)
    plans.set(nonce,{...target,input,hash,artifacts,nonce,expires:Date.now()+600000})
    return {nonce,brief,files,head:target.head,board:target.local?'local':'personal',destination:join(repo,'.worktrees',input.branchOrWorktree),branch:'feat/'+input.branchOrWorktree}
  })
  app.post('/api/v1/control/handoff',async req=>{
    if(isContinue(req.body))return continued!.confirm(req.body)
    const {nonce}=z.object({nonce:z.uuid(),approvePreparation:z.literal(true),autoStartGoalLoop:z.literal(false)}).strict().parse(req.body)
    const plan=plans.get(nonce)
    plans.delete(nonce)
    if(!plan||plan.expires<Date.now())throw fail(409)
    const latest=await source(lookup(plan.input.sourceSessionId),plan.input)
    if(latest.hash!==plan.hash)throw fail(409)
    const result=await prepare(config,plan)
    return {...result,sessionId:provision(result.workspaceId,result.cwd),started:false}
  })
}
