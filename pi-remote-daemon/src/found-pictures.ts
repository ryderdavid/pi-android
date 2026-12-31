// Which addresses in his cards may load by themselves (openspec load-card-pictures D1, D2): those that a web tool
// returned as they are. A picture in a mail tells its sender that it was read, and an address that the model wrote
// itself can carry something private.
import { closeSync, openSync, readSync, statSync } from 'node:fs'

export const urlsIn=(text:string)=>[...text.matchAll(/https:\/\/[^\s"'<>`\\]+/g)].map(m=>{
  const url=m[0].replace(/[.,\]}";\\]+$/,'')
  // Strip a prose delimiter, never a balanced image transformation parameter.
  const unmatched=(url.match(/\)/g)?.length??0)-(url.match(/\(/g)?.length??0)
  return unmatched>0?url.replace(/\)+$/,s=>s.slice(0,-unmatched)):url
})
const textOf=(content:any):string=>typeof content==='string'?content:Array.isArray(content)?content.map(c=>c?.type==='text'?String(c.text):'').join('\n'):''

/** A closed list: a tool that is new is not on it by itself. */
const WEB=new Set(['space','web_search','fetch_content','get_search_content','browser_snapshot','browser_navigate','browser_act','bash','read','grep'])
const source=(m:any)=>String(m.details?.source??'')
const mail=(m:any)=>/mail|outbox/i.test(String(m.toolName))||(m.toolName==='knowledge_search'&&source(m)==='mail')
const web=(m:any)=>WEB.has(m.toolName)||(m.toolName==='knowledge_search'&&source(m)==='web')

export class Found {
  private readonly urls=new Set<string>()
  /** Stood in a mail, or was written by him before a tool returned it. */
  private readonly held=new Set<string>()
  has(url:string){ return this.urls.has(url)&&!this.held.has(url) }
  take(m:any){
    if(m?.role==='assistant'&&Array.isArray(m.content)){
      for(const c of m.content)if(c?.type==='toolCall')for(const url of urlsIn(JSON.stringify(c.arguments??{})))if(!this.urls.has(url))this.held.add(url)
    } else if(m?.role==='toolResult'){
      const to=mail(m)?this.held:web(m)?this.urls:null
      if(to)for(const url of urlsIn(textOf(m.content)))to.add(url)
    }
  }
  /** The addresses in [text] that may load without a tap. */
  in(text:string){ return text.includes('```')?[...new Set(urlsIn(text))].filter(url=>this.has(url)).slice(0,40):[] }
}

type Read={size:number,rest:Buffer,found:Found}
const files=new Map<string,Read>()
/** Everything found in the conversation in [file], also before the part that is shown. It only grows, so only what is new is read. */
export function foundIn(file:string|undefined):Found{
  if(!file)return new Found()
  let read=files.get(file)
  try {
    const size=statSync(file).size
    if(!read||size<read.size){ read={size:0,rest:Buffer.alloc(0),found:new Found()}; files.delete(file); files.set(file,read); if(files.size>40)files.delete(files.keys().next().value!) }
    if(size>read.size){
      const part=Buffer.alloc(size-read.size), handle=openSync(file,'r')
      let got=0
      try { got=readSync(handle,part,0,part.length,read.size) } finally { closeSync(handle) }
      read.size+=got
      const all=Buffer.concat([read.rest,part.subarray(0,got)]), end=all.lastIndexOf(10)+1
      // The last line may still be written.
      read.rest=Buffer.from(all.subarray(end))
      for(const line of all.subarray(0,end).toString('utf8').split('\n'))if(line.includes('https://'))try { read.found.take(JSON.parse(line).message) } catch { /* a damaged line */ }
    }
  } catch { /* gone, or not there yet */ }
  return read?.found??new Found()
}
