// The graphics he judged, with his words (openspec graphics-library D3 to D7). The designer of the next page learns from them.
// Everything here is his: it stays in the agent's folder and never goes into the repository.
import { createHash, randomBytes } from 'node:crypto'
import { mkdir, readFile, readdir, rename, rm, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { KINDS, type Kind } from './research-route.ts'

export type Verdict='liked'|'disliked'
/** [fixed]: it has a picture of its own and is not drawn again in his theme. */
export type Entry={key:string,verdict:Verdict,words:string,question:string,answer:string,form:Kind|null,at:number,fixed?:boolean,/** A card that the app draws (D19), and not a page: comparison, chart, flow, sketch, drawing. */card?:string}
/** How his phone draws a page: the colours as CSS variables, and the width in CSS pixels. */
export type Look={vars:string,dark:boolean,width:number}
type Line={type?:string,customType?:string,details?:any,message?:{role:string,content:any}}

const KEY=/^[0-9a-f]{24}$/, WORDS=400, MOST=40*1024
/** As A2uiPage.graphic in the app. */
export const graphicKey=(html:string)=>createHash('sha256').update(html.trim()).digest('hex').slice(0,24)
const textOf=(content:any):string=>typeof content==='string'?content:(Array.isArray(content)?content:[]).filter(c=>c?.type==='text').map(c=>c.text).join('\n')
const CARD=/^ {0,3}(`{3,})(pi-ui|a2ui|mermaid)[^\n]*\n([\s\S]*?)\n {0,3}\1`*[ \t]*$/gm
/** What he can judge outside of Research. Not what asks, reports or plans. */
const JUDGED=['comparison','chart','flow','sketch'], PARTS:Record<string,string>={Draw:'drawing',Canvas:'drawing',Chart:'chart',Flow:'flow',Comparison:'comparison',Sketch:'sketch'}
/** A card by its name: a block by its text, a surface by its id, since its text comes in several lines and may change. As JudgedGraphic in the app. */
export function cardsIn(text:string):{key:string,card:string,source:string}[]{
  return [...text.matchAll(CARD)].flatMap(([,,lang,body])=>{
    if(lang==='mermaid')return [{key:graphicKey(body),card:'flow',source:body}]
    if(lang==='pi-ui'){ try { const type=JSON.parse(body)?.type; return JUDGED.includes(type)?[{key:graphicKey(body),card:type,source:body}]:[] } catch { return [] } }
    return body.split('\n').flatMap(line=>{ try { const s=JSON.parse(line)?.createSurface, card=s?.components?.map((c:any)=>PARTS[c?.component]).find(Boolean); return s?.surfaceId&&card?[{key:graphicKey('a2ui:'+s.surfaceId),card,source:line}]:[] } catch { return [] } })
  })
}
const FENCE=/^ {0,3}(`{3,})page[^\n]*\n([\s\S]*?)\n {0,3}\1`*[ \t]*$/gm

/** The graphic with what was asked and answered around the line [i]. */
function found(lines:Line[],i:number,html:string){
  const asked=lines.slice(0,i).findLastIndex(l=>l.message?.role==='user'), run=lines.slice(Math.max(0,asked),i+1)
  const answer=run.filter(l=>l.message?.role==='assistant').map(l=>textOf(l.message!.content).replace(FENCE,'').replace(CARD,'').replace(/<!--\s*more\s*-->[\s\S]*/,'').trim()).filter(Boolean)[0]??''
  const kind=run.findLast(l=>l.customType==='research-route')?.details?.kind
  return {html:html.trim(),question:asked<0?'':textOf(lines[asked].message!.content).trim().slice(0,600),answer:answer.slice(0,900),form:KINDS.includes(kind)?kind:null}
}
/** The page of this name in a chat, with what was asked and said above it. Null: it is not in this chat. */
export function graphicIn(lines:Line[],key:string):{html:string,question:string,answer:string,form:Kind|null,card?:string}|null{
  for(let i=lines.length-1;i>=0;i--){
    // A page that has just been drawn: the answer that shows it is still being written.
    const made=lines[i].message as any, html=made?.role==='toolResult'&&typeof made.details?.html==='string'?made.details.html:null
    if(html&&graphicKey(html)===key)return found(lines,i,html)
    if(lines[i].message?.role!=='assistant')continue
    for(const m of textOf(lines[i].message!.content).matchAll(FENCE)){
      if(graphicKey(m[2])!==key)continue
      return found(lines,i,m[2])
    }
    const card=cardsIn(textOf(lines[i].message!.content)).find(c=>c.key===key)
    if(card)return {...found(lines,i,card.source),form:null,card:card.card}
  }
  return null
}

export function readLook(l:any):Look|null{
  if(typeof l?.vars!=='string'||l.vars.length>1500||!/^(?:--[a-z0-9-]+:[#a-z0-9(),. %-]+;?)+$/i.test(l.vars)||typeof l.dark!=='boolean'||!Number.isFinite(l.width)||l.width<240||l.width>1200)return null
  return {vars:l.vars,dark:l.dark,width:Math.round(l.width)}
}

export class Library {
  readonly dir:string
  constructor(dir:string){this.dir=dir}
  private async put(file:string,text:string|Buffer){ const temp=`${file}.${randomBytes(4).toString('hex')}`; await writeFile(temp,text,{mode:0o600}); await rename(temp,file) }
  private turn:Promise<unknown>=Promise.resolve()
  /** One after the other: two taps follow each other faster than a file is written. */
  private next<T>(work:()=>Promise<T>):Promise<T>{ const mine=this.turn.then(work,work); this.turn=mine.catch(()=>{}); return mine }

  async get(key:string):Promise<Entry|null>{
    if(!KEY.test(key))return null
    try { const e=JSON.parse(await readFile(join(this.dir,key,'entry.json'),'utf8')); return e?.key===key&&['liked','disliked'].includes(e.verdict)?e:null } catch { return null }
  }
  html(key:string):Promise<string|null>{ return KEY.test(key)?readFile(join(this.dir,key,'page.html'),'utf8').catch(()=>null):Promise.resolve(null) }
  async all():Promise<Entry[]>{
    const names=(await readdir(this.dir).catch(()=>[] as string[])).filter(n=>KEY.test(n))
    return (await Promise.all(names.map(n=>this.get(n)))).filter(e=>e!==null).sort((a,b)=>b.at-a.at)
  }
  /** [words] left out: what he wrote before stays as long as the verdict is the same. */
  rate(key:string,verdict:Verdict,words:string|undefined,find:()=>ReturnType<typeof graphicIn>|Promise<ReturnType<typeof graphicIn>>,now=Date.now()):Promise<Entry|null>{
    return this.next(async()=>{
      const before=await this.get(key), found=before?null:await find()
      if(!before&&(!found||found.html.length>MOST))return null
      const said=words===undefined?before?.verdict===verdict?before.words:'':words.trim().slice(0,WORDS)
      const entry:Entry=before?{...before,verdict,words:said,at:now}:{key,verdict,words:said,question:found!.question,answer:found!.answer,form:found!.form,at:now,...(found!.card?{card:found!.card}:{})}
      const dir=join(this.dir,key); await mkdir(dir,{recursive:true,mode:0o700})
      if(found)await this.put(join(dir,'page.html'),found.html)
      await this.put(join(dir,'entry.json'),JSON.stringify(entry,null,1)); return entry
    })
  }
  takeBack(key:string):Promise<void>{ return this.next(async()=>{ if(KEY.test(key))await rm(join(this.dir,key),{recursive:true,force:true}) }) }

  async look():Promise<Look|null>{ try { return readLook(JSON.parse(await readFile(join(this.dir,'look.json'),'utf8'))) } catch { return null } }
  keepLook(look:Look):Promise<void>{ return this.next(async()=>{ const now=JSON.stringify(look); if(JSON.stringify(await this.look())===now)return; await mkdir(this.dir,{recursive:true,mode:0o700}); await this.put(join(this.dir,'look.json'),now) }) }

  /** The picture of an entry in this look, made with [draw] when there is none yet. */
  async picture(entry:Entry,look:Look,draw:(html:string,look:Look)=>Promise<Buffer>):Promise<Buffer|null>{
    const dir=join(this.dir,entry.key), name=entry.fixed?'picture.jpg':`picture-${createHash('sha256').update(JSON.stringify(look)).digest('hex').slice(0,8)}.jpg`
    const there=await readFile(join(dir,name)).catch(()=>null); if(there||entry.fixed)return there
    const html=await this.html(entry.key); if(!html)return null
    try { const made=await draw(html,look); await this.put(join(dir,name),made); return made } catch { return null }
  }
}

/** Examples for a page of this form: both sides, the same form first, then the newest (D7). */
export function examples(all:Entry[],form:Kind|null,most=4):Entry[]{
  const side=(v:Verdict)=>all.filter(e=>e.verdict===v&&!e.card).sort((a,b)=>Number(b.form===form&&form!==null)-Number(a.form===form&&form!==null)||b.at-a.at).slice(0,most)
  return [...side('liked'),...side('disliked')]
}

/** What a chat that draws cards is told of his verdicts (D20): the newest first, those with words before the others. Empty while he has judged none. */
export function judgedCards(all:Entry[],most=3):string{
  const line=(e:Entry)=>`- ${e.card}, for "${e.question.replace(/\s+/g,' ').slice(0,90)}"${e.words?`: "${e.words.replace(/\s+/g,' ').slice(0,200)}"`:''}`
  const side=(v:Verdict)=>all.filter(e=>e.card&&e.verdict===v).sort((a,b)=>Number(!!b.words)-Number(!!a.words)||b.at-a.at).slice(0,most).map(line)
  const good=side('liked'), bad=side('disliked'); if(!good.length&&!bad.length)return ''
  return `\n\n# Cards that he judged\nHe can say of a comparison, chart, flow or drawing whether he likes it. Work out what the liked ones have and the others lack: whether a card was right there at all, which one, how much is in it. It is a hint for the next card and no rule, and you never mention it.${good.length?`\nHe liked:\n${good.join('\n')}`:''}${bad.length?`\nHe did not like:\n${bad.join('\n')}`:''}`
}

/** What the app asks for: how he judged a graphic, and that he did. */
export function registerLibrary(pi:any,library:Library,/** What is not in the chat itself: a version that was drawn later. */ other:(key:string)=>Promise<ReturnType<typeof graphicIn>>=async()=>null){
  let session:any
  for(const name of ['session_start','before_agent_start'])pi.on(name,(_event:unknown,ctx:any)=>{ session=ctx?.sessionManager??session })
  pi.events.on('a2ui:call',(req:any)=>{
    if(!['graphicLoad','graphicRate'].includes(req?.name)||typeof req.callId!=='string')return
    req.claimed=true
    const answer=(value:object)=>pi.events.emit('a2ui:result',{callId:req.callId,value}), no=(error:string)=>pi.events.emit('a2ui:result',{callId:req.callId,error}), a=req.args??{}
    void (async()=>{
      if(typeof a.key!=='string'||!KEY.test(a.key))return no('There is no such graphic')
      const look=readLook(a.look); if(look)await library.keepLook(look).catch(()=>{})
      if(req.name==='graphicLoad'){ const e=await library.get(a.key); return answer({verdict:e?.verdict??'none',words:e?.words??''}) }
      if(a.verdict==='none'){ await library.takeBack(a.key); return answer({verdict:'none',words:''}) }
      if(!['liked','disliked'].includes(a.verdict)||a.words!==undefined&&typeof a.words!=='string')return no('Not a verdict')
      const e=await library.rate(a.key,a.verdict,a.words,async()=>graphicIn(session?.getBranch?.()??[],a.key)??await other(a.key))
      return e?answer({verdict:e.verdict,words:e.words}):no('This graphic is not in the chat')
    })().catch(e=>no(String(e?.message??e).slice(0,200)))
  })
}
