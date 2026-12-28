import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { lstat, readdir, realpath, readFile, stat } from 'node:fs/promises'
import { basename, join, sep } from 'node:path'
import type { Config } from './config.ts'
import { z } from 'zod'

const run=promisify(execFile)
const issue=z.object({
  id:z.string(), title:z.string(), priority:z.number(),status:z.string(),assignee:z.string().optional(),
  updated_at:z.string().optional(), dependencies:z.array(z.object({
    depends_on_id:z.string(),type:z.string()
  })).optional()
})

async function specs(cwd:string){
  const changes=join(cwd,'openspec','changes')
  if(await realpath(changes)!==changes)throw Error('External path')
  const rows=[]
  for(const entry of await readdir(changes,{withFileTypes:true})){
    if(!entry.isDirectory()||entry.name==='archive'||!(/^[a-z0-9-]+$/.test(entry.name)))continue
    const path=join(changes,entry.name,'proposal.md')
    const info=await lstat(path).catch(()=>null)
    if(!info?.isFile()||info.size>131072)continue
    const body=await readFile(path,'utf8')
    rows.push({name:entry.name,summary:body.split('\n').find(s=>s.trim()&&!s.startsWith('#'))?.slice(0,280)??'',
      updated:info.mtime.toISOString()})
    if(rows.length>=60)break
  }
  return rows
}

type Prepared={epic?:string,local:boolean,repo:string}
export async function issues(config:Config,cwd:string,prepared?:Prepared){
  if(prepared)cwd=prepared.repo
  const board=join(cwd,'.beads')
  const own=(await lstat(board).catch(()=>null))?.isDirectory()===true
  // A project prepared on the personal board stays there when its repository gets its own board later.
  if(prepared?.local&&!own)return null
  const local=prepared?prepared.local:own
  const epic=prepared?.epic??config.projectEpics[basename(cwd)]
  if(!local && !epic)return null
  const args=['list','--readonly','--all','--json','--limit','120']
  if(epic)args.push('--parent',epic)
  const result=await run(local?'bd':'bdg',args,{cwd,timeout:15000,maxBuffer:4000000})
  return z.array(issue).parse(JSON.parse(result.stdout)).map(row=>({
    id:row.id,title:row.title.slice(0,240),status:row.status,priority:row.priority,
    owner:row.assignee,updated:row.updated_at,
    blockers:row.dependencies?.filter(d=>d.type==='blocks').map(d=>d.depends_on_id)??[]
  }))
}

async function revision(cwd:string){
  // A plain folder can be nested under another checkout. Never attribute its
  // parent's branch, commits or tags to the selected workspace.
  const marker=await lstat(join(cwd,'.git')).catch(()=>null)
  if(!marker||(!marker.isDirectory()&&!marker.isFile()))return null
  const git=async(...args:string[])=>(await run('/usr/bin/git',['--no-optional-locks','-c','core.fsmonitor=false',
    '-C',cwd,...args],{timeout:6000,maxBuffer:262144})).stdout.trim()
  const branch=await git('branch','--show-current')
  const head=await git('rev-parse','--short','HEAD')
  const tags=(await git('tag','--merged','HEAD','--sort=-creatordate')).split('\n').filter(Boolean)
  const refs=await git('for-each-ref','--format=%(refname:short)','refs/heads/main','refs/heads/master')
  const base=refs.split('\n')[0]
  let progress=null
  if(base&&base!==branch){
    const [behind,ahead]=(await git('rev-list','--left-right','--count',base+'...HEAD')).split(/\s+/).map(Number)
    progress={base,behind,ahead,merged:ahead===0}
  }
  return {branch,head,progress,releaseCount:tags.length,recentTags:tags.slice(0,4)}
}

export async function inspectProject(config:Config,cwd:string,prepared?:Prepared) {
  const root=await realpath(config.codeRoot)
  if(!cwd.startsWith(root+sep)||!(await stat(cwd)).isDirectory())throw Error('Unknown project')
  const [proposals,work,git]=await Promise.all([specs(cwd).catch(()=>null),issues(config,cwd,prepared).catch(()=>null),revision(cwd).catch(()=>null)])
  return {project:basename(cwd),proposals,work,git,refreshedAt:new Date().toISOString()}
}
