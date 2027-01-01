// Which chats worked on each OpenSpec change (openspec bench-jump-and-gutter D1 to D3), and what each chat is on
// now: the bead it claimed and the change it worked on last (openspec show-session-work D1, D2).
//
// Conversation files only grow, so each is read once as a stream and then from where the last read ended.
// What is kept per file: its folder, its name, when it last worked on which change or issue, and what it claimed.
import { createReadStream } from 'node:fs'
import { readdir, stat } from 'node:fs/promises'
import { basename, join } from 'node:path'
import type { PlanChange, PlanIssue } from './plan-progress.ts'

export type SpecChat={file:string,workspaceId:string,cwd:string,name:string|null,firstMessage:string|null,workedAt:number,activeAt:number,
  /** The change or bead is the chat's latest work, not something it has moved on from. */
  current?:boolean}
export type ChatWork={change:string|null,issue:{id:string,title:string}|null}

type Work={changes:string[],issues:string[],
  /** Issues it claimed. [unnamed]: it claimed some through a variable, so only the output names them. */
  claimed?:string[],unnamed?:boolean}
export type Checklist={title:string,status:string,surface?:string,projects:{dir:string,change?:string}[],items:{id:string,label:string,try?:string,issues:string[],state:string}[]}
/** A landing whose checks passed. From the background only the first eight characters of [commit] are known, and no branch. */
export type Landing={commit:string,commits:number,branch?:string}
const PASSED=/^Landed: (\d+) commits? on \S+, now ([a-f0-9]{8,64})\. Passed together with /m
type Known={landed?:Map<string,Landing>,/** Landings of this chat that go on in the background. */ landing?:Set<string>,leaf?:string,parents?:Map<string,string|null>,checks?:Map<string,Checklist>,/** Answers by the entry they are in: the surface they are for. */ answers?:Map<string,string>,offset:number,cwd:string|null,startedAt:number,held:Map<string,number>,name:string|null,firstMessage:string|null,
  changes:Map<string,number>,/** How often it worked on each change. */ times:Map<string,number>,claims:Map<string,{ids:string[],at:number}>,pending:Map<string,Work&{at:number}>}

const PER_CHANGE=8
const CHANGE=/openspec\/changes\/(?!archive\b)([A-Za-z0-9][A-Za-z0-9._-]*)/g
const WRITES=/>|\bsed\s+-i|\btee\b|\bgit\s+(add|mv|commit)\b|\bmkdir\b|\bopenspec\s+(validate|archive|new)\b|\btools\.(edit|write)\b/
const NO_OUTPUT=/\d?>\s*(&\d|\/dev\/null)/g
const BD_WORK=/\bbd\s+(?:update|close)\s+([^;&|\n]*)/g
const CLAIM=/\s--claim\b|\s(?:--status|-s)[\s=]+["']?in_progress\b/
const UPDATED=/Updated issue: ([A-Za-z][A-Za-z0-9_]*-[a-z0-9]+(?:\.\d+)*)/g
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
  const steps=[...command.matchAll(BD_WORK)].map(m=>{
    const words=m[1].trim().split(/\s+/), end=words.findIndex(w=>w.startsWith('-'))
    return {ids:(end<0?words:words.slice(0,end)).filter(w=>ISSUE.test(w)),update:/^bd\s+update/.test(m[0]),claim:/^bd\s+update/.test(m[0])&&CLAIM.test(m[0])}
  })
  const issues=unique(steps.flatMap(s=>s.ids))
  const claimed=unique(steps.filter(s=>s.claim).flatMap(s=>s.ids))
  // The output does not say which updates were claims, so it is read only when all of them were.
  const unnamed=steps.some(s=>s.claim&&!s.ids.length)&&steps.every(s=>!s.update||s.claim)
  const changes=names.length===1?names:[]
  return changes.length||issues.length||unnamed?{changes,issues,...(claimed.length?{claimed}:{}),...(unnamed?{unnamed}:{})}:undefined
}

const known=new Map<string,Known>()
const line=(s:unknown)=>{const t=String(s??'').replace(/\s+/g,' ').trim();return t?t.slice(0,120):null}

function take(k:Known,text:string){
  if(!k.cwd){
    const head=JSON.parse(text)
    k.cwd=typeof head?.cwd==='string'?head.cwd:''
    k.startedAt=Date.parse(head?.timestamp)||0
    return
  }
  // The SDK puts data BEFORE id on custom entries. Never look for ids inside
  // the data (and never parse a whole streaming message just for its parent).
  if(k.checks||text.includes('"sign-off"')){
    const edge=/^\{\s*"type"\s*:\s*"\w+"\s*,\s*"id"\s*:\s*"([^"]+)"\s*,\s*"parentId"\s*:\s*(?:"([^"]+)"|null)/.exec(text.slice(0,512))
    const custom=text.includes('"customType"')&&(text.includes('"sign-off"')||text.includes('"signoff.submit"'))
    const e=custom||!edge?JSON.parse(text):undefined
    const id=e?.id??edge?.[1]
    if(typeof id==='string'){
      k.leaf=id
      ;(k.parents??=new Map()).set(id,e?.parentId??edge?.[2]??null)
      const data=e?.data
      if(e?.type==='custom'&&e.customType==='sign-off'&&Array.isArray(data?.items)&&Array.isArray(data?.projects))
        (k.checks??=new Map()).set(id,data)
      // The owner's answer to a checklist, until the package has dealt with it (openspec answer-checks-in-changes D4).
      const answer=(e?.type==='custom_message'?e:e?.message)?.details
      if(answer?.name==='signoff.submit'&&typeof answer.surfaceId==='string')(k.answers??=new Map()).set(id,answer.surfaceId)
    }
  }
  // Most lines are text and output. Only the few that can matter are parsed.
  const result=(k.pending.size>0||text.includes('"land"'))&&text.includes('"toolResult"')
  const call=text.includes('"toolCall"')&&(text.includes('openspec/changes/')||/\bbd\s/.test(text))
  const user=k.firstMessage===null&&text.includes('"role":"user"')
  const ended=!!k.landing?.size&&text.includes('"job.ended"')
  if(!result&&!call&&!user&&!ended&&!text.includes('"session_info"'))return
  const entry=JSON.parse(text)
  if(entry.type==='session_info'){k.name=line(entry.name);return}
  if(ended&&entry.type==='custom_message'&&entry.customType==='job.ended'){
    // Only a job that this chat's own land call started, and that ended well.
    const passed=k.landing!.delete(entry.details?.id)&&entry.details.code===0&&PASSED.exec(String(entry.content))
    if(passed&&Number(passed[1])>0)(k.landed??=new Map()).set(passed[2],{commit:passed[2],commits:Number(passed[1])})
    return
  }
  const m=entry.message
  if(entry.type!=='message'||!m)return
  if(m.role==='user'){
    if(k.firstMessage===null)k.firstMessage=line(typeof m.content==='string'?m.content:(m.content??[]).find((c:any)=>c?.type==='text')?.text)
  }else if(m.role==='toolResult'){
    // Only a successful land result with actual checks, never prose, status or a no-op.
    const d=m.details
    if(m.toolName==='land'&&!m.isError&&d?.commits>0&&Array.isArray(d.checks)&&d.checks.length&&
      typeof d.commit==='string'&&/^[a-f0-9]{40,64}$/.test(d.commit)&&typeof d.branch==='string')
      (k.landed??=new Map()).set(d.commit,{commit:d.commit,commits:d.commits,branch:d.branch})
    if(m.toolName==='land'&&!m.isError&&typeof d?.job==='string')(k.landing??=new Set()).add(d.job)
    const work=k.pending.get(m.toolCallId)
    if(!work)return
    k.pending.delete(m.toolCallId)
    if(m.isError)return
    for(const c of work.changes){
      k.changes.set(c,Math.max(k.changes.get(c)??0,work.at))
      k.times.set(c,(k.times.get(c)??0)+1)
    }
    const printed=work.unnamed?[...(Array.isArray(m.content)?m.content:[]).map((c:any)=>c?.text??'').join('\n').matchAll(UPDATED)].map(x=>x[1]):[]
    const issues=unique([...work.issues,...printed])
    if(issues.length)k.claims.set(issues.join(' '),{ids:issues,at:work.at})
    // When it was done, not when it was asked for: a claim can sit at the end of a long command.
    for(const id of [...(work.claimed??[]),...printed])k.held.set(id,Math.max(work.at,Date.parse(entry.timestamp)||0))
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
  if(!k||size<k.offset)known.set(file,k={offset:0,cwd:null,startedAt:0,held:new Map(),name:null,firstMessage:null,changes:new Map(),times:new Map(),claims:new Map(),pending:new Map()})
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
const queued=<T>(work:()=>Promise<T>)=>{ const next=queue.then(work); queue=next.catch(()=>{}); return next }

type Chat={file:string,k:Known,activeAt:number}
/** Every chat recorded under one of [folders], read up to its present end. */
async function readChats(roots:string[],folders:{has(cwd:string):boolean}):Promise<Chat[]>{
  const files:string[]=[]
  for(const root of roots)for(const e of await readdir(root,{withFileTypes:true}).catch(()=>[])){
    const at=join(root,e.name)
    if(e.isFile())files.push(at)
    else if(e.isDirectory())files.push(...(await readdir(at).catch(()=>[])).map(n=>join(at,n)))
  }
  const out:Chat[]=[], present=new Set<string>()
  for(const file of files){
    if(!basename(file).endsWith('.jsonl'))continue
    present.add(file)
    const info=await stat(file).catch(()=>null)
    const k=info?.isFile()?await follow(file,info.size,cwd=>folders.has(cwd)).catch(()=>undefined):undefined
    if(k&&info)out.push({file,k,activeAt:Math.round(info.mtimeMs)})
  }
  for(const file of known.keys())if(!present.has(file)&&roots.some(r=>file.startsWith(r)))known.delete(file)
  return out
}

/** The one change these issues belong to. */
const ownerIn=(changes:PlanChange[])=>(ids:string[])=>{
  const names=unique(changes.filter(c=>ids.some(id=>c.issues.includes(id))).map(c=>c.name))
  return names.length===1?names[0]:undefined
}
/** When a chat last worked on each change. */
function workedOn(k:Known,owner:(ids:string[])=>string|undefined){
  const worked=new Map(k.changes)
  for(const claim of k.claims.values()){
    const name=owner(claim.ids)
    if(name)worked.set(name,Math.max(worked.get(name)??0,claim.at))
  }
  return worked
}
const CLOCK_SLACK=60_000
/**
 * The chat that holds each claimed issue: the last to claim it. A fork repeats its parent's history with the same
 * times, so the chat created first wins a tie. An issue claimed again after a chat's own claim is someone else's.
 */
function holders(chats:Chat[],claimed:PlanIssue[]){
  const out=new Map<string,Chat>()
  for(const i of claimed)for(const c of chats){
    const at=c.k.held.get(i.id), best=out.get(i.id)
    if(at===undefined||(i.claimedAt??0)>at+CLOCK_SLACK)continue
    const other=best?.k.held.get(i.id)??-1
    if(!best||at>other||at===other&&c.k.startedAt<best.k.startedAt)out.set(i.id,c)
  }
  return out
}
/** What a chat is on: its latest claim still held, with that issue's change; else the change it worked on last. */
function workNow(c:Chat,held:Map<string,Chat>,claimed:PlanIssue[],owner:(ids:string[])=>string|undefined){
  const mine=claimed.filter(i=>held.get(i.id)===c).sort((a,b)=>c.k.held.get(b.id)!-c.k.held.get(a.id)!)[0]
  if(mine)return {change:owner([mine.id])??null,issue:mine}
  const [last]=[...workedOn(c.k,owner)].sort((a,b)=>b[1]-a[1])
  return {change:last?.[0]??null,issue:null}
}
const openTasks=(c:PlanChange)=>c.totalTasks>0&&c.completedTasks<c.totalTasks

/**
 * Per change with open tasks, the chats that worked on it, newest work first; and per claimed issue the chat that
 * holds it. [folders] maps a chat's folder to the workspace that opens it.
 */
export function specChats(roots:string[],folders:Map<string,string>,plan:{changes:PlanChange[],claimed:PlanIssue[]}){
  return queued(async()=>{
    const all=await readChats(roots,folders), owner=ownerIn(plan.changes), held=holders(all,plan.claimed)
    const chats:Record<string,SpecChat[]>=Object.fromEntries(plan.changes.filter(openTasks).map(c=>[c.name,[]]))
    const claims:Record<string,SpecChat>={}
    const row=(c:Chat,workedAt:number):SpecChat=>({file:c.file,workspaceId:folders.get(c.k.cwd!)!,cwd:c.k.cwd!,name:c.k.name,
      firstMessage:c.k.firstMessage,workedAt,activeAt:c.activeAt})
    for(const c of all){
      const now=workNow(c,held,plan.claimed,owner).change
      for(const [name,at] of workedOn(c.k,owner))chats[name]?.push({...row(c,at),current:name===now})
    }
    for(const [id,c] of held)claims[id]={...row(c,c.k.held.get(id)!),current:workNow(c,held,plan.claimed,owner).issue?.id===id}
    for(const name of Object.keys(chats))chats[name]=chats[name].sort((a,b)=>b.workedAt-a.workedAt).slice(0,PER_CHANGE)
    return {chats,claims}
  })
}

/** No bench open-task filter or eight-chat cap here. Read the files once across projects. */
export function changeConversations(roots:string[],folders:Map<string,string>){
  return queued(async()=> (await readChats(roots,folders)).map(({k,file,activeAt})=>{
    let check:Checklist|undefined, answered:string|undefined
    if(k.checks){
      const seen=new Set<string>()
      for(let id=k.leaf;id&&!seen.has(id);id=k.parents?.get(id)??undefined){
        seen.add(id)
        check=k.checks.get(id)
        if(check)break
        answered??=k.answers?.get(id)
      }
    }
    const chat:SpecChat={file,activeAt,workedAt:activeAt,name:k.name,firstMessage:k.firstMessage,cwd:k.cwd!,workspaceId:folders.get(k.cwd!)!}
    return {chat,landed:k.landed,check,answered:!!check&&answered!==undefined&&answered===check.surface,started:k.startedAt,work:(changes:PlanChange[])=>workedOn(k,ownerIn(changes))}
  }))
}

export type WorkProject={folders:Set<string>,read:()=>Promise<{changes:PlanChange[],claimed:PlanIssue[]}>}
/** What each chat of these projects is on, by conversation file. A project's board is read only if a chat worked there. */
export async function chatWork(roots:string[],projects:WorkProject[]):Promise<Record<string,ChatWork>>{
  const everywhere=new Set(projects.flatMap(p=>[...p.folders]))
  const all=(await queued(()=>readChats(roots,everywhere))).filter(c=>c.k.changes.size||c.k.claims.size||c.k.held.size)
  const out:Record<string,ChatWork>={}
  await Promise.all(projects.map(async p=>{
    const chats=all.filter(c=>p.folders.has(c.k.cwd!))
    if(!chats.length)return
    const plan=await p.read().catch(()=>null)
    if(!plan)return
    const owner=ownerIn(plan.changes), held=holders(chats,plan.claimed), open=new Set(plan.changes.filter(openTasks).map(c=>c.name))
    for(const c of chats){
      const {change,issue}=workNow(c,held,plan.claimed,owner), shown=change&&open.has(change)?change:null
      if(shown||issue)out[c.file]={change:shown,issue:issue&&{id:issue.id,title:issue.title}}
    }
  }))
  return out
}

/** The chat that worked most on each of [groups], not the last one that touched it in passing, by key; for a branch first one in its worktree (openspec find-finished-work D4). */
export async function chatsOfWork(roots:string[],folders:Set<string>,groups:{key:string,changes:string[],issues:string[],cwd:string|null}[]){
  const all=await queued(()=>readChats(roots,folders)), out=new Map<string,{file:string,name:string|null}>()
  for(const g of groups){
    let best:{c:Chat,here:boolean,much:number,at:number}|undefined
    for(const c of all){
      const here=!!g.cwd&&c.k.cwd===g.cwd
      const claims=[...c.k.claims.values()].filter(x=>x.ids.some(i=>g.issues.includes(i)))
      const much=g.changes.reduce((n,name)=>n+(c.k.times.get(name)??0),0)+claims.length, at=c.activeAt
      if(!here&&!much)continue
      if(best&&(Number(here)-Number(best.here)||much-best.much||at-best.at)<=0)continue
      best={c,here,much,at}
    }
    if(best)out.set(g.key,{file:best.c.file,name:best.c.k.name})
  }
  return out
}
