// Pictures of his cards, fetched by the Mac so that a shop does not see the phone (openspec load-card-pictures D3).
import { execFile } from 'node:child_process'
import { createHash, randomUUID } from 'node:crypto'
import { mkdir, readFile, readdir, rename, rm, stat, utimes, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { fetchPublic, type Fetcher } from './public-fetch.ts'

const MAX=8*1024*1024, SMALL=700*1024, EDGE=1280, KEEP=300, ROOM=150*1024*1024, AT_ONCE=4
const run=promisify(execFile)

/** By the first bytes: what a server calls it does not count. */
export function kindOf(b:Buffer):string|null{
  if(b.subarray(0,3).equals(Buffer.from([0xff,0xd8,0xff])))return 'image/jpeg'
  if(b.subarray(0,8).equals(Buffer.from([0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a])))return 'image/png'
  if(b.toString('latin1',0,4)==='RIFF'&&b.toString('latin1',8,12)==='WEBP')return 'image/webp'
  return /^GIF8[79]a/.test(b.toString('latin1',0,6))?'image/gif':null
}
export type Shrink=(from:string,to:string)=>Promise<void>
const sips:Shrink=async(from,to)=>{ await run('/usr/bin/sips',['-Z',String(EDGE),'-s','format','jpeg','-s','formatOptions','80',from,'--out',to],{timeout:15_000}) }

export class CardPictures {
  private readonly dir:string
  private readonly fetch:Fetcher
  private readonly shrink:Shrink
  private readonly now=new Map<string,Promise<Buffer>>()
  private running=0
  private readonly line:(()=>void)[]=[]
  constructor(dir:string,fetch:Fetcher=fetchPublic,shrink=sips){ this.dir=dir; this.fetch=fetch; this.shrink=shrink }

  /** The picture at [url]. Throws when there is none. Whoever asks for the same meanwhile waits for the same answer. */
  get(url:string):Promise<Buffer>{
    const name=createHash('sha256').update(url).digest('hex')
    let work=this.now.get(name)
    if(!work){ work=this.make(url,join(this.dir,name)).finally(()=>this.now.delete(name)); this.now.set(name,work) }
    return work
  }
  private async make(url:string,file:string):Promise<Buffer>{
    const kept=await readFile(file).catch(()=>null)
    if(kept){ const t=new Date(); await utimes(file,t,t).catch(()=>{}); return kept }
    if(this.running>=AT_ONCE)await new Promise<void>(go=>this.line.push(go)); else this.running++
    try {
      const {body}=await this.fetch(url,MAX,AbortSignal.timeout(25_000))
      if(!kindOf(body))throw Error('That is not a picture.')
      await mkdir(this.dir,{recursive:true,mode:0o700})
      const temp=file+'.'+randomUUID(), small=temp+'.jpg'
      try {
        await writeFile(temp,body,{mode:0o600})
        let made=body
        if(body.length>SMALL){ const less=await this.shrink(temp,small).then(()=>readFile(small)).catch(()=>null); if(less&&less.length<body.length&&kindOf(less)){ made=less; await writeFile(temp,made,{mode:0o600}) } }
        await rename(temp,file)
        await this.clean()
        return made
      } finally { await rm(temp,{force:true}); await rm(small,{force:true}) }
    } finally { const next=this.line.shift(); if(next)next(); else this.running-- }
  }
  /** The longest unused go first. */
  private async clean(){
    const all=(await Promise.all((await readdir(this.dir)).filter(n=>/^[a-f0-9]{64}$/.test(n)).map(async n=>{ const s=await stat(join(this.dir,n)).catch(()=>null); return s?{n,at:s.mtimeMs,size:s.size}:null }))).filter(x=>!!x).sort((a,b)=>b.at-a.at)
    let room=0
    for(const [i,f] of all.entries()){ room+=f.size; if(i>=KEEP||room>ROOM)await rm(join(this.dir,f.n),{force:true}) }
  }
}
