import { sourceProblem } from './fastmail.ts'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { constants } from 'node:fs'
import { open, mkdir, readdir, realpath, stat } from 'node:fs/promises'
import { join, relative, resolve, sep } from 'node:path'
import { createHash } from 'node:crypto'
import { z } from 'zod'
import type { FastifyInstance } from 'fastify'
import type { Config } from './config.ts'
import { querySchema, retrieve } from './retrieval.ts'

const cardSchema=z.object({
  id:z.string().regex(/^hb_[0-9a-z]{24,32}$/),
  createdAt:z.iso.datetime({offset:true}),
  category:z.enum(['research','repo','calendar','digest']),
  title:z.string().max(96), summary:z.string().max(280),
  workspacePath:z.string().min(1).max(4096), seedContextPath:z.string().min(1).max(4096),
  priority:z.enum(['low','normal','high']), status:z.enum(['unread','opened','dismissed'])
}).strict()
type Card=z.infer<typeof cardSchema>
const rejected=(statusCode:number)=>Object.assign(Error('Rejected'),{statusCode})
const noFollow=constants.O_NOFOLLOW|constants.O_NONBLOCK

async function bounded(file:string,limit:number,tail=false) {
  const handle=await open(file,constants.O_RDONLY|noFollow)
  try {
    const info=await handle.stat()
    if(!info.isFile()||(!tail&&info.size>limit))throw rejected(413)
    const bytes=Buffer.alloc(Math.min(info.size,limit))
    const offset=info.size-bytes.length
    const {bytesRead}=await handle.read(bytes,0,bytes.length,offset)
    const data=bytes.toString('utf8',0,bytesRead)
    return offset?data.slice(data.indexOf('\n')+1):data
  } finally { await handle.close() }
}

async function inside(root:string,value:string) {
  const base=await realpath(root)
  const file=await realpath(resolve(base,value))
  const rel=relative(base,file)
  if(rel==='..'||rel.startsWith('..'+sep))throw rejected(403)
  return file
}

export class Heartbeat {
  config:Config
  file:string
  private changes:Promise<unknown>=Promise.resolve()
  constructor(config:Config){
    this.config=config
    this.file=join(config.knowledgeRoot,'heartbeat.jsonl')
  }
  async list() {
    const text=await bounded(this.file,4*1024*1024,true).catch(error=>{
      if(error.code==='ENOENT')return ''
      throw error
    })
    const cards=new Map<string,Card>()
    for(const line of text.split('\n')){
      if(!line||line.length>16384)continue
      try {
        const card=cardSchema.parse(JSON.parse(line))
        cards.set(card.id,card)
      } catch { /* isolate invalid external records */ }
    }
    return [...cards.values()].sort((a,b)=>Date.parse(b.createdAt)-Date.parse(a.createdAt))
  }
  private atomic<T>(fn:()=>Promise<T>) {
    const pending=this.changes.then(fn,fn)
    this.changes=pending.catch(()=>{})
    return pending
  }
  private async append(card:Card) {
    const handle=await open(this.file,constants.O_CREAT|constants.O_APPEND|constants.O_WRONLY|noFollow,0o600)
    try {
      if(!(await handle.stat()).isFile())throw rejected(403)
      await handle.appendFile(JSON.stringify(cardSchema.parse(card))+'\n')
      await handle.sync()
    } finally { await handle.close() }
  }
  change(id:string,status:'opened'|'dismissed'){
    return this.atomic(async()=>{
      const card=(await this.list()).find(c=>c.id===id)
      if(!card)throw rejected(404)
      let seed:string|undefined
      if(status==='opened'){
        const file=await inside(this.config.knowledgeRoot,card.seedContextPath)
        seed=await bounded(file,16384)
      }
      const next={...card,status}
      if(card.status!==status)await this.append(next)
      return {card:next,seed}
    })
  }
  publish(category:Card['category'],key:string,title:string,summary:string,workspacePath:string,seed:string,priority:Card['priority']='normal'){
    return this.atomic(async()=>{
      const id='hb_'+createHash('sha256').update(key).digest('hex').slice(0,28)
      const root=this.config.knowledgeRoot
      await mkdir(root,{recursive:true,mode:0o700})
      if((await this.list()).some(c=>c.id===id))return
      const seedContextPath=id+'.md'
      const handle=await open(join(root,seedContextPath),constants.O_CREAT|constants.O_EXCL|constants.O_WRONLY|noFollow,0o600)
      try { await handle.writeFile(seed) } finally { await handle.close() }
      await this.append({id,createdAt:new Date().toISOString(),category,title:title.slice(0,96),
        summary:summary.slice(0,280),workspacePath,seedContextPath,priority,status:'unread'})
    })
  }
  private scanning?:Promise<void>
  private failures=new Set<string>()
  get unavailable(){return [...this.failures]}
  scanSources(){
    if(!this.scanning)this.scanning=this.watch().finally(()=>{this.scanning=undefined})
    return this.scanning
  }
  private async watch(){
    const {briefings,knowledgeRoot:root}=this.config
    const observe=async(source:string,run:()=>Promise<void>)=>{
      try{await run();this.failures.delete(source)}catch{this.failures.add(source)}
    }
    for(const repo of briefings.pullRequests)await observe('GitHub · '+repo,async()=>{
      const {stdout}=await promisify(execFile)('gh',['pr','list','--repo',repo,'--state','all','--limit','5',
        '--json','number,title,updatedAt,state,url,isDraft,reviewDecision'],{timeout:15000,maxBuffer:262144,
        env:{...process.env,GH_PROMPT_DISABLED:'1'}})
      const rows=z.array(z.object({title:z.string(),number:z.number().int(),state:z.string(),
        updatedAt:z.iso.datetime(),url:z.string().startsWith('https://github.com/'+repo+'/pull/'),
        reviewDecision:z.string().nullable(),isDraft:z.boolean()})).parse(JSON.parse(stdout))
      for(const p of rows){
        const state=p.isDraft?'Draft':p.state.toLowerCase()
        const label=repo+' #'+p.number+' · '+state
        await this.publish('repo',p.url+p.updatedAt,label,p.title,root,
          [label,p.title,p.url,p.updatedAt,p.reviewDecision].filter(Boolean).join('\n'),
          p.reviewDecision==='CHANGES_REQUESTED'?'high':'normal')
      }
    })
    const queries=[...briefings.research,...briefings.mailQueries.map(query=>({source:'mail' as const,query}))]
    if(briefings.calendar)await observe('Calendar',()=>this.digest('calendar','Next 7 days'))
    for(const [index,{source,query}] of queries.entries())await observe(source+' · '+(index+1),()=>this.digest(source,query))
  }
  private async digest(source:'notes'|'web'|'mail'|'calendar',query:string){
    // One card: the first entries of the week are enough.
    const items=(await retrieve({source,query})).items.slice(0,12)
    if(!items.length)return
    const category=source==='calendar'?'calendar':source==='mail'?'digest':'research'
    const title=({notes:'Notes',web:'Research',mail:'Mail',calendar:'Calendar'})[source]+' · '+query
    const body=items.map(i=>[i.citation,i.title,i.text].filter(Boolean).join('\n')).join('\n\n')
    const seed=title+'\n\n'+body.slice(0,3600)
    await this.publish(category,source+query+body,title,items[0].text||items[0].title,this.config.knowledgeRoot,seed)
  }
  async scan() {
    for(const repo of this.config.watchedProjects) {
      try {
        const root=await inside(this.config.codeRoot,repo)
        const changes=await inside(root,'openspec/changes')
        for(const name of (await readdir(changes)).filter(n=>/^[a-z0-9-]+$/.test(n)&&n!=='archive').slice(0,40)){
          const proposal=await inside(root,join('openspec','changes',name,'proposal.md')).catch(()=>null)
          if(!proposal)continue
          const body=await bounded(proposal,65536)
          const summary=body.split('\n').find(line=>line.trim()&&!line.startsWith('#'))||name
          const changed=(await stat(proposal)).mtime.toISOString()
          await this.publish('repo',proposal+body,repo+' · '+name,summary,root,
            'Source: '+proposal+'\nUpdated: '+changed+'\n\n'+body.slice(0,3200))
        }
      } catch { /* one missing or unreadable project cannot suppress other projects */ }
    }
  }
}

export function registerControl(app:FastifyInstance,config:Config) {
  const feed=new Heartbeat(config)
  const poll=async()=>{
    await feed.scan().catch(()=>{})
    void feed.scanSources().catch(()=>{})
  }
  const sources=config.briefings
  if(config.watchedProjects.length||sources.calendar||sources.mailQueries.length||sources.pullRequests.length||sources.research.length) {
    app.addHook('onReady',async()=>{await poll()})
    const timer=setInterval(poll,15*60*1000)
    timer.unref()
    app.addHook('onClose',async()=>{clearInterval(timer)})
  }
  app.get('/api/v1/control/heartbeat',async()=>{
    const cards=(await feed.list()).filter(c=>c.status!=='dismissed')
    return {unavailable:feed.unavailable,cards:cards.slice(0,100),unread:cards.filter(c=>c.status==='unread').length}
  })
  app.post('/api/v1/control/heartbeat/:id',async req=>{
    const {id}=cardSchema.pick({id:true}).parse(req.params)
    const {status}=z.object({status:z.enum(['opened','dismissed'])}).strict().parse(req.body)
    return feed.change(id,status)
  })
  app.post('/api/v1/control/search',async (req,reply)=>{
    const input=querySchema.parse(req.body)
    try { return await retrieve(input) }
    catch(error){return reply.code(503).send({problem:sourceProblem(input.source,error)})}
  })
}
