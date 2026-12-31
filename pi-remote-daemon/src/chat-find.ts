// Finds coding chats by words (openspec chat-cards D2): in their names, and in what the owner and Pi wrote there.
//
// A pass reads some hundred megabytes, so it runs in a process of its own (`findChats`), never in the daemon that
// serves the phones. Tool calls and their output are not searched: nobody remembers a chat by them.
import { execFile } from 'node:child_process'
import { createReadStream } from 'node:fs'
import { readdir, stat } from 'node:fs/promises'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { chatId } from './attention.ts'

export type FoundChat={id:string,file:string,at:number,/** The passage that fits best. */ text:string,by:'name'|'owner'|'pi'}
type Query={roots:string[],words:string[],limit:number}

const MAX_FILES=600
/** A longer line is a picture or a tool's output. */
const MAX_LINE=2*1024*1024
const WEIGHT={name:6,owner:3,pi:1}
const PASSAGE=200

/** The words of a question, without the ones that stand in every chat. */
export function wordsOf(query:string):string[]{
  const all=[...new Set((query.toLowerCase().match(/[\p{L}\p{N}][\p{L}\p{N}._-]*/gu)??[]).map(w=>w.replace(/[._-]+$/,'')))]
  const kept=all.filter(w=>w.length>2&&!COMMON.has(w)||/[^\x00-\x7f]/.test(w))
  return (kept.length?kept:all).slice(0,12)
}
const COMMON=new Set('the and for that this with from was were are you your have has had not but can could should would will what which where when who how about into its did does chat chats session sessions'.split(' '))

/** Every chat file: in a root itself, and one folder down. The newest first. */
async function filesIn(roots:string[],most=MAX_FILES){
  const all:{file:string,at:number}[]=[], seen=new Set<string>()
  const add=async(file:string)=>{
    const id=chatId(file)
    if(!id||seen.has(id))return
    seen.add(id)
    const s=await stat(file).catch(()=>null)
    if(s)all.push({file,at:s.mtimeMs})
  }
  for(const root of roots)for(const e of await readdir(root,{withFileTypes:true}).catch(()=>[])){
    if(e.isFile())await add(join(root,e.name))
    else if(e.isDirectory())for(const n of await readdir(join(root,e.name)).catch(()=>[]))await add(join(root,e.name,n))
  }
  return all.sort((a,b)=>b.at-a.at).slice(0,most)
}

let places=new Map<string,string>()
/** Where chats lie, by their id. Looked up again when a file has moved or was not there before. Several cards ask at once, so nobody may see half a list. */
export async function chatFilesOf(roots:string[],ids:string[]):Promise<Map<string,string>>{
  const known=places, there=async(id:string)=>{ const f=known.get(id); return !!f&&await stat(f).then(()=>true,()=>false) }
  const now=(await Promise.all(ids.map(there))).includes(false)?new Map((await filesIn(roots,Infinity)).map(({file})=>[chatId(file)!,file])):known
  places=now
  return new Map(ids.flatMap(id=>now.has(id)?[[id,now.get(id)!] as const]:[]))
}

const textOf=(content:any):string=>typeof content==='string'?content:(Array.isArray(content)?content:[]).filter(c=>c?.type==='text').map(c=>c.text).join('\n')
/** Cards and code are for the eye, not for a search result. */
const plain=(text:string)=>text.replace(/```[\s\S]*?(?:```|$)/g,' ').replace(/<!--[\s\S]*?-->/g,' ').replace(/[*_`#>]+/g,'').replace(/\s+/g,' ').trim()

/** The part of [text] around the first of [words] in it. */
export function passage(text:string,words:string[]):string{
  const low=text.toLowerCase(), at=Math.min(...words.map(w=>low.indexOf(w)).filter(i=>i>=0),text.length)
  if(text.length<=PASSAGE)return text
  const from=Math.max(0,Math.min(at-60,text.length-PASSAGE)), start=from?text.indexOf(' ',from)+1:0
  return (start?'…':'')+text.slice(start,start+PASSAGE).trimEnd()+(start+PASSAGE<text.length?'…':'')
}

async function look(file:string,at:number,words:string[]){
  const found=new Map<string,number>()
  let best={score:0,text:'',by:'pi' as FoundChat['by']}, name:string|null=null
  const consider=(raw:string,by:FoundChat['by'])=>{
    const text=plain(raw), low=text.toLowerCase(), hits=words.filter(w=>low.includes(w))
    if(!hits.length)return
    for(const w of hits)found.set(w,Math.max(found.get(w)??0,WEIGHT[by]))
    const score=hits.length*10+WEIGHT[by]
    if(score>best.score)best={score,text:passage(text,hits),by}
  }
  const take=(line:Buffer)=>{
    // The role and the type stand at the start. Everything else is passed over unread.
    const head=line.toString('latin1',0,600)
    if(head.includes('"type":"session_info"')){ try { name=String(JSON.parse(line.toString('utf8')).name??'').trim()||null } catch {} return }
    const by=head.includes('"role":"user"')?'owner':head.includes('"role":"assistant"')?'pi':null
    if(!by)return
    const text=line.toString('utf8'), low=text.toLowerCase()
    if(!words.some(w=>low.includes(w)))return
    try { consider(textOf(JSON.parse(text).message?.content),by) } catch {}
  }
  let rest:Buffer[]=[], size=0
  for await(const chunk of createReadStream(file,{highWaterMark:1024*1024}) as AsyncIterable<Buffer>){
    let from=0
    for(let end=chunk.indexOf(10);end>=0;end=chunk.indexOf(10,from)){
      const part=chunk.subarray(from,end)
      if(size+part.length<=MAX_LINE)take(rest.length?Buffer.concat([...rest,part]):part)
      rest=[];size=0;from=end+1
    }
    const part=chunk.subarray(from)
    size+=part.length
    if(size<=MAX_LINE)rest.push(part); else rest=[]
  }
  if(size&&size<=MAX_LINE)take(Buffer.concat(rest))
  if(name)consider(name,'name')
  if(!found.size)return null
  return {id:chatId(file)!,file,at,text:best.text,by:best.by,words:found.size,weight:[...found.values()].reduce((a,b)=>a+b,0)}
}

/** The chats that hold the words: the most of them first, then where they stand, then the newest. */
export async function search({roots,words,limit}:Query):Promise<FoundChat[]>{
  if(!words.length)return (await filesIn(roots)).slice(0,limit).map(({file,at})=>({id:chatId(file)!,file,at,text:'',by:'pi' as const}))
  const hits:NonNullable<Awaited<ReturnType<typeof look>>>[]=[]
  for(const {file,at} of await filesIn(roots)){ const hit=await look(file,at,words).catch(()=>null); if(hit)hits.push(hit) }
  return hits.sort((a,b)=>b.words-a.words||b.weight-a.weight||b.at-a.at).slice(0,limit).map(({words:_,weight:__,...h})=>h)
}

/** The same, in a process of its own. */
export async function findChats(query:Query,signal?:AbortSignal):Promise<FoundChat[]>{
  const {stdout}=await promisify(execFile)(process.execPath,[import.meta.filename,JSON.stringify(query)],{timeout:30000,maxBuffer:4*1024*1024,signal})
  return JSON.parse(stdout)
}
if(import.meta.main)process.stdout.write(JSON.stringify(await search(JSON.parse(process.argv[2]))))
