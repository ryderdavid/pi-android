// Progress on a project's OpenSpec changes and Beads issues for the live bench (openspec add-live-bench D7).
//
// Read only: OpenSpec through its CLI, tasks.md from disk, Beads through `bd --readonly`, which runs beside an
// agent's own `bd`. Each part fails alone: a project without a board still shows its changes, and the reverse.
import { execFile } from 'node:child_process'
import { readFile, readdir, realpath, stat } from 'node:fs/promises'
import { basename, dirname, join, resolve } from 'node:path'
import { promisify } from 'node:util'
import { openspec } from './continue.ts'

const run=promisify(execFile)
const MAX={changes:60,sections:40,tasks:60,text:200,ready:20}
const clip=(s:unknown,n=MAX.text)=>{const t=String(s??'').replace(/\s+/g,' ').trim();return t.length>n?t.slice(0,n-1)+'…':t}

export type PlanTask={text:string,done:boolean}
export type PlanSection={number:string|null,title:string,tasks:PlanTask[],issues:string[]}
export type PlanIssue={id:string,title:string,status:string,priority:number|null,type:string,claimedAt?:number}
export type PlanChange={name:string,completedTasks:number,totalTasks:number,sections:PlanSection[],
  /** Every issue of the change: linked to a section, or found through its epic. */
  issues:string[],openIssues:number,disagreement:'tasks_open'|'issues_open'|null}
export type Plan={openspec:boolean,beads:boolean,changes:PlanChange[],issues:PlanIssue[],ready:PlanIssue[],readyTotal:number,
  /** In progress, newest claim first (openspec show-session-work D5). */
  claimed:PlanIssue[]}

export type Raw={id:string,title:string,status:string,priority?:number,issue_type?:string,parent?:string,started_at?:string}
const issue=(i:Raw):PlanIssue=>({id:i.id,title:clip(i.title),status:i.status,
  priority:typeof i.priority==='number'?i.priority:null,type:String(i.issue_type??'task')})

const claimedOf=(board:Raw[])=>board.filter(i=>i.status==='in_progress'&&i.issue_type!=='epic')
  .map(i=>{const at=Date.parse(i.started_at??'');return {...issue(i),...(at?{claimedAt:at}:{})}})
  .sort((a,b)=>(b.claimedAt??0)-(a.claimedAt??0))

/** Headings and checkboxes of a tasks.md. Tasks before the first heading get a section without a title. */
export function parseTasks(markdown:string):{number:string|null,heading:string,tasks:PlanTask[]}[]{
  const sections:{number:string|null,heading:string,tasks:PlanTask[]}[]=[]
  let fence=false
  for(const line of markdown.replace(/<!--[\s\S]*?-->/g,'').split('\n')){
    if(/^\s*(```|~~~)/.test(line)){fence=!fence;continue}
    if(fence)continue
    const heading=/^##\s+(.+?)\s*$/.exec(line)
    if(heading){
      const number=/^(\d+[A-Za-z]?)[.)]?\s+/.exec(heading[1])
      sections.push({number:number?.[1]??null,heading:number?heading[1].slice(number[0].length):heading[1],tasks:[]})
      continue
    }
    const task=/^\s*[-*]\s+\[([ xX])\]\s+(.+?)\s*$/.exec(line)
    if(!task)continue
    if(!sections.length)sections.push({number:null,heading:'',tasks:[]})
    sections.at(-1)!.tasks.push({done:task[1]!==' ',text:clip(task[2].replace(/^\d+[A-Za-z]?(\.\d+)*[.)]?\s+/,'').replace(/[`*]/g,''))})
  }
  return sections.filter(s=>s.tasks.length)
}

const closed=(i:Raw|undefined)=>i?.status==='closed'

/** One change with its sections linked to issues: by an id in the heading or a task, else by `<change> §N` in a title. */
export function linkChange(name:string,markdown:string,board:Raw[]):PlanChange{
  const byId=new Map(board.map(i=>[i.id,i]))
  const known=(text:string)=>[...text.matchAll(/[A-Za-z][A-Za-z0-9_]*-[a-z0-9]+(?:\.\d+)*/g)].map(m=>m[0]).filter(id=>byId.has(id))
  const titled=board.filter(i=>i.title.startsWith(name)&&!/^[a-z0-9-]/.test(i.title.slice(name.length)))
  const parsed=parseTasks(markdown)
  const all=new Set(titled.map(i=>i.id))
  const sections=parsed.slice(0,MAX.sections).map(s=>{
    const ids=new Set([...known(s.heading),...s.tasks.flatMap(t=>known(t.text))])
    if(s.number)for(const i of titled)if(new RegExp('§\\s*'+s.number+'(?![0-9A-Za-z])').test(i.title))ids.add(i.id)
    for(const id of ids)all.add(id)
    const title=s.heading.replace(/\s*\(([^()]*)\)\s*$/,(whole,inner)=>known(inner).length?'':whole)
    return {number:s.number,title:clip(title,120),tasks:s.tasks.slice(0,MAX.tasks),issues:[...ids]}
  })
  // The rest of the epic belongs to the change too, whatever its children are called.
  const epics=new Set<string>()
  for(const id of all){const i=byId.get(id)!;if(i.issue_type==='epic')epics.add(id);else if(i.parent)epics.add(i.parent)}
  for(const i of board)if(epics.has(i.id)||i.parent&&epics.has(i.parent))all.add(i.id)
  const tasks=parsed.flatMap(s=>s.tasks), completedTasks=tasks.filter(t=>t.done).length
  const work=[...all].map(id=>byId.get(id)!).filter(i=>i.issue_type!=='epic')
  const openIssues=work.filter(i=>!closed(i)).length
  return {name,completedTasks,totalTasks:tasks.length,sections,issues:work.map(i=>i.id),openIssues,
    disagreement:!work.length||!tasks.length?null:completedTasks<tasks.length&&openIssues===0?'tasks_open'
      :completedTasks===tasks.length&&openIssues>0?'issues_open':null}
}

/** The project's own Beads board. A worktree uses the board of its main checkout. Never one further up the disk. */
export async function boardOf(cwd:string):Promise<string|undefined>{
  const here=join(cwd,'.beads')
  const usable=async(dir:string)=>(await stat(join(dir,'metadata.json')).catch(()=>null))?.isFile()
  if(await usable(here))return here
  const common=await run('/usr/bin/git',['--no-optional-locks','-C',cwd,'rev-parse','--git-common-dir'],{timeout:5000}).then(r=>r.stdout.trim(),()=>'')
  const main=common?join(dirname(await realpath(resolve(cwd,common)).catch(()=>resolve(cwd,common))),'.beads'):''
  return main&&await usable(main)?main:undefined
}

export async function bd(command:string,cwd:string,board:string,args:string[]):Promise<Raw[]|undefined>{
  try {
    const {stdout}=await run(command,['--readonly',...args,'--json'],{cwd,timeout:20000,maxBuffer:32*1024*1024,env:{...process.env,BEADS_DIR:board,NO_COLOR:'1'}})
    const data=JSON.parse(stdout.trim()||'[]')
    return Array.isArray(data)?data.filter(i=>typeof i?.id==='string'&&typeof i?.title==='string'&&typeof i?.status==='string'):undefined
  } catch { return undefined }
}

export type PlanDeps={openspecCli?:string,bd?:string}

async function read(cwd:string,deps:PlanDeps):Promise<Plan>{
  const command=deps.bd??'bd'
  const hasSpecs=(await stat(join(cwd,'openspec')).catch(()=>null))?.isDirectory()??false
  const board=await boardOf(cwd)
  const [listed,all,ready]=await Promise.all([
    hasSpecs?openspec(deps.openspecCli,cwd,['list','--json']).then((d:any)=>Array.isArray(d?.changes)?d.changes:undefined,()=>undefined):undefined,
    board?bd(command,cwd,board,['list','--all','--limit','0']):undefined,
    board?bd(command,cwd,board,['ready','--limit','0']):undefined,
  ])
  const names=((listed??[]) as any[]).map(c=>String(c?.name??'')).filter(n=>/^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$/.test(n)).slice(0,MAX.changes)
  const changes=await Promise.all(names.map(async name=>
    linkChange(name,await readFile(join(cwd,'openspec','changes',name,'tasks.md'),'utf8').catch(()=>''),all??[])))
  const wanted=new Set(changes.flatMap(c=>c.issues))
  return {openspec:!!listed,beads:!!all,changes,issues:(all??[]).filter(i=>wanted.has(i.id)).map(issue),
    ready:(ready??[]).filter(i=>i.issue_type!=='epic').slice(0,MAX.ready).map(issue),
    readyTotal:(ready??[]).filter(i=>i.issue_type!=='epic').length,claimed:claimedOf(all??[])}
}

const running=new Map<string,Promise<Plan>>()
/** [read], shared by callers that ask for the same project at the same time. */
export function readPlan(cwd:string,deps:PlanDeps={}):Promise<Plan>{
  const now=running.get(cwd)
  if(now)return now
  const next=read(cwd,deps).finally(()=>running.delete(cwd))
  running.set(cwd,next)
  return next
}

const NAME=/^[A-Za-z0-9][A-Za-z0-9._-]{0,90}$/
const KEEP_MS=15_000
const kept=new Map<string,{at:number,work:Promise<{changes:PlanChange[],claimed:PlanIssue[]}>}>()
/**
 * A project's changes and claimed issues, for the chats of all projects at once (openspec show-session-work D3, D4).
 * Without the OpenSpec CLI, and kept for a few seconds. A change is read where it is being worked on: in the
 * worktree named after it, else in the main checkout [cwd], else in any other of its [worktrees].
 */
export function readWork(cwd:string,worktrees:string[]=[],deps:PlanDeps={}){
  const now=kept.get(cwd)
  if(now&&Date.now()-now.at<KEEP_MS)return now.work
  const work=(async()=>{
    const board=await boardOf(cwd)
    const all=board?await bd(deps.bd??'bd',cwd,board,['list','--all','--limit','0'])??[]:[]
    // An old worktree still has its copy of a change that has since been archived.
    const archived=new Set((await readdir(join(cwd,'openspec','changes','archive')).catch(()=>[])).map(n=>n.replace(/^\d{4}-\d{2}-\d{2}-/,'')))
    const at=new Map<string,string>()
    for(const root of [cwd,...worktrees])
      for(const e of await readdir(join(root,'openspec','changes'),{withFileTypes:true}).catch(()=>[]))
        if(e.isDirectory()&&e.name!=='archive'&&!archived.has(e.name)&&NAME.test(e.name)&&(!at.has(e.name)||basename(root)===e.name))at.set(e.name,root)
    const changes=await Promise.all([...at].map(async([name,root])=>
      linkChange(name,await readFile(join(root,'openspec','changes',name,'tasks.md'),'utf8').catch(()=>''),all)))
    return {changes,claimed:claimedOf(all)}
  })()
  kept.set(cwd,{at:Date.now(),work})
  work.catch(()=>kept.delete(cwd))
  return work
}
