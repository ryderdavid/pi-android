import {basename} from 'node:path'
import type {FastifyInstance} from 'fastify'
import {z} from 'zod'
import {chatId,type AttentionItem} from './attention.ts'
import {blank,document,indexRepo,key,type Change,type Repo} from './change-index.ts'
import {history,type Receipt} from './release-history.ts'
import {changeConversations,type SpecChat} from './spec-chats.ts'
import {readLinks} from './handoff-links.ts'
import {readLine} from './build-line.ts'
import {idOf} from './build-work.ts'
import type {BuildWatch} from './build-watch.ts'

export type Request={key:string,file:string,text:string,check?:string,advice?:string,surface?:string,release?:string}
type Entry=Change&{chats:SpecChat[],requests:Request[],checks:string[],ready?:string,build?:string,order?:number,queue?:string}
const row=(change:Change):Entry=>({...change,chats:[],requests:[],checks:[]})
const stages=['closed','installed','built','main','work','planned']
export function status(c:Change,checks:string[],current:Receipt[]){
  const ok=c.events.filter(e=>!e.failed), events=ok.filter(e=>e.target!=='none')
  const required=ok.findLast(e=>e.requires)?.requires??[...c.targets]
  const verified=required.filter(t=>{
    const latest=current.findLast(e=>e.target===t&&!e.failed&&basename(e.project)===c.project)
    return latest!==undefined&&events.some(e=>e.id===latest.id&&e.target===t)
  })
  const built=events.some(e=>e.target==='build')
  const installed=required.length>0&&verified.length===required.length&&(!required.includes('phone')||built)
  const skip=required.length===0&&ok.some(e=>e.target==='none')
  const open=c.issues.filter(i=>i.status!=='closed').length
  const checked=checks.length?checks.every(s=>s==='signed-off'):skip||ok.some(e=>e.noCheck)
  const left=[...(c.boardUnknown||c.partial?['unknown']:[]),...(c.left?['tasks']:[]),...(open?['issues']:[]),
    ...(!installed&&!skip?['delivery']:[]),...(!checked?['check']:[]),...(!c.archive?['archive']:!c.archived?['push']:[])]
  const fixing=checks.includes('problem'),work=!!(c.files||c.ahead||fixing||c.left&&(c.plan.completedTasks||c.commit||c.issues.some(i=>i.status==='in_progress')))
  const stage=!left.length&&!work?'closed':work?'work':installed?'installed':built?'built':c.commit?'main':c.plan.completedTasks||c.issues.some(i=>i.status==='in_progress')?'work':'planned'
  return {stage,left,open,required,verified,installed,built,skip,fixing}
}

type Host={dir:string,roots:string[],repos:()=>Promise<Repo[]>,attention:()=>Promise<AttentionItem[]>,watch:Pick<BuildWatch,'ready'|'items'>}
const idOfFile=(file:string)=>chatId(file)??file
const unique=<T>(items:T[])=>[...new Set(items)]
function attach(c:Entry,chat:SpecChat){
  if(!c.chats.some(o=>idOfFile(o.file)===idOfFile(chat.file)))c.chats.push(chat)
}
/** Join by stable project and work, never by the chat's title. */
async function connect(host:Host,repos:Repo[],entries:Entry[]){
  const folders=new Map(repos.flatMap(r=>[...r.folders]))
  const chats=await changeConversations(host.roots,folders), links=readLinks(host.dir), attention=await host.attention()
  const byFile=new Map(chats.map(x=>[idOfFile(x.chat.file),x.chat]))
  const line=readLine(host.dir)
  for(const repo of repos){
    const rows=entries.filter(c=>c.project===repo.name),plans=rows.map(c=>c.plan)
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
    for(const {chat,work,check,started} of chats){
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
        if(check.status==='open')for(const i of items)if(i.state==='waiting')c.requests.push({key:key(chat.file,check.surface??String(started),i.id),file:chat.file,text:i.label,advice:i.try,check:i.id,surface:check.surface,release:check.title})
      }
      const ask=attention.find(a=>a.id===chatId(chat.file)&&(a.kind==='question'||a.kind==='answer'&&!a.hold))
      const owner=names.length?byName(names[0][0],names[0][1]):rows.filter(c=>c.chats.some(h=>h.file===chat.file))
      const c=Array.isArray(owner)?owner.length===1?owner[0]:undefined:owner
      if(ask&&c&&!c.requests.some(r=>r.file===chat.file))c.requests.push({key:key(ask.id,String(ask.at)),file:chat.file,text:ask.text})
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
const filters=z.object({scope:z.enum(['open','needs','closed']).default('open'),project:z.string().max(255).optional(),q:z.string().max(200).default(''),offset:z.coerce.number().int().min(0).default(0)})
export class ChangeIndex {
  private host:Host
  private pending?:Promise<void>
  private entries:Entry[]=[]
  private receipts:Receipt[]=[]
  private errors:string[]=[]
  private updated=0
  private stamp=''
  private cache=new Map<string,{at:number,rows:Change[],folders:Map<string,string>}>()
  constructor(host:Host){this.host=host}
  async refresh(force=false){
    if(this.pending)return this.pending
    if(!force&&Date.now()-this.updated<8000)return
    this.pending=this.scan().finally(()=>{this.pending=undefined})
    return this.pending
  }
  private async scan(){
    const repos=await this.host.repos(),events=history(this.host.dir),line=readLine(this.host.dir)
    for(const [project,s] of Object.entries(line.shipped))if(!events.some(e=>e.project===project&&e.target==='build'&&e.commit===s.commit))events.unshift({...s,id:s.commit,project,target:'build',label:s.label??s.commit.slice(0,8),chat:s.chat?.file})
    const stamp=key(JSON.stringify(events)),errors:string[]=[],entries:Entry[]=[]
    const queue=[...repos]
    await Promise.all(Array.from({length:3},async()=>{
      while(queue.length){
        const r=queue.shift()!
        try{
          const cached=this.cache.get(r.path)
          if(stamp===this.stamp&&cached&&Date.now()-cached.at<45000){r.folders=cached.folders;entries.push(...cached.rows.map(row));continue}
          const rows=await indexRepo(r,events.filter(e=>e.project===r.path))
          this.cache.set(r.path,{rows,folders:r.folders,at:Date.now()});entries.push(...rows.map(row))
        }catch{errors.push(r.name);this.cache.delete(r.path)}
      }
    }))
    await connect(this.host,repos,entries)
    this.entries=entries;this.updated=Date.now();this.receipts=events;this.errors=errors;this.stamp=stamp
  }
  private summary(c:Entry){
    const s=status(c,c.checks,this.receipts), latest=c.events.at(-1)
    // A place in line is not evidence of signing. Keep the row at its proven stop.
    const stage=(c.ready||c.build)&&!s.fixing&&!c.ahead&&!c.files&&!c.left?'main':s.stage==='closed'&&c.requests.length?(s.installed?'installed':s.built?'built':c.commit?'main':'work'):s.stage
    const at=Math.trunc(stage==='closed'?c.archived!:Math.max(c.at,c.archived??0,c.chats.reduce((v,h)=>Math.max(v,h.workedAt),0)))
    const folded=!c.requests.length&&!s.fixing&&!s.installed&&!c.ready&&!c.build&&stage!=='closed'&&!c.ahead&&!c.files?
      c.archive||c.plan.totalTasks===c.plan.completedTasks&&c.plan.totalTasks>0&&!c.issues.some(i=>i.status==='in_progress')?'review':at<Date.now()-14*86400000?'quiet':undefined:undefined
    return {...s,id:c.id,name:c.name,project:c.project,title:c.title,stage,at,folded,queue:c.queue,order:c.order,build:c.build,ready:c.ready,
      ahead:c.ahead,files:c.files,branch:c.branch,done:c.plan.completedTasks,total:c.plan.totalTasks,request:c.requests[0]?.text,needs:c.requests.length,
      version:c.events.findLast(e=>e.target==='build'&&!e.failed)?.label,failed:latest?.failed,blocked:c.issues.some(i=>i.status==='blocked')}
  }
  list(query:unknown){
    const {scope,project,q,offset}=filters.parse(query)
    const all=this.entries.filter(c=>(!project||c.project===project)&&[c.name,c.title,c.project,...c.issues.map(i=>i.id),...c.events.map(e=>e.label)].some(s=>s.toLowerCase().includes(q.toLowerCase())))
    const summaries=all.map(c=>this.summary(c))
    const today=new Date().setHours(0,0,0,0)
    const closedToday=summaries.filter(c=>c.stage==='closed'&&c.at>=today).length
    const matches=summaries.filter(s=>scope==='needs'?s.needs:scope==='closed'?s.stage==='closed':s.stage!=='closed')
    const rank=(s:typeof matches[number])=>scope==='open'&&!q&&s.folded?(s.folded==='review'?10:11):stages.indexOf(s.stage)
    matches.sort((a,b)=>(scope==='closed'?0:rank(a)-rank(b))||((a.order??Infinity)-(b.order??Infinity))||Number(!!b.ready)-Number(!!a.ready)||Number(!!b.needs)-Number(!!a.needs)||b.at-a.at||a.id.localeCompare(b.id))
    const counts:Record<string,number>={}
    for(const r of matches){const group=r.stage==='main'&&r.queue?'queue':scope==='needs'||q?r.stage:r.folded??r.stage;counts[group]=(counts[group]??0)+1}
    return {revision:this.updated,closedToday,errors:this.errors,projects:unique(this.entries.map(c=>c.project)).sort(),counts,needs:all.filter(c=>c.requests.length).length,
      requests:unique(this.entries.flatMap(c=>c.requests.map(r=>r.key))),total:matches.length,items:matches.slice(offset,offset+100)}
  }
  detail(id:string,offset=0){
    const c=this.entries.find(c=>c.id===id);if(!c)return
    return {...this.summary(c),docs:c.docs,issues:c.issues.map(i=>({id:i.id,title:i.title,status:i.status})),requests:c.requests,
      planned:c.planned,landed:c.landed,archived:c.archived,commit:c.commit,events:c.events.map(({label,at,target,failed,commit})=>({label,at,target,failed,commit})),
      chats:c.chats.sort((a,b)=>Number(c.requests.some(r=>r.file===b.file))-Number(c.requests.some(r=>r.file===a.file))||b.workedAt-a.workedAt).slice(offset,offset+40),chatCount:c.chats.length}
  }
  async doc(id:string,name:string){
    const c=this.entries.find(c=>c.id===id)
    if(!c?.dir||!c.docs.includes(name))return
    return document(c.dir,name)
  }
}
export function registerChanges(app:FastifyInstance,host:Host){
  const index=new ChangeIndex(host)
  app.get('/api/v1/changes',async req=>{
    // Never hold the Sessions drawer or the HTTP connection open for a large first scan.
    const pending=index.refresh()
    const loading=await Promise.race([pending.then(()=>false),new Promise<boolean>(resolve=>setTimeout(()=>resolve(true),300))])
    return {...index.list(req.query),loading}
  })
  app.get('/api/v1/changes/:id',async(req,res)=>{
    const {id}=z.object({id:z.string().regex(/^[a-f0-9]{24}$/)}).parse(req.params)
    const {doc,offset}=z.object({doc:z.string().max(160).optional(),offset:z.coerce.number().int().nonnegative().default(0)}).parse(req.query)
    return (doc?await index.doc(id,doc):index.detail(id,offset))??res.code(404).send({})
  })
}
