// Owner settings have their own authenticated route. A model-authored card cannot call this.
import {readFileSync} from 'node:fs'
import {mkdir,rm,writeFile} from 'node:fs/promises'
import {randomUUID} from 'node:crypto'
import {join} from 'node:path'
import {z} from 'zod'
import type {AssistantLink} from './assistant-link.ts'

const limit=1024*1024
const upload=z.array(z.object({
  name:z.string().regex(/^[^/\\\p{C}]{1,150}\.(md|txt)$/iu),
  text:z.string().min(1).refine(t=>!/[\0\uFFFD]/.test(t)&&Buffer.byteLength(t)<=limit)
}).strict()).min(1).max(12).refine(a=>a.reduce((n,f)=>n+Buffer.byteLength(f.text),0)<=3*limit)
const action=z.object({
  op:z.enum(['load','add','edit','mute','forget','removeSource','scope','import','retry','correct','cancel','save']),
  revision:z.int().nonnegative().optional(), page:z.int().nonnegative().optional(),
  files:upload.optional(), model:z.string().max(200).optional(), id:z.uuid().optional(),
  text:z.string().max(300).optional(), query:z.string().max(80).optional(),
  scope:z.enum(['assistant','team','feed','conversations','research']).optional(),on:z.boolean().optional(),
  ids:z.array(z.uuid()).max(500).optional()
}).strict().refine(a=>(a.op==='import')===!!a.files&&(a.op==='save')===!!a.ids)

type Source='research'|'conversations'
type Hint={at:number,text:string}
export class AboutYou {
  readonly root:string
  private recent:Record<Source,Hint[]>={research:[],conversations:[]}
  private expires?:NodeJS.Timeout
  private prune(now:number){
    clearTimeout(this.expires)
    const life=14*86400000
    for(const source of ['research','conversations'] as const)this.recent[source]=this.recent[source].filter(r=>now-r.at<life)
    const next=Math.min(...[...this.recent.research,...this.recent.conversations].map(r=>r.at+life))
    if(Number.isFinite(next))this.expires=setTimeout(()=>this.prune(Date.now()),Math.max(1,next-now)).unref()
  }
  constructor(root:string){this.root=root}
  private allowed(source:Source){
    try {
      const state=JSON.parse(readFileSync(join(this.root,'about-you.json'),'utf8'))
      if(state.version===1&&state.sharing[source]===true)return true
    } catch {}
    this.recent[source]=[]
    return false
  }
  // Only text the owner submits on the phone. No attachments, card actions, prompts or tool history.
  note(source:Source,text:unknown,now=Date.now()){
    if(typeof text!=='string'||text.length>320||text.trim().length<8||
      /^\s*(?:[!/#<\[{]|A2UI |Please start on this idea|About .*from my feed)|[\r\n@]|https?:|[\w-]{32}|(?:\d[- ]?){7}|password|passcode|secret|token|api.key/i.test(text)||!this.allowed(source))return
    const rows=this.recent[source]
    if(rows.some(r=>r.text===text&&now-r.at<60000))return
    this.recent[source]=[...rows.slice(-39),{text,at:now}]
    this.prune(now)
  }
  read(source:unknown,now=Date.now()){
    if((source!=='research'&&source!=='conversations')||!this.allowed(source))return []
    this.prune(now)
    return this.recent[source]
      .map(r=>({title:r.text,text:new Date(r.at).toISOString(),citation:''}))
  }
  async call(link:Pick<AssistantLink,'cardCall'>,body:unknown){
    const parsed=action.safeParse(body)
    if(!parsed.success)return {error:'invalid'}
    const {files,ids,...request}=parsed.data
    const id=randomUUID(),path=join(this.root,'about-'+id+'.json')
    // Only a one-use opaque ID crosses the SDK call, not an arbitrary file path or a large payload.
    const payload=files??ids
    try {
      if(payload){
        await mkdir(this.root,{recursive:true,mode:0o700})
        await writeFile(path,JSON.stringify(payload),{mode:0o600,flag:'wx'})
      }
      const result=await link.cardCall({name:'ownerProfile',surfaceId:'owner-settings',callId:id,
        args:payload?{...request,upload:id}:request})
      if(request.op==='scope'){this.allowed('research');this.allowed('conversations')}
      return result
    } finally { if(payload)await rm(path,{force:true}) }
  }
}
