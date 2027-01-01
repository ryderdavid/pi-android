import {basename,dirname,join,relative} from 'node:path'
import type {FastifyInstance} from 'fastify'
import {z} from 'zod'
import {chatId,type AttentionItem} from './attention.ts'
import {blank,document,indexRepo,previewPlans,key,type Change,type Repo} from './change-index.ts'
import {history,type Receipt} from './release-history.ts'
import {changeConversations,type SpecChat} from './spec-chats.ts'
import {readLinks} from './handoff-links.ts'
import {readLine} from './build-line.ts'
import {idOf} from './build-work.ts'
import type {BuildWatch} from './build-watch.ts'

export type Request={key:string,file:string,text:string,check?:string,advice?:string,surface?:string,release?:string}
type Entry=Change&{checkedBranch?:string,/** A landing that had it passed its checks. */ checked?:boolean,chats:SpecChat[],requests:Request[],/** Answered, and its chat has not dealt with it yet. */ sent:Request[],checks:string[],ready?:string,build?:string,order?:number,queue?:string}
const row=(change:Change):Entry=>({...change,chats:[],requests:[],sent:[],checks:[]})
const stages=['closed','installed','built','main','work','planned']
export function status(c:Change,checks:string[],current:Receipt[]){
  const ok=c.events.filter(e=>!e.failed), events=ok.filter(e=>e.target!=='none')
  const named=c.events.filter(e=>e.target.startsWith('destination:'))
  const required=[...new Set([...c.targets,...(c.events.findLast(e=>e.requires)?.requires??[]),...named.map(e=>e.target)])]
  if(!required.length&&events.some(e=>e.target==='direct'))required.push('direct')
  const approvals=new Set<string>()
  const verified=required.filter(t=>{
    const destination=t.startsWith('destination:')
    const latest=current.findLast(e=>e.target===t&&(destination||!e.failed)&&basename(e.project)===c.project&&
      (t!=='direct'||(e.activePackages?events.some(o=>o.activePackages):!e.changes||e.changes.includes(c.name))))
    if(!latest||latest.failed||(destination&&latest.observation!=='verified'))return false
    const match=events.find(e=>e.id===latest.id&&e.target===t&&e.commit===latest.commit)
    if(!match)return false
    if(match.noCheck)approvals.add(t)
    return true
  })
  const built=events.some(e=>e.target==='build')
  const installed=required.length>0&&verified.length===required.length&&(!required.includes('phone')||built)
  const skip=required.length===0&&ok.some(e=>e.target==='none')
  const open=c.issues.filter(i=>i.status!=='closed').length
  const checked=checks.length?checks.every(s=>s==='signed-off'):skip||(installed&&approvals.size===required.length)
  const left=[...(c.boardUnknown||c.partial?['unknown']:[]),...(c.left?['tasks']:[]),...(open?['issues']:[]),
    ...(!installed&&!skip?['delivery']:[]),...(!checked?['check']:[]),...(!c.archive?['archive']:!c.archived?['push']:[])]
  const fixing=checks.includes('problem'),work=!!(c.files||c.ahead||fixing||c.left&&(c.plan.completedTasks||c.commit||c.issues.some(i=>i.status==='in_progress')))
  const stage=!left.length&&!work?'closed':work?'work':installed?'installed':built?'built':c.commit?'main':c.plan.completedTasks||c.issues.some(i=>i.status==='in_progress')?'work':'planned'
  return {stage,left,open,required,verified,installed,built,skip,fixing,noCheck:!checks.length&&checked}
}

/** Work on main that no build has yet waits for one, unless its newest code is already everywhere it belongs, such as a
 * change of the Mac service alone. */
const awaitsBuild=(c:{ready?:string,build?:string},installed:boolean)=>!!c.build||!!c.ready&&!installed

/** The board is a projection. A queued build, a timestamp, or a checklist is not proof.
 * A missing test result holds nothing back: most work has none on record. A failed one does (the owner, 2027-01-01). */
export function boardStage(c:Change&{checked?:boolean,ready?:string,build?:string},s:ReturnType<typeof status>,stage:string){
  const receipt=c.events.findLast(e=>e.target==='tests'&&(e.commit===c.commit||c.integration?.includes(e.commit)))
  const tests=receipt?(receipt.failed?'failed':'passed'):c.checked?'passed':'unknown'
  const lane=tests==='failed'||s.fixing||c.ahead||c.files||c.left||c.partial||c.boardUnknown?'work':
    stage==='closed'&&!awaitsBuild(c,s.installed)?'closed':
    !c.commit?'work':
    s.installed&&!awaitsBuild(c,true)?'delivered':'pending'
  return {lane,tests}
}

/** SDK source paths identify the immutable copy actually in use. Neither the
 * current symlink nor the packages configured for the next start count. */
export function activeCopy(project:string,agentDir:string,loaded:{extensions:{resolvedPath:string,tools:{name:string}[]}[]},catalog:{active:string[],callable:string[]}):Receipt|undefined{
  const enabled=new Set([...catalog.active,...catalog.callable]), packages=new Set<string>()
  let commit:string|undefined
  for(const ext of loaded.extensions){
    // A hook-only extension (e.g. approvals) has no tool of its own.
    if(ext.tools.length&&!ext.tools.some(t=>enabled.has(t.name)))continue
    const path=relative(join(dirname(agentDir),'packages'),ext.resolvedPath)
    const match=/^([a-f0-9]{12,64})\/packages\/([\w.-]+)\//.exec(path)
    if(!match)continue
    if(commit&&match[1]!==commit)return // a mixed copy has no single proven revision
    commit=match[1];packages.add(match[2])
  }
  if(!commit)return
  const activePackages=[...packages].sort()
  return {project,id:key(commit,...activePackages),commit,label:commit,at:Date.now(),target:'direct',activePackages}
}

type Host={dir:string,roots:string[],repos:()=>Promise<Repo[]>,attention:()=>Promise<AttentionItem[]>,watch:Pick<BuildWatch,'ready'|'items'>,
  refreshBuilds?:()=>Promise<void>,
  activeCopy?:(project:string)=>Promise<Receipt|undefined>,
  /** Puts the owner's answer to a checklist into its chat. Throws when that is not possible now. */
  answer?:(chat:{id:string,sessionFile:string,workspaceId:string},what:{/** For the card. None: the list was plain text. */ action?:object,/** The same in words. */ message:string})=>Promise<void>,
  index?:typeof indexRepo}
const idOfFile=(file:string)=>chatId(file)??file
const unique=<T>(items:T[])=>[...new Set(items)]
/** Names this very state of a checklist: what is answered leaves it, and a new card has another surface. */
const checkKey=(file:string,check:{surface?:string,items:{id:string,state:string}[]})=>[idOfFile(file),check.surface,...check.items.filter(i=>i.state==='waiting').map(i=>i.id)].join(' ')
/** A busy chat takes the answer when its turn ends. After this long it is asked for again. */
const SENT_MS=30*60_000
/** A chat that was asked for its checklist and wrote none in this time can be asked again. */
const ASKED_MS=10*60_000
function attach(c:Entry,chat:SpecChat){
  if(!c.chats.some(o=>idOfFile(o.file)===idOfFile(chat.file)))c.chats.push(chat)
}
async function sources(host:Host,repos:Repo[]){
  const folders=new Map(repos.flatMap(r=>[...r.folders]))
  const [chats,attention]=await Promise.all([changeConversations(host.roots,folders),host.attention(),host.refreshBuilds?.()])
  const byFile=new Map(chats.map(x=>[idOfFile(x.chat.file),x.chat]))
  return {chats,attention,byFile,links:readLinks(host.dir),line:readLine(host.dir)}
}
type Sources=Awaited<ReturnType<typeof sources>>
/** Join by stable project and work, never by the chat's title. */
function connect(host:Host,repos:Repo[],entries:Entry[],data:Sources,sent:Map<string,number>=new Map()){
  const {chats,attention,byFile,links,line}=data
  for(const repo of repos){
    const rows=entries.filter(c=>c.project===repo.name),plans=rows.map(c=>c.plan)
    const landings=chats.flatMap(({chat,landed})=>landed&&repo.folders.has(chat.cwd)?[...landed.values()]:[])
    for(const c of rows)if(c.commit&&landings.length){
      // A landing brings several commits. It had this one if its newest is this one, or so few commits later.
      const line=[c.commit,...c.later??[]]
      const found=landings.filter(l=>{
        const n=line.findIndex(sha=>sha.startsWith(l.commit))
        return n>=0&&n<l.commits||c.integration?.some(sha=>sha.startsWith(l.commit))
      })
      c.checked=!!found.length;c.checkedBranch=found.find(l=>l.branch)?.branch
    }
    const byName=(name:string,at?:number)=>{
      const candidates=rows.filter(c=>c.name===name)
      if(candidates.length<2)return candidates[0]
      return at?candidates.filter(c=>c.archived&&c.archived>=at).sort((a,b)=>a.archived!-b.archived!)[0]??candidates.find(c=>!c.archive):candidates.find(c=>!c.archive)
    }
    const add=(c:Entry,file?:string|null)=>{
      const chat=file&&byFile.get(idOfFile(file));if(chat)attach(c,chat)
    }
    for(const c of rows)for(const e of c.events)if(e.chat&&(e.changes?.includes(c.name)||e.commit===c.commit||e.parts?.includes(idOf(repo.path,'change '+c.name))))add(c,e.chat)
    for(const link of links){
      if(link.worker.workspaceId.split(':')[1]!==repo.name)continue
      const c=byName(link.change,link.at);if(!c)continue
      for(const p of [link.worker,link.source])if(p.file){
        const found=byFile.get(idOfFile(p.file))
        attach(c,found??{workspaceId:p.workspaceId,file:p.file,cwd:'',activeAt:link.at,workedAt:link.at,name:link.title,firstMessage:null})
      }
    }
    for(const {chat,work,check,answered,started} of chats){
      const gone=check&&(answered||Date.now()-(sent.get(checkKey(chat.file,check))??0)<SENT_MS)
      if(!repo.folders.has(chat.cwd))continue
      const names=[...work(plans)].sort((a,b)=>b[1]-a[1])
      for(const [name,at] of names){
        const c=byName(name,at);if(c)attach(c,{...chat,workedAt:at,current:name===names[0][0]})
      }
      const declared=check?.projects.filter(p=>repo.folders.has(p.dir)).map(p=>p.change)??[]
      for(const c of rows){
        if(!check||!declared.length)continue
        const matched=check.items.filter(i=>i.issues?.some(id=>c.issues.some(issue=>issue.id===id)))
        if(byName(c.name,started)!==c||!declared.includes(c.name)&&!matched.length)continue
        attach(c,chat)
        const items=matched.length?matched:check.items
        c.checks.push(check.status==='open'&&items.some(i=>i.state==='problem')?'problem':check.status)
        if(check.status==='open')for(const i of items)if(i.state==='waiting')(gone?c.sent:c.requests).push({key:key(chat.file,check.surface??String(started),i.id),file:chat.file,text:i.label,advice:i.try,check:i.id,surface:check.surface,release:check.title})
      }
      const ask=attention.find(a=>a.id===chatId(chat.file)&&(a.kind==='question'||a.kind==='answer'&&!a.hold))
      const owner=names.length?byName(names[0][0],names[0][1]):rows.filter(c=>c.chats.some(h=>h.file===chat.file))
      const c=Array.isArray(owner)?owner.length===1?owner[0]:undefined:owner
      if(ask&&c)c.requests.push({key:key(ask.id,String(ask.at)),file:chat.file,text:ask.text})
    }
    // Keep unmatched build work discoverable, including work without an OpenSpec plan.
    const match=(item:{commit:string,branch:string|null,title:string|null,chat:{sessionFile:string}|null},ids:string[])=>{
      const file=item.chat?.sessionFile
      let found=rows.filter(c=>!c.archive&&ids.includes(idOf(repo.path,'change '+c.name)))
      if(!found.length)found=rows.filter(c=>!c.archive&&(c.commit===item.commit||!!item.branch&&c.branch===item.branch))
      if(!found.length&&file){const byChat=rows.filter(c=>!c.archive&&c.chats.some(h=>h.file===file&&h.current));if(byChat.length===1)found=byChat}
      if(!found.length){
        const title=item.title??(file?byFile.get(idOfFile(file))?.name:null)??item.branch??item.commit.slice(0,8)
        const c=row(blank(repo.name,'commit:'+item.commit,title))
        c.commit=item.commit;c.branch=item.branch??undefined;entries.push(c);rows.push(c);found=[c]
      }
      for(const c of found){
        add(c,file)
        if(file&&!c.chats.some(chat=>chat.file===file)){
          const route=(item.chat as {workspaceId?:string|null})?.workspaceId
          attach(c,{file,cwd:repo.path,name:item.title,workspaceId:route??'unavailable',firstMessage:null,workedAt:c.at,activeAt:c.at})
        }
      }
      return found
    }
    for(const r of host.watch.ready.filter(r=>r.project===repo.name))for(const c of match(r,[r.id])){
      if(!r.commits&&!c.left&&!c.files&&!c.ahead&&!c.checks.includes('problem')&&!c.partial&&!c.boardUnknown)c.ready=r.id
      if(r.commits)c.ahead=r.commits
    }
    for(const [i,b] of host.watch.items.filter(b=>b.project===repo.name).entries()){
      const raw=line.builds.find(x=>x.id===b.id), parts=raw?.parts??[]
      const group=parts.flatMap(id=>{const r=line.ready?.find(o=>o.id===id);return r?match({...r,title:r.title??null,chat:{sessionFile:r.chat.file}},[id]):[]})
      for(const c of group.length?group:match(b,parts)){
        c.build=b.id;c.queue=b.state;c.order=i;add(c,b.chat?.sessionFile)
      }
    }
  }
}
const filters=z.object({board:z.literal('1').optional(),scope:z.enum(['open','needs','closed']).default('open'),project:z.string().max(255).optional(),q:z.string().max(200).default(''),offset:z.coerce.number().int().min(0).default(0)})
async function pool<T>(items:T[],limit:number,run:(item:T)=>Promise<void>){
  let next=0
  await Promise.all(Array.from({length:Math.min(limit,items.length)},async()=>{
    while(next<items.length)await run(items[next++])
  }))
}

const mark=z.string().min(1).max(80)
const answer=z.object({board:z.boolean().optional(),file:z.string().min(1).max(4096),/** None: the list was plain text. */ surface:z.string().min(1).max(256).optional(),works:z.array(mark).max(40),
  problems:z.array(z.object({id:mark,note:z.string().max(500)}).strict()).max(40),summary:z.string().min(1).max(160)}).strict().refine(a=>a.works.length+a.problems.length>0)
type Answer=z.infer<typeof answer>

export class ChangeIndex {
  private host:Host
  private pending?:Promise<void>
  private entries:Entry[]=[]
  private receipts:Receipt[]=[]
  private errors:string[]=[]
  private updated=0
  private checked=0
  private linked=0
  private linking?:Promise<void>
  private repos:Repo[]=[]
  private data?:Sources
  private cache=new Map<string,{next:number,stamp:string,rows:Change[],folders:Map<string,string>}>()
  private sourcesFailed=false
  private visible=new Map<string,Entry[]>()
  private sent=new Map<string,number>()
  /** Changes whose chat was asked for a checklist, and those whose chat could not be reached. */
  private asked=new Map<string,number>()
  private unasked=new Set<string>()
  constructor(host:Host){this.host=host}

  // Build 125 discards the whole page when loading is true. Only the absence
  // of a first snapshot is loading; subsequent work must not blank the list.
  async read(query:unknown){
    const pending=this.refresh()
    if(!this.updated)await Promise.race([pending,new Promise(resolve=>setTimeout(resolve,250))])
    else void pending.catch(()=>{}) // cached rows remain readable, but are marked unavailable
    return {...this.list(query),loading:!this.updated}
  }
  async refresh(force=false){
    if(this.pending){
      // A long Git walk must not hold new owner questions or build state hostage.
      if(this.repos.length&&Date.now()-this.linked>=8000)void this.relink().catch(()=>{})
      return this.pending
    }
    if(!force&&Date.now()-this.checked<8000)return
    this.pending=this.scan().catch(error=>{
      this.sourcesFailed=true
      if(!this.updated)throw error
    }).finally(()=>{this.pending=undefined;this.checked=Date.now()})
    return this.pending
  }
  private publish(){
    this.entries=[...this.visible.values()].flat()
    if(this.entries.length||this.updated)this.updated=Math.max(Date.now(),this.updated+1)
  }
  private show(repo:Repo,rows:Change[]){
    const entries=rows.map(row)
    if(this.data)connect(this.host,[repo],entries,this.data,this.sent)
    else for(const c of entries)c.partial=true
    this.visible.set(repo.path,entries)
  }
  private async evidence(repos:Repo[]){
    const events=history(this.host.dir)
    const extensions=repos.find(r=>r.name==='pi-studio-extensions')
    if(extensions&&this.host.activeCopy){
      const copy=await this.host.activeCopy(extensions.path).catch(()=>undefined)
      if(copy)events.push(copy)
    }
    return events
  }
  private async relink(initial?:Receipt[]){
    if(this.linking)return this.linking
    const repos=this.repos
    this.linked=Date.now()
    this.linking=Promise.all([sources(this.host,repos),initial??this.evidence(repos)]).then(([data,events])=>{
      if(this.repos!==repos)return
      this.receipts=events
      this.data=data
      this.sourcesFailed=false
      for(const r of repos){
        const cached=this.cache.get(r.path)
        if(cached&&!this.errors.includes(r.name))this.show(r,cached.rows)
      }
      this.linked=Date.now()
      this.publish()
    }).catch(error=>{
      this.sourcesFailed=true
      throw error
    }).finally(()=>{this.linking=undefined})
    return this.linking
  }
  private async scan(){
    const repos=await this.host.repos(),observation=this.evidence(repos),line=readLine(this.host.dir)
    // The resident may be busy. Don't make the first page wait for its catalogue.
    const cold=!this.updated
    const previews=cold?pool([...repos],4,async r=>{
      const rows=await previewPlans(r).catch(()=>[])
      if(rows.length&&!this.visible.has(r.path)){
        this.visible.set(r.path,rows.map(row))
        this.publish()
      }
    }):Promise.resolve()
    const events=await observation
    for(const [project,s] of Object.entries(line.shipped))if(!events.some(e=>e.project===project&&e.target==='build'&&e.commit===s.commit))events.unshift({...s,id:s.commit,project,target:'build',label:s.label??s.commit.slice(0,8),chat:s.chat?.file})
    const active=new Set(repos.map(r=>r.path))
    for(const path of this.visible.keys())if(!active.has(path)){this.visible.delete(path);this.cache.delete(path)}
    this.repos=repos
    this.receipts=events
    this.errors=this.errors.filter(name=>repos.some(r=>r.name===name))
    const recent=new Set(events.map(e=>e.project))
    repos.sort((a,b)=>Number(recent.has(b.path))-Number(recent.has(a.path)))
    // Preserve discovered worktree routes on cache hits. A fresh workspace map
    // always wins over a previous fallback route.
    const currentFolders=repos.map(r=>new Map(r.folders))
    for(const r of repos){
      for(const [path,route] of this.cache.get(r.path)?.folders??[]){
        if(!r.folders.has(path))r.folders.set(path,route)
      }
    }
    const initialFolders=repos.map(r=>r.folders)
    const links=this.relink(events)
    const work=pool(repos,3,async r=>{
      const receipts=events.filter(e=>e.project===r.path),stamp=key(JSON.stringify(receipts.map(e=>e.activePackages?e.id:e)))
      const cached=this.cache.get(r.path)
      const started=Date.now()
      if(cached&&cached.stamp===stamp&&started<cached.next&&!this.errors.includes(r.name))return
      r.folders=currentFolders[repos.indexOf(r)]
      try{
        const rows=await (this.host.index??indexRepo)(r,receipts,'bd',plans=>{
          if(!cached){
            this.show(r,plans)
            this.publish()
          }
        })
        const finished=Date.now()
        // Never run slow checkouts back-to-back. A new receipt always bypasses
        // the cooldown, and the queue and requests have their own short cadence.
        const cooldown=Math.min(300000,Math.max(45000,2*(finished-started)))
        this.cache.set(r.path,{rows,stamp,next:finished+cooldown,folders:r.folders})
        this.errors=this.errors.filter(name=>name!==r.name)
        this.show(r,rows)
      }catch{
        if(!this.errors.includes(r.name))this.errors.push(r.name)
        const old=this.visible.get(r.path)
        if(old)this.visible.set(r.path,old.map(c=>({...c,ready:undefined,partial:true})))
      }
      if(this.visible.get(r.path)?.length||cached?.rows.length)this.publish()
    })
    // Wait only in the background, not on the HTTP request. Do not let a
    // failing source orphan another scan that could overwrite its successor.
    const results=await Promise.allSettled([links,work,previews])
    for(const result of results)if(result.status==='rejected')throw result.reason
    // Worktree discovery may have added folders since the first chat read.
    if(repos.some((r,i)=>r.folders.size!==initialFolders[i].size||[...r.folders].some(([path,id])=>initialFolders[i].get(path)!==id)))await this.relink()
    this.publish()
    if(!this.updated)this.updated=Date.now()
  }
  /** One projection for the dot, Needs you, list preview, detail and submission.
   * Never discard the checklist itself: it still prevents premature closure. */
  private actionable(c:Entry,current=this.receipts){
    if(!c.requests.some(r=>r.check!==undefined))return c
    if(!this.sourcesFailed&&!c.partial&&!c.build&&!c.files&&!c.ahead&&!c.left&&status(c,c.checks,current).installed)return c
    return {...c,requests:c.requests.filter(r=>r.check===undefined)}
  }
  private asks(c:Entry){
    return !c.checks.length&&Date.now()-(this.asked.get(c.id)??0)<ASKED_MS
  }
  private canRequest(c:Entry){
    return !!this.host.answer&&!this.asks(c)&&!c.checks.length&&!c.sent.length&&!c.partial&&!c.boardUnknown&&
      c.chats.some(h=>h.workspaceId!=='unavailable')
  }
  private summary(c:Entry){
    const s=status(c,c.checks,this.receipts), latest=c.events.findLast(e=>e.target!=='tests')
    // A place in line is not evidence of signing. Keep the row at its proven stop.
    const stage=awaitsBuild(c,s.installed)&&!s.fixing&&!c.ahead&&!c.files&&!c.left?'main':s.stage==='closed'&&c.requests.length?(s.installed?'installed':s.built?'built':c.commit?'main':'work'):s.stage
    const at=Math.trunc(stage==='closed'?c.archived!:Math.max(c.at,c.archived??0,c.chats.reduce((v,h)=>Math.max(v,h.workedAt),0)))
    const folded=!c.requests.length&&!s.fixing&&!s.installed&&!c.ready&&!c.build&&stage!=='closed'&&!c.ahead&&!c.files?
      c.archive||c.plan.totalTasks===c.plan.completedTasks&&c.plan.totalTasks>0&&!c.issues.some(i=>i.status==='in_progress')?'review':at<Date.now()-14*86400000?'quiet':undefined:undefined
    const {lane,tests}=boardStage(c,s,stage)
    const pending=lane==='pending'?c.events.findLast(e=>e.target.startsWith('destination:')&&!s.verified.includes(e.target)):undefined
    return {...s,lane,tests,reason:pending?.reason,follow:pending?.follow,chatCount:c.chats.length,issueCount:c.issues.length,docCount:c.docs.length,
      checks:c.requests.filter(r=>r.check).length,sending:c.sent.length>0,canRequest:lane==='delivered'&&s.left.includes('check')&&this.canRequest(c),
      asking:this.asks(c),askFailed:!c.checks.length&&this.unasked.has(c.id),
      id:c.id,name:c.name,project:c.project,title:c.title,stage,at,folded,queue:c.queue,order:c.order,build:c.build,ready:c.ready,
      ahead:c.ahead,files:c.files,branch:c.branch??c.checkedBranch,done:c.plan.completedTasks,total:c.plan.totalTasks,request:c.requests[0]?.text,needs:c.requests.length,
      version:c.events.findLast(e=>e.target==='build'&&!e.failed)?.label,failed:latest?.failed,blocked:c.issues.some(i=>i.status==='blocked')}
  }
  list(query:unknown){
    const {scope,project,q,offset,board}=filters.parse(query)
    const visible=this.entries.map(c=>this.actionable(c))
    const all=visible.filter(c=>(!project||c.project===project)&&[c.name,c.title,c.project,c.branch??c.checkedBranch??'',...c.issues.flatMap(i=>[i.id,i.title]),...c.chats.map(h=>h.name??''),...c.events.flatMap(e=>[e.label,e.target])].some(s=>s.toLowerCase().includes(q.toLowerCase())))
    const byId=new Map<string,ReturnType<typeof this.summary>>()
    const summaries=all.map(c=>{const s=this.summary(c);byId.set(c.id,s);return s})
    const today=new Date().setHours(0,0,0,0)
    if(board){
      const needs=summaries.filter(s=>s.lane==='delivered'&&s.left.includes('check')&&!s.left.includes('unknown')&&s.checks>0)
      const matches=scope==='needs'?needs:scope==='closed'?summaries.filter(s=>s.lane==='closed'):summaries
      const counts:Record<string,number>={}
      // Interleave for pagination: a long deployed or closed list cannot hide another column.
      matches.sort((a,b)=>Number(!!b.checks)-Number(!!a.checks)||Number(!!b.ready)-Number(!!a.ready)||b.at-a.at||a.id.localeCompare(b.id))
      const ordered=matches.map(s=>{const n=counts[s.lane]??0;counts[s.lane]=n+1;return {s,n}}).sort((a,b)=>a.n-b.n)
      return {revision:this.updated,board:true,closedToday:0,errors:this.sourcesFailed?this.repos.map(r=>r.name):this.errors,
        projects:unique(this.entries.map(c=>c.project)).sort(),counts,needs:needs.length,total:matches.length,
        requests:unique(visible.flatMap(c=>(byId.get(c.id)??this.summary(c)).lane==='delivered'?c.requests.filter(r=>r.check).map(r=>r.key):[])),
        items:ordered.slice(offset,offset+100).map(({s})=>s)}
    }
    const closedToday=summaries.filter(c=>c.stage==='closed'&&c.at>=today).length
    const matches=summaries.filter(s=>scope==='needs'?s.needs:scope==='closed'?s.stage==='closed':s.stage!=='closed')
    const rank=(s:typeof matches[number])=>scope==='open'&&!q&&s.folded?(s.folded==='review'?10:11):stages.indexOf(s.stage)
    matches.sort((a,b)=>(scope==='closed'?0:rank(a)-rank(b))||((a.order??Infinity)-(b.order??Infinity))||Number(!!b.ready)-Number(!!a.ready)||Number(!!b.needs)-Number(!!a.needs)||b.at-a.at||a.id.localeCompare(b.id))
    const counts:Record<string,number>={}
    for(const r of matches){const group=r.stage==='main'&&r.queue?'queue':scope==='needs'||q?r.stage:r.folded??r.stage;counts[group]=(counts[group]??0)+1}
    return {revision:this.updated,closedToday,errors:this.sourcesFailed?this.repos.map(r=>r.name):this.errors,projects:unique(this.entries.map(c=>c.project)).sort(),counts,needs:all.filter(c=>c.requests.length).length,
      requests:unique(visible.flatMap(c=>c.requests.map(r=>r.key))),total:matches.length,items:matches.slice(offset,offset+100)}
  }
  detail(id:string,offset=0){
    const entry=this.entries.find(c=>c.id===id);if(!entry)return
    const c=this.actionable(entry)
    return {...this.summary(c),docs:c.docs,issues:c.issues.map(i=>({id:i.id,title:i.title,status:i.status})),requests:c.requests,sent:c.sent,
      planned:c.planned,landed:c.landed,archived:c.archived,commit:c.commit,events:c.events.map(({label,at,target,failed,commit,observation,expected})=>({label,at,target,failed,commit,observation,expected})),
      chats:c.chats.sort((a,b)=>Number(c.requests.some(r=>r.file===b.file))-Number(c.requests.some(r=>r.file===a.file))||b.workedAt-a.workedAt).slice(offset,offset+40),chatCount:c.chats.length}
  }
  /** Sends the owner's answer to the chat that asked (openspec answer-checks-in-changes D1, D2). Null: there is no such change. */
  async answer(id:string,a:Answer):Promise<boolean|null>{
    const c=this.entries.find(c=>c.id===id)
    if(!c||!this.host.answer)return null
    // What the index shows may be seconds old. Recheck both the card and the running targets.
    const found=(await changeConversations(this.host.roots,new Map(this.repos.flatMap(r=>[...r.folders])))).find(x=>x.chat.file===a.file)
    const current=await this.evidence(this.repos)
    const latest=this.entries.find(row=>row.id===id)
    if(!latest)return false
    const statusNow=status(latest,latest.checks,current)
    if(a.board){
      // A test result can arrive between the last poll and this tap. Do not let
      // a cached green result overrule a newer failure on the same revision.
      const result=current.findLast(e=>e.target==='tests'&&basename(e.project)===latest.project&&
        (e.commit===latest.commit||latest.integration?.includes(e.commit))&&(!e.changes||e.changes.includes(latest.name)))
      if(result?.failed||boardStage(latest,statusNow,statusNow.stage).lane!=='delivered'||latest.boardUnknown||
        this.sourcesFailed||this.errors.includes(latest.project))return false
    }
    const asked=new Set(this.actionable(latest,current).requests.filter(r=>r.file===a.file&&r.surface===a.surface).map(r=>r.check))
    const check=found?.check, given=[...a.works,...a.problems.map(p=>p.id)]
    const waiting=new Set(check?.status==='open'&&check.surface===a.surface&&!found?.answered?check.items.filter(i=>i.state==='waiting').map(i=>i.id):[])
    const key=check?checkKey(a.file,check):''
    const ok=new Set(given).size===given.length&&given.every(i=>waiting.has(i)&&asked.has(i))&&Date.now()-(this.sent.get(key)??0)>=SENT_MS
    if(ok){
      this.sent.set(key,Date.now())
      const context={release:check!.title,works:a.works,problems:a.problems,waiting:[...waiting].filter(i=>!given.includes(i))}
      const name=(i:string)=>{const item=check!.items.find(x=>x.id===i)!;return `${item.label} (${i})`}
      const what={...(a.surface?{action:{name:'signoff.submit',surfaceId:a.surface,sourceComponentId:'root',context,summary:a.summary}}:{}),
        message:[`I answered the checklist of ${check!.title}.`,...a.works.map(i=>`- Works: ${name(i)}`),...a.problems.map(p=>`- Something is wrong: ${name(p.id)}${p.note?': '+p.note:''}`),
          ...context.waiting.map(i=>`- Not tried yet: ${name(i)}`)].join('\n')}
      try { await this.host.answer({id:idOfFile(a.file),sessionFile:a.file,workspaceId:found!.chat.workspaceId},what) }
      catch(e){ this.sent.delete(key); throw e }
    }
    for(const [k,at] of this.sent)if(Date.now()-at>=SENT_MS)this.sent.delete(k)
    await this.linking?.catch(()=>{})
    await this.relink().catch(()=>{})
    return ok
  }
  /** A tap asks the linked session for its real checklist. It never creates an approval. Answers at once from what is
   * known: waking the chat and its reading take their time, and the card says so meanwhile. */
  requestChecks(id:string):boolean{
    const c=this.entries.find(r=>r.id===id)
    if(!c||!this.host.answer)return false
    if(this.asks(c))return true // asked already: a second tap is not a second message
    if(!this.canRequest(c)||this.sourcesFailed||this.errors.includes(c.project))return false
    const s=status(c,c.checks,this.receipts)
    if(boardStage(c,s,s.stage).lane!=='delivered'||!s.left.includes('check'))return false
    const chat=c.chats.filter(h=>h.workspaceId!=='unavailable').sort((a,b)=>Number(!!b.current)-Number(!!a.current)||b.workedAt-a.workedAt)[0]
    this.asked.set(id,Date.now());this.unasked.delete(id)
    void Promise.resolve().then(()=>this.host.answer!({id:idOfFile(chat.file),sessionFile:chat.file,workspaceId:chat.workspaceId},
      {message:`I tapped Get checklist for ${c.project}/${c.name} in Changes. Verify the deployment and open its sign-off checklist here. Do not deploy, close or approve anything.`}))
      .catch(error=>{
        // No reply in time is not a refusal: the chat was still waking and has the message.
        if(/ timeout$/.test(String((error as Error)?.message)))return
        this.asked.delete(id);this.unasked.add(id)
      })
    return true
  }
  async doc(id:string,name:string){
    const c=this.entries.find(c=>c.id===id)
    if(!c?.dir||!c.docs.includes(name))return
    return document(c.dir,name)
  }
}
export function registerChanges(app:FastifyInstance,host:Host){
  const index=new ChangeIndex(host)
  app.get('/api/v1/changes',req=>index.read(req.query))
  app.get('/api/v1/changes/:id',async(req,res)=>{
    const {id}=z.object({id:z.string().regex(/^[a-f0-9]{24}$/)}).parse(req.params)
    const {doc,offset}=z.object({doc:z.string().max(160).optional(),offset:z.coerce.number().int().nonnegative().default(0)}).parse(req.query)
    return (doc?await index.doc(id,doc):index.detail(id,offset))??res.code(404).send({})
  })
  app.post('/api/v1/changes/:id/checklist',async(req,res)=>{
    const {id}=z.object({id:z.string().regex(/^[a-f0-9]{24}$/)}).parse(req.params)
    return index.requestChecks(id)?{}:res.code(409).send({})
  })
  app.post('/api/v1/changes/:id/answer',async(req,res)=>{
    const {id}=z.object({id:z.string().regex(/^[a-f0-9]{24}$/)}).parse(req.params)
    const ok=await index.answer(id,answer.parse(req.body))
    // 410, not 404: that is what a Mac without this route says.
    return ok?{}:res.code(ok===null?410:409).send({})
  })
}
