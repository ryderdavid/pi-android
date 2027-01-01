// The feature catalogue is independent of the release queue. A repository need never have built.
import {execFile} from 'node:child_process'
import {createHash} from 'node:crypto'
import {lstat,readFile,readdir,realpath} from 'node:fs/promises'
import {basename,dirname,join,sep} from 'node:path'
import {promisify} from 'node:util'
import {MAIN_REFS} from './build-line.ts'
import {ASIDE,issuesIn,openSteps} from './build-work.ts'
import {bd,boardOf,linkChange,type PlanChange,type Raw} from './plan-progress.ts'
import type {Receipt} from './release-history.ts'

const run=promisify(execFile)
const git=async(root:string,...args:string[])=>(await run('/usr/bin/git',
  ['--no-optional-locks','-c','core.fsmonitor=false','-C',root,...args],
  {timeout:args[0]==='status'?2500:12000,maxBuffer:16*1024*1024,killSignal:'SIGKILL'})).stdout.trim()
const slug=/^[A-Za-z0-9][A-Za-z0-9._-]{0,100}$/
export const key=(...parts:string[])=>createHash('sha256').update(parts.join('\0')).digest('hex').slice(0,24)
export type Repo={name:string,path:string,folders:Map<string,string>}
export type Change={id:string,project:string,name:string,title:string,dir?:string,archive?:string,plan:PlanChange,issues:Raw[],boardUnknown:boolean,
  integration?:string[],/** The commits of main that came right after [commit], nearest first. */ later?:string[],left:number,at:number,planned?:number,landed?:number,commit?:string,branch?:string,files?:number,ahead?:number,archived?:number,
  targets:Set<string>,events:Receipt[],docs:string[],partial?:boolean}
export function blank(project:string,name:string,title:string):Change{
  return {id:key(project,name),project,name,title,plan:linkChange(name,'',[]),issues:[],boardUnknown:false,left:0,at:0,targets:new Set(),events:[],docs:[]}
}
async function dirs(path:string){
  if(await realpath(path).catch(()=>null)!==path)return []
  return (await readdir(path,{withFileTypes:true})).filter(e=>e.isDirectory()&&slug.test(e.name)).map(e=>e.name)
}
/** Neither a client path nor a tracked symlink can select a file outside the change. */
export async function document(dir:string,file:string){
  if(!/^(proposal|design|tasks|specs\/[\w.-]+\/spec)\.md$/.test(file)||file.includes('..'))return
  const path=join(dir,file)
  if(await realpath(path).catch(()=>null)!==path)return
  const info=await lstat(path)
  if(!info.isFile()||info.size>256*1024)return
  return {text:await readFile(path,'utf8'),at:info.mtimeMs}
}
/** The first page needs neither history, Git nor a running board. Keep the
 * archive names for identity, but do not open archived documents twice. */
export async function previewPlans(repo:Repo){
  const marker=await lstat(join(repo.path,'.git')).catch(()=>null)
  if(marker?.isFile())return []
  return plans(repo,[],[],true,true)
}
async function plans(repo:Repo,trees:string[],board:Raw[],unknown:boolean,preview=false){
  const base=(p:string)=>join(p,'openspec','changes')
  const archive=join(base(repo.path),'archive'), past=await dirs(archive)
  const current=new Map<string,string>(), names=new Set(past.map(n=>n.replace(/^\d{4}-\d\d-\d\d-/,'')))
  for(const root of [repo.path,...trees])for(const name of await dirs(base(root))){
    if(name==='archive'||root!==repo.path&&names.has(name))continue
    if(!current.has(name)||basename(root)===name)current.set(name,join(base(root),name))
  }
  const entries=[...current].map(([name,dir])=>({name,dir,archive:''})).concat(past.sort().reverse().map(n=>({name:n.replace(/^\d{4}-\d\d-\d\d-/,''),dir:join(archive,n),archive:n})))
  const rows:Change[]=[]
  // Follow the first instance into its archive. A reused name is scoped by the
  // preceding archive, which does not change when this instance is archived.
  const previous=new Map<string,string>()
  const preceding=new Map<string,string>()
  for(const archived of [...past].sort()){
    const name=archived.replace(/^\d{4}-\d\d-\d\d-/,'')
    if(previous.has(name))preceding.set(archived,previous.get(name)!)
    previous.set(name,archived)
  }
  for(const e of entries){
    if(preview&&e.archive)continue
    const {dir,name}=e
    const [proposal,tasks]=await Promise.all(['proposal.md','tasks.md'].map(f=>document(dir,f)))
    const title=proposal?.text.match(/^# (.+)$/m)?.[1].replace(/^(change|proposal):\s*/i,'').trim()
    const c=blank(repo.name,name,title&&!/^(proposal|change)$/i.test(title)?title.slice(0,140):name.replace(/-/g,' '))
    const prior=e.archive?preceding.get(e.archive):previous.get(name)
    if(prior)c.id=key(repo.name,name,prior)
    c.dir=dir;c.archive=e.archive||undefined;c.boardUnknown=unknown
    c.at=Math.max(proposal?.at??0,tasks?.at??0)
    const md=tasks?.text??''
    c.plan=linkChange(name,md,board); c.left=openSteps(md).left
    const parents=new Set(board.filter(i=>c.plan.issues.includes(i.id)).map(i=>i.parent))
    c.issues=board.filter(i=>parents.has(i.id)||c.plan.issues.includes(i.id)||i.issue_type==='epic'&&(i.title.split(' · ').at(-1)===name||i.title.startsWith(name+':')))
    if(preview){
      c.partial=true
      if(proposal)c.docs.push('proposal.md')
      if(tasks)c.docs.push('tasks.md')
      rows.push(c)
      continue
    }
    c.docs=(await readdir(dir,{withFileTypes:true})).filter(f=>f.isFile()&&['proposal.md','tasks.md','design.md'].includes(f.name)).map(f=>f.name)
    for(const capability of await dirs(join(dir,'specs')))c.docs.push('specs/'+capability+'/spec.md')
    rows.push(c)
  }
  return rows
}
const named=(paths:string[])=>new Set(paths.map(p=>/^openspec\/changes\/(?!archive\/)([^/]+)\//.exec(p)?.[1]).filter(n=>n!==undefined))
function related(rows:Change[],paths:string[],subject:string){
  const changes=named(paths), ids=issuesIn(subject)
  return rows.filter(c=>changes.size===1&&changes.has(c.name)||c.issues.some(i=>ids.includes(i.id)))
}
async function commits(repo:Repo,main:string,rows:Change[],events:Receipt[]){
  // Walk once, not once per change. Never infer release inclusion from dates or build numbers.
  const log=await git(repo.path,'log','-3000','--topo-order','--format=%x01%H%x02%ct%x02%P%x02%s','--name-only',main,'--')
  // land merges current main into the checked branch. Only its first parent
  // is that branch; do not attribute the result to unrelated work on main.
  const integrated=new Map<string,string[]>()
  const latest=new Map<string,Map<string,string>>(), packages=new Map<string,Set<string>>(), touched=new Set<string>()
  const walked:string[]=[]
  const generation=new Map(rows.filter(c=>!c.archive).map(c=>[c.name,c]))
  for(const block of log.split('\x01').slice(1)){
    const [head,...rest]=block.split('\n'), [sha,time,parents,subject]=head.split('\x02'), paths=rest.filter(Boolean), at=Number(time)*1000
    walked.push(sha)
    if(parents.includes(' ')){
      if(/^Take in the latest (main|master)$/.test(subject))integrated.set(parents.split(' ')[0],[sha,...integrated.get(sha)??[]])
      continue
    }
    for(const c of rows)if(c.archive&&paths.includes('openspec/changes/archive/'+c.archive+'/proposal.md')){
      if(main.startsWith('refs/remotes/'))c.archived=at
      generation.set(c.name,c)
    }
    for(const c of related(rows,paths,subject)){
      if(generation.get(c.name)!==c)continue
      if(!touched.has(c.id)){c.at=at;touched.add(c.id)}
      if(paths.includes('openspec/changes/'+c.name+'/proposal.md'))c.planned=at
      const code=paths.filter(p=>!ASIDE.test(p))
      if(!code.length||/^Build \d+\b/.test(subject))continue
      if(!c.commit){c.commit=sha;c.landed=at;c.integration=integrated.get(sha);c.later=walked.slice(-41,-1).reverse()}
      if(repo.name==='pi-android'){
        // Newest first. A daemon-only follow-up does not change the APK (and vice versa).
        const heads=latest.get(c.id)??new Map<string,string>()
        latest.set(c.id,heads)
        for(const path of code){
          const target=/^(app|remote-transport|protocol)\//.test(path)?'phone':path.startsWith('pi-remote-daemon/')?'daemon':null
          if(target&&!heads.has(target)){heads.set(target,sha);c.targets.add(target)}
        }
      }else if(repo.name==='pi-studio-extensions'){
        const names=packages.get(c.id)??new Set<string>()
        for(const path of code){
          if(path==='tools/assistant.ts')continue // selects the assistant's package copies
          names.add(/^packages\/([^/]+)\//.exec(path)?.[1]??'') // other code needs separate proof
        }
        packages.set(c.id,names)
      }
    }
  }
  const missing=new Map<string,Set<string>>()
  for(const event of events){
    if(event.activePackages){
      if(!/^[0-9a-f]{12,64}$/.test(event.commit))continue
      const sha=await git(repo.path,'rev-parse','--verify',event.commit+'^{commit}').catch(()=>'')
      if(!sha.startsWith(event.commit))continue
    }else if(!/^[0-9a-f]{40,64}$/.test(event.commit))continue
    if(!missing.has(event.commit)){
      const delta=await git(repo.path,'rev-list',main,'^'+event.commit).catch(()=>null)
      if(delta===null)continue
      missing.set(event.commit,new Set(delta.split('\n')))
    }
    for(const c of rows){
      const explicit=event.changes?.includes(c.name)&&(!c.planned||event.at>=c.planned)&&(!c.archived||event.at<=c.archived)
      if(event.activePackages){
        const names=packages.get(c.id)
        if(!names?.size||![...names].every(n=>n&&event.activePackages!.includes(n)))continue
      }
      if((event.target==='direct'||event.target==='none'||event.target==='tests'||event.target.startsWith('destination:'))&&event.changes&&!explicit)continue
      if(event.target.startsWith('destination:')&&!explicit)continue
      if(event.target==='tests'&&event.commit!==c.commit&&!c.integration?.includes(event.commit))continue
      const heads=latest.get(c.id),target=event.target==='build'?'phone':event.target
      if(heads?.size&&(target==='phone'||target==='daemon')&&!heads.has(target)&&!explicit)continue
      const commit=heads?.get(target)??c.commit
      if(commit?!missing.get(event.commit)!.has(commit):explicit)c.events.push(event)
    }
  }
}
async function branch(repo:Repo,root:string,main:string,rows:Change[]){
  const [status,branch,ids]=await Promise.all([git(root,'status','--porcelain','--untracked-files=all','--',':(exclude).beads',':(exclude).claude'),git(root,'branch','--show-current'),git(root,'rev-list','--cherry-pick','--right-only','--no-merges',main+'...HEAD')])
  if(!status&&!ids)return
  const files=status?status.split('\n'):[], ahead=ids?ids.split('\n'):[]
  const log=ids?await git(root,'log','--no-merges','--format=%x01%H%x02%s','--name-only','HEAD','^'+main):''
  const active=rows.filter(c=>!c.archive)
  const found=new Set(related(active,files.map(f=>f.trim().replace(/^\S+ /,'')),''))
  for(const block of log.split('\x01').slice(1)){
    const [head,...paths]=block.split('\n'),[sha,s]=head.split('\x02')
    if(ahead.includes(sha))for(const c of related(active,paths,s))found.add(c)
  }
  if(!found.size){
    const c=rows.find(c=>!c.archive&&(c.name===basename(root)||c.name===branch.split('/').at(-1)))??blank(repo.name,'branch:'+(branch||basename(root)),branch||basename(root))
    if(!rows.includes(c))rows.push(c)
    found.add(c)
  }
  for(const c of found){c.branch=branch;c.files=(c.files??0)+files.length;c.ahead=(c.ahead??0)+ahead.length}
}
export async function indexRepo(repo:Repo,events:Receipt[],bdCommand='bd',
  onPlans?:(rows:Change[])=>void){
  const root=repo.path, marker=await lstat(join(root,'.git')).catch(()=>null)
  if(marker?.isFile())return [] // secondary worktrees are indexed from their common repository
  const trees=marker?.isDirectory()?(await git(root,'worktree','list','--porcelain')).split('\n').filter(l=>l.startsWith('worktree ')).map(l=>l.slice(9)).slice(1):[]
  const safe:string[]=[]
  for(const dir of trees)if(dir.startsWith(dirname(root)+sep)&&await realpath(dir).catch(()=>null)===dir){
    safe.push(dir);if(!repo.folders.has(dir))repo.folders.set(dir,dir.startsWith(root+sep)?'unavailable':'repo:'+basename(dir))
  }
  const own=marker||await lstat(join(root,'.beads')).catch(()=>null)?await boardOf(root):undefined, board=own&&await realpath(own).catch(()=>null)===join(root,'.beads')?await bd(bdCommand,root,own,['list','--all','--limit','0']):undefined
  const present=await lstat(join(root,'.beads')).catch(()=>null)
  const rows=await plans(repo,safe,board??[],!!(own||present)&&!board)
  if(!marker?.isDirectory())return rows
  const refs=(await git(root,'for-each-ref','--format=%(refname)',...MAIN_REFS)).split('\n'),main=MAIN_REFS.find(r=>refs.includes(r))
  if(!main)return rows
  if(rows.length)await commits(repo,main,rows,events)
  const rootBranch=await git(root,'branch','--show-current')
  if(rootBranch!=='main'&&rootBranch!=='master')safe.push(root)
  // Publish immutable copies before an expensive status walk. Never let the
  // client treat a not-yet-checked branch as clean.
  if(safe.length&&rows.length)onPlans?.(rows.map(c=>({...c,partial:true})))
  for(const tree of safe){
    try{await branch(repo,tree,main,rows)}
    catch{for(const c of rows)c.partial=true}
  }
  return rows
}
