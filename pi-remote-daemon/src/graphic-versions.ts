// A graphic that was drawn again with his note, and all its versions (openspec redraw-with-note D1, D2, D5). The chat keeps the
// first one. The others are here, beside the library, known by the key of the first.
import { randomBytes } from 'node:crypto'
import { mkdir, readFile, readdir, rename, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { graphicIn, graphicKey } from './graphics-library.ts'

type Found=NonNullable<ReturnType<typeof graphicIn>>
/** [words]: the note that led to it. */
export type Version={key:string,words:string,at:number}
type Kept={question:string,answer:string,form:Found['form'],versions:Version[]}
/** What a redraw starts from: the version he looked at, his note, and what was read for the answer. */
export type Job={html:string,words:string,question:string,answer:string,form:Found['form'],read:string}
type State='idle'|'busy'|'failed'

const KEY=/^[0-9a-f]{24}$/, WORDS=400, READ=24_000, MOST=40*1024
const textOf=(c:any):string=>typeof c==='string'?c:(Array.isArray(c)?c:[]).filter(x=>x?.type==='text').map(x=>x.text).join('\n')

export class Versions {
  readonly dir:string
  constructor(dir:string){this.dir=dir}
  private async put(file:string,text:string){ const temp=`${file}.${randomBytes(4).toString('hex')}`; await writeFile(temp,text,{mode:0o600}); await rename(temp,file) }
  private async kept(root:string):Promise<Kept|null>{ if(!KEY.test(root))return null; try { const k=JSON.parse(await readFile(join(this.dir,root,'versions.json'),'utf8')); return Array.isArray(k?.versions)?k:null } catch { return null } }
  /** Those after the first, the oldest first. */
  async list(root:string):Promise<Version[]>{ return (await this.kept(root))?.versions??[] }
  async html(root:string,key:string):Promise<string|null>{ return KEY.test(root)&&KEY.test(key)?readFile(join(this.dir,root,key+'.html'),'utf8').catch(()=>null):null }
  async add(root:string,first:Omit<Found,'html'>,html:string,words:string,now=Date.now()):Promise<Version>{
    const dir=join(this.dir,root), before=await this.kept(root), v={key:graphicKey(html),words,at:now}
    await mkdir(dir,{recursive:true,mode:0o700}); await this.put(join(dir,v.key+'.html'),html.trim())
    await this.put(join(dir,'versions.json'),JSON.stringify({question:first.question,answer:first.answer,form:first.form,versions:[...(before?.versions??[]).filter(x=>x.key!==v.key),v]} satisfies Kept,null,1))
    return v
  }
  /** A version by its own key, with the question of the first. For the library. */
  async found(key:string):Promise<Found|null>{
    if(!KEY.test(key))return null
    for(const root of await readdir(this.dir).catch(()=>[] as string[])){ const html=await this.html(root,key), k=html&&await this.kept(root); if(html&&k)return {html,question:k.question,answer:k.answer,form:k.form} }
    return null
  }
}

/** What was read for the answer that has this graphic, the newest last. */
export function readFor(lines:any[],key:string):string{
  const holds=(l:any)=>graphicIn([l],key)!==null, at=lines.findIndex(holds); if(at<0)return ''
  const asked=lines.slice(0,at).findLastIndex(l=>l.message?.role==='user')
  return lines.slice(asked+1,at).filter(l=>l.message?.role==='toolResult'&&!['chart','page'].includes(l.message.toolName)).map(l=>textOf(l.message.content).trim()).filter(Boolean).join('\n\n').slice(-READ)
}

const titleOf=(html:string)=>/<h3[^>]*>([\s\S]*?)<\/h3>/.exec(html)?.[1].replace(/<[^>]+>/g,'').trim()??''

export function registerVersions(pi:any,versions:Versions,draw:(job:Job,ctx:any,signal:AbortSignal)=>Promise<string>){
  let ctx:any
  const jobs=new Map<string,AbortController>(), failed=new Set<string>(), news=new Map<string,string>()
  for(const name of ['session_start','before_agent_start'])pi.on(name,(_:unknown,c:any)=>{ ctx=c??ctx })
  pi.on('session_shutdown',()=>{ for(const j of jobs.values())j.abort() })
  // Research does not see what was drawn after its answer (D8).
  pi.on('before_agent_start',(e:any)=>{
    if(e?.messageType==='custom'||!news.size)return
    const content=[...news.values()].join('\n'); news.clear()
    return {message:{customType:'graphic-redrawn',content,display:false}}
  })
  const lines=()=>ctx?.sessionManager?.getBranch?.()??[]
  const state=(root:string):State=>jobs.has(root)?'busy':failed.has(root)?'failed':'idle'
  const stand=async(root:string)=>({versions:(await versions.list(root)).map(({key,words})=>({key,words})),state:state(root)})

  const begin=(root:string,from:string,words:string,first:Found)=>{
    const stop=new AbortController(); jobs.set(root,stop); failed.delete(root)
    void (async()=>{
      const html=from===root?first.html:await versions.html(root,from); if(!html)throw Error('no such version')
      const made=(await draw({html,words,question:first.question,answer:first.answer,form:first.form,read:readFor(lines(),root)},ctx,stop.signal)).trim()
      if(stop.signal.aborted)return
      if(!made||made.length>MOST||graphicKey(made)===from)throw Error('nothing new came')
      await versions.add(root,first,made,words)
      news.set(root,`The graphic in your answer to "${first.question.slice(0,160)}" was drawn again at his wish: "${words}". It now has the title "${titleOf(made)}". Do not mention this unless it matters for his question.`)
    })().catch(()=>{ if(!stop.signal.aborted)failed.add(root) }).finally(()=>{ if(jobs.get(root)===stop)jobs.delete(root) })
  }

  pi.events.on('a2ui:call',(req:any)=>{
    if(!['graphicVersions','graphicPage','graphicRedraw'].includes(req?.name)||typeof req.callId!=='string')return
    req.claimed=true
    const answer=(value:object)=>pi.events.emit('a2ui:result',{callId:req.callId,value}), no=(error:string)=>pi.events.emit('a2ui:result',{callId:req.callId,error}), a=req.args??{}
    void (async()=>{
      if(typeof a.key!=='string'||!KEY.test(a.key))return no('There is no such graphic')
      if(req.name==='graphicVersions')return answer(await stand(a.key))
      if(req.name==='graphicPage'){ const f=await versions.found(a.key); return f?answer({html:f.html}):no('There is no such version') }
      if(a.stop===true){ jobs.get(a.key)?.abort(); jobs.delete(a.key); return answer(await stand(a.key)) }
      const words=typeof a.words==='string'?a.words.trim().slice(0,WORDS):'', from=a.from??a.key
      if(!words||typeof from!=='string'||!KEY.test(from))return no('A redraw needs his note')
      const first=graphicIn(lines(),a.key); if(!first||first.card)return no('This graphic is not in the chat')
      if(!jobs.has(a.key))begin(a.key,from,words,first)
      return answer(await stand(a.key))
    })().catch(e=>no(String(e?.message??e).slice(0,200)))
  })
}
