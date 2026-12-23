// Which chats worked on each OpenSpec change (openspec bench-jump-and-gutter D1 to D3).
//
// Conversation files only grow, so each is read once as a stream and then from where the last read ended.
// What is kept per file: its folder, its name, and when it last worked on which change or issue.
import { createReadStream } from 'node:fs'
import { readdir, stat } from 'node:fs/promises'
import { basename, join } from 'node:path'
import type { PlanChange } from './plan-progress.ts'

export type SpecChat={file:string,workspaceId:string,cwd:string,name:string|null,firstMessage:string|null,workedAt:number,activeAt:number}

type Work={changes:string[],issues:string[]}
type Known={offset:number,cwd:string|null,name:string|null,firstMessage:string|null,
  changes:Map<string,number>,claims:Map<string,{ids:string[],at:number}>,pending:Map<string,Work&{at:number}>}

const PER_CHANGE=8
const CHANGE=/openspec\/changes\/(?!archive\b)([A-Za-z0-9][A-Za-z0-9._-]*)/g
const WRITES=/>|\bsed\s+-i|\btee\b|\bgit\s+(add|mv|commit)\b|\bmkdir\b|\bopenspec\s+(validate|archive|new)\b|\btools\.(edit|write)\b/
const NO_OUTPUT=/\d?>\s*(&\d|\/dev\/null)/g
const BD_WORK=/\bbd\s+(?:update|close)\s+([^;&|\n]*)/g
const ISSUE=/^[A-Za-z][A-Za-z0-9_]*-[a-z0-9]+(?:\.\d+)*$/
const unique=(list:string[])=>[...new Set(list)]
const named=(text:string)=>unique([...text.matchAll(CHANGE)].map(m=>m[1].replace(/\.+$/,'')))

/** What one tool call worked on. A command that names several changes is a bulk look, not work on any of them. */
export function workOf(tool:string,args:any):Work|undefined{
  const path=[args?.path,args?.file_path,args?.filePath].find(p=>typeof p==='string')
  if(tool==='edit'||tool==='write'){
    const changes=named(path??'')
    return changes.length===1?{changes,issues:[]}:undefined
  }
  const command=tool==='bash'?args?.command:tool==='codemode'?args?.code:undefined
  if(typeof command!=='string')return undefined
  const names=WRITES.test(command.replace(NO_OUTPUT,''))?named(command):[]
  // Only the ids before the first option: a reason may name other issues.
  const issues=unique([...command.matchAll(BD_WORK)].flatMap(m=>{
    const words=m[1].trim().split(/\s+/), end=words.findIndex(w=>w.startsWith('-'))
    return (end<0?words:words.slice(0,end)).filter(w=>ISSUE.test(w))
  }))
  const changes=names.length===1?names:[]
  return changes.length||issues.length?{changes,issues}:undefined
}

const known=new Map<string,Known>()
const line=(s:unknown)=>{const t=String(s??'').replace(/\s+/g,' ').trim();return t?t.slice(0,120):null}

function take(k:Known,text:string){
  if(!k.cwd){
    const head=JSON.parse(text)
    k.cwd=typeof head?.cwd==='string'?head.cwd:''
    return
  }
  // Most lines are text and output. Only the few that can matter are parsed.
  const result=k.pending.size>0&&text.includes('"toolResult"')
  const call=text.includes('"toolCall"')&&(text.includes('openspec/changes/')||/\bbd\s/.test(text))
  const user=k.firstMessage===null&&text.includes('"role":"user"')
  if(!result&&!call&&!user&&!text.includes('"session_info"'))return
  const entry=JSON.parse(text)
  if(entry.type==='session_info'){k.name=line(entry.name);return}
  const m=entry.message
  if(entry.type!=='message'||!m)return
  if(m.role==='user'){
    if(k.firstMessage===null)k.firstMessage=line(typeof m.content==='string'?m.content:(m.content??[]).find((c:any)=>c?.type==='text')?.text)
  }else if(m.role==='toolResult'){
    const work=k.pending.get(m.toolCallId)
    if(!work)return
    k.pending.delete(m.toolCallId)
    if(m.isError)return
    for(const c of work.changes)k.changes.set(c,Math.max(k.changes.get(c)??0,work.at))
    if(work.issues.length)k.claims.set(work.issues.join(' '),{ids:work.issues,at:work.at})
  }else if(m.role==='assistant'&&Array.isArray(m.content)){
    for(const c of m.content){
      if(c?.type!=='toolCall'||typeof c.id!=='string')continue
      const work=workOf(c.name,c.arguments)
      if(work)k.pending.set(c.id,{...work,at:Date.parse(entry.timestamp)||0})
    }
  }
}

async function follow(file:string,size:number,wanted:(cwd:string)=>boolean):Promise<Known|undefined>{
  let k=known.get(file)
  if(!k||size<k.offset)known.set(file,k={offset:0,cwd:null,name:null,firstMessage:null,changes:new Map(),claims:new Map(),pending:new Map()})
  if(k.cwd!==null&&!wanted(k.cwd))return undefined
  if(size===k.offset)return k
  let parts:Buffer[]=[]
  // The await between chunks lets the daemon answer everything else while it reads.
  for await(const chunk of createReadStream(file,{start:k.offset,end:size-1,highWaterMark:512*1024}) as AsyncIterable<Buffer>){
    let from=0
    for(let nl;(nl=chunk.indexOf(10,from))>=0;from=nl+1){
      const whole=parts.length?Buffer.concat([...parts,chunk.subarray(from,nl)]):chunk.subarray(from,nl)
      parts=[]
      k.offset+=whole.length+1
      if(whole.length)try{ take(k,whole.toString('utf8')) }catch{ k.cwd??='' }
      if(k.cwd!==null&&!wanted(k.cwd))return undefined
    }
    if(from<chunk.length)parts.push(chunk.subarray(from))
  }
  return k
}

let queue:Promise<unknown>=Promise.resolve()

/** Per change, the chats that worked on it, newest work first. [folders] maps a chat's folder to the workspace that opens it. */
export function specChats(roots:string[],folders:Map<string,string>,changes:PlanChange[]):Promise<Record<string,SpecChat[]>>{
  const next=queue.then(()=>scan(roots,folders,changes))
  queue=next.catch(()=>{})
  return next
}

async function scan(roots:string[],folders:Map<string,string>,changes:PlanChange[]){
  const files:string[]=[]
  for(const root of roots)for(const e of await readdir(root,{withFileTypes:true}).catch(()=>[])){
    const at=join(root,e.name)
    if(e.isFile())files.push(at)
    else if(e.isDirectory())files.push(...(await readdir(at).catch(()=>[])).map(n=>join(at,n)))
  }
  const owner=(ids:string[])=>unique(changes.filter(c=>ids.some(id=>c.issues.includes(id))).map(c=>c.name))
  const out:Record<string,SpecChat[]>=Object.fromEntries(changes.map(c=>[c.name,[]]))
  const present=new Set<string>()
  for(const file of files){
    if(!basename(file).endsWith('.jsonl'))continue
    present.add(file)
    const info=await stat(file).catch(()=>null)
    const k=info?.isFile()?await follow(file,info.size,cwd=>folders.has(cwd)).catch(()=>undefined):undefined
    if(!k||!info)continue
    const worked=new Map(k.changes)
    for(const claim of k.claims.values()){
      const [name,...others]=owner(claim.ids)
      if(name&&!others.length)worked.set(name,Math.max(worked.get(name)??0,claim.at))
    }
    for(const [name,at] of worked)out[name]?.push({file,workspaceId:folders.get(k.cwd!)!,cwd:k.cwd!,name:k.name,
      firstMessage:k.firstMessage,workedAt:at,activeAt:Math.round(info.mtimeMs)})
  }
  for(const file of known.keys())if(!present.has(file)&&roots.some(r=>file.startsWith(r)))known.delete(file)
  for(const name of Object.keys(out))out[name]=out[name].sort((a,b)=>b.workedAt-a.workedAt).slice(0,PER_CHANGE)
  return out
}
