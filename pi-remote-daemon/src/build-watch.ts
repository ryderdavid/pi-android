// The builds in line as the phone shows them (openspec show-builds-in-line D4, D5, D9 to D11). Reads what
// build-line.ts keeps, asks Git what contains what, and leaves out builds whose process is gone.
import { execFile } from 'node:child_process'
import { basename } from 'node:path'
import { promisify } from 'node:util'
import { findWork, type FoundWork, type WorkGroup } from './build-work.ts'
import { MAIN_REFS, PS_ENV, Refused, changeLine, inOrder, leave, lineStamp, psArgs, readLine, readyRef, send, unsent, type Build, type BuildChat, type Line, type Ready } from './build-line.ts'

const run=promisify(execFile)

/** The name of a build is its chat's name; null when it has none. */
export type Lacked={id:string|null,title:string|null,branch:string|null,commit:string,shipped:boolean}
export type BuildItem={id:string,project:string,branch:string|null,commit:string,state:'building'|'ready'|'working',title:string|null,
  /** Null: started outside a chat. */
  chat:{id:string,sessionFile:string,workspaceId:string|null}|null,
  startedAt:number|null,lacks:Lacked[],/** Its chat was asked for exactly this. */ asked:boolean,
  /** The owner sent it and its chat is taking in what it lacks (openspec send-ready-builds D7). A field of its own: older apps skip a state they don't know. */ merging:boolean}
/** Finished work in no build yet. [commits]: how many of its commits main lacks; 0 when it is on main. */
export type ReadyItem={id:string,project:string,branch:string|null,commit:string,title:string|null,commits:number,chat:NonNullable<BuildItem['chat']>}
/** Work that has more to do than its release. [left]: its open steps, null without a plan. */
export type MakingItem=Omit<ReadyItem,'chat'>&{chat:BuildItem['chat'],left:number|null}
/** The last build of a project that went out. [number]: from the commit's subject, if it says one. */
export type LastItem={project:string,commit:string,title:string|null,number:number|null,at:number}
type View={builds:BuildItem[],ready:ReadyItem[],making:MakingItem[],last:LastItem[]}
type Found=FoundWork&{project:string,chat:BuildChat|null,name:string}
/** How often Git is asked whether anything moved, and how long an unchanged answer counts: a worktree's files leave no trace there. */
const LOOK_MS=10_000, STALE_MS=60_000
/** A chat that was just told needs a moment to begin. */
const BEGIN_MS=60_000

export type BuildHost={
  title(chat:BuildChat):Promise<string|null>
  /** Where the chat's file is now, and the workspace it belongs to. */
  place(chat:BuildChat):Promise<{sessionFile:string,workspaceId:string|null}>
  /** Chats with a turn going on. */
  busy():Promise<Set<string>>
  /** The chat that last worked on each group, by key. */
  owners?(groups:WorkGroup[],project:string):Promise<Map<string,{file:string,name:string|null}>>
  /** Puts a message into the chat, wherever it is. Throws when that is not possible now. */
  send(chat:{id:string,sessionFile:string,workspaceId:string},text:string):Promise<void>
}

const askedFor=(b:{commit:string,lacks:Lacked[]})=>[b.commit,...b.lacks.map(l=>l.commit)].join(' ')
const called=(l:{title:string|null,branch:string|null,commit:string})=>[l.title&&`"${l.title}"`,`(${l.branch?`branch ${l.branch}, `:''}commit ${l.commit.slice(0,8)})`].filter(Boolean).join(' ')

/** What the chat is told. It says who asks, because the owner only tapped a button. */
export function request(b:Pick<BuildItem,'project'|'branch'|'commit'|'lacks'>){
  const many=b.lacks.length>1
  return `The owner tapped "Ask this chat to add it" in the Builds card. Your build of ${b.project} ${called({...b,title:null})} lacks ${many?'builds that go':b.lacks[0].shipped?'a build that went':'a build that goes'} out before it:

${b.lacks.map(l=>`- ${called(l)}, ${l.shipped?'which has gone out already':'ahead of yours in line'}`).join('\n')}

Bring your work onto main if it is not there, and make sure that ${many?'they are':'it is'} on main too: take in the latest main, keep both sides' work, and run the affected tests again. Then say here that it is ready. This is not yet a yes to release.`
}

/** What the chat that leads a sent build is told (openspec send-ready-builds D4, D5). */
export function sendRequest(project:string,parts:Pick<ReadyItem,'title'|'branch'|'commit'|'commits'>[]){
  const one=parts.length===1
  return `The owner tapped "Build" in the Builds card of ${project} for ${one?'this work':`these ${parts.length}, to go out as one build, and you put it together`}:

${parts.map(p=>`- ${called(p)}, ${p.commits?`${p.commits} ${p.commits===1?'commit':'commits'} not on main yet`:'on main'}`).join('\n')}

It has its place in line already. What to do:
1. Bring onto main what is not there yet, with its tests green (the land tool).
2. Run \`node tools/build-line.mjs join\` from there, which keeps the place.
3. When nothing is ahead of it any more, take the latest main and build and sign exactly that. A build has everything on main, also what the owner did not tick: leave nothing out, and tell him in a sentence what else goes along.

The tap is his yes to merging, building and signing. It is not a yes to install or to roll out a daemon: ask him once when the build is there.`
}

export class BuildWatch {
  private readonly agentDir:string
  private readonly host:BuildHost
  /** What contains what never changes, so each pair is asked once. */
  private readonly known=new Map<string,boolean>()
  private readonly asking=new Set<string>()
  private shown=JSON.stringify({builds:[],ready:[],making:[],last:[]})
  private reading:Promise<View>|undefined
  items:BuildItem[]=[]
  ready:ReadyItem[]=[]
  making:MakingItem[]=[]
  last:LastItem[]=[]
  private found:Found[]=[]
  private looking:Promise<void>|undefined
  private looked={at:0,stamp:'',full:0}
  constructor(agentDir:string,host:BuildHost){ this.agentDir=agentDir; this.host=host }

  /** Looks for work that is in no build (openspec find-finished-work D8). True when it was looked for afresh. */
  async look(now=Date.now()):Promise<boolean>{
    if(this.looking){ await this.looking; return false }
    if(!lineStamp(this.agentDir))return false
    const line=readLine(this.agentDir), moved=lineStamp(this.agentDir)
    if(now-this.looked.at<LOOK_MS&&this.looked.stamp.startsWith(moved+'\n'))return false
    let done!:()=>void
    this.looking=new Promise(r=>{done=r})
    try {
      const projects=Object.keys(line.shipped), refs=await Promise.all(projects.map(p=>run('/usr/bin/git',['-C',p,'for-each-ref','--format=%(objectname) %(refname)','refs/heads','refs/remotes/origin/main','refs/remotes/origin/master'],{timeout:10000}).then(r=>r.stdout,()=>'')))
      const stamp=moved+'\n'+refs.join('\n')
      if(stamp===this.looked.stamp&&now-this.looked.full<STALE_MS){ this.looked.at=now; return false }
      const found:Found[]=[]
      for(const project of projects)found.push(...await this.lookIn(project,line).catch(()=>this.found.filter(f=>f.project===project)))
      this.found=found
      this.looked={at:now,stamp,full:now}
      return true
    } finally { this.looking=undefined; done() }
  }
  private async lookIn(project:string,line:Line):Promise<Found[]>{
    let main:string|undefined
    for(const ref of MAIN_REFS)if(await this.commitOf(project,ref)){ main=ref; break }
    if(!main)return []
    const built=[line.shipped[project].commit,...await Promise.all(line.builds.filter(b=>b.project===project).map(async b=>(await this.tips(b)).has))]
    const work=await findWork(project,main,built), owners=await this.host.owners?.(work,project)??new Map<string,{file:string,name:string|null}>()
    return work.map(w=>{
      const own=owners.get(w.key), id=own&&/_([A-Za-z0-9-]{8,128})\.jsonl$/.exec(own.file)?.[1]
      return {...w,project,chat:id?{id,file:own!.file}:null,name:w.title??own?.name??w.subject}
    })
  }
  /** Found work that no chat has announced and no build has. */
  private unsaid(line:Line,alive:Build[]){
    const said=line.ready??[]
    return this.found.filter(f=>!said.some(r=>r.id===f.id||r.project===f.project&&(f.chat?.id===r.chat.id||!!f.branch&&f.branch===r.branch))
      &&!alive.some(b=>b.project===f.project&&(!!f.chat&&b.chat?.id===f.chat.id||b.parts?.includes(f.id)||!!f.branch&&b.branch===f.branch)))
  }

  /** Reads the line again. True when the phone has to hear of it. */
  async refresh():Promise<boolean>{
    const view=await(this.reading??=this.read().finally(()=>{this.reading=undefined}))
    this.items=view.builds; this.ready=view.ready; this.making=view.making; this.last=view.last
    const now=JSON.stringify(view)
    if(now===this.shown)return false
    this.shown=now
    return true
  }

  /** Null when Git no longer has one of them. */
  private async contains(repo:string,commit:string,earlier:string):Promise<boolean|null>{
    if(commit===earlier)return true
    const key=commit+' '+earlier, known=this.known.get(key)
    if(known!==undefined)return known
    const answer=await run('/usr/bin/git',['-C',repo,'merge-base','--is-ancestor',earlier,commit],{timeout:10000}).then(()=>true,e=>e.code===1?false:null)
    if(answer===null)return null
    if(this.known.size>=500)this.known.clear()
    this.known.set(key,answer)
    return answer
  }
  private async commitOf(repo:string,ref:string){
    return run('/usr/bin/git',['-C',repo,'rev-parse','--verify','--quiet',ref+'^{commit}'],{timeout:10000}).then(r=>r.stdout.trim(),()=>null)
  }
  private async main(repo:string){
    for(const ref of MAIN_REFS){ const commit=await this.commitOf(repo,ref); if(commit)return commit }
    return null
  }
  /** What a build will have, and what was asked to go out with it (openspec build-from-main D2; the same as in build-line.ts). */
  private async tips(b:Build):Promise<{has:string,wants:string}>{
    if(b.state==='running')return {has:b.commit,wants:b.commit}
    const main=await this.main(b.project)
    if(main&&await this.contains(b.project,main,b.commit))return {has:main,wants:b.commit}
    const tip=b.branch&&await this.commitOf(b.project,'refs/heads/'+b.branch)||b.commit
    return {has:tip,wants:tip}
  }
  private async read():Promise<View>{
    if(!lineStamp(this.agentDir))return {builds:[],ready:[],making:[],last:[]}
    const line=readLine(this.agentDir)
    const alive=(await Promise.all(line.builds.map(async b=>b.state==='waiting'
      ||await run('/bin/ps',psArgs(b.pid!),{timeout:10000,env:PS_ENV}).then(r=>r.stdout.trim()===b.pidStart,()=>false)?b:null))).filter(b=>b!==null)
    const busy=alive.some(b=>b.state==='waiting'&&b.chat)?await this.host.busy():new Set<string>()
    const items:BuildItem[]=[]
    // The project with the build that is furthest along comes first.
    for(const project of new Set(inOrder(alive).map(b=>b.project))){
      const out=line.shipped[project], ahead:Lacked[]=[]
      if(out)ahead.push({id:null,title:out.chat&&await this.host.title(out.chat),branch:out.branch,commit:out.commit,shipped:true})
      for(const b of inOrder(alive.filter(b=>b.project===project))){
        const {has:commit,wants}=await this.tips(b), title=await this.titleOf(b,line.ready??[]), lacks:Lacked[]=[]
        // When nothing can be said, nothing is claimed to be missing.
        for(const a of ahead)if(await this.contains(project,commit,a.commit)===false)lacks.push(a)
        const working=!!b.chat&&busy.has(b.chat.id)
        const at=b.chat&&await this.host.place(b.chat)
        items.push({id:b.id,project:basename(project),branch:b.branch,commit,state:b.state==='running'?'building':working?'working':'ready',title,
          chat:b.chat&&{id:b.chat.id,...at!},startedAt:b.startedAt??null,lacks,asked:!!b.asked&&b.asked===askedFor({commit,lacks}),
          merging:b.state==='waiting'&&!!b.parts&&!!lacks.length&&(working||Date.now()-b.joinedAt<BEGIN_MS)})
        ahead.push({id:b.id,title,branch:b.branch,commit:wants,shipped:false})
      }
    }
    const ready:ReadyItem[]=[]
    for(const r of unsent(line.ready,alive)){
      const {wants:commit}=await this.tips({...r,branch:readyRef(r),state:'waiting',joinedAt:0}), out=line.shipped[r.project]
      if(out&&await this.contains(r.project,out.commit,commit))continue
      ready.push({id:r.id,project:basename(r.project),branch:r.branch,commit,title:r.title??await this.host.title(r.chat),commits:await this.unmerged(r.project,commit),chat:{id:r.chat.id,...await this.host.place(r.chat)}})
    }
    const making:MakingItem[]=[]
    for(const f of this.unsaid(line,alive)){
      const chat=f.chat&&{id:f.chat.id,...await this.host.place(f.chat)}
      const item={id:f.id,project:basename(f.project),branch:f.branch,commit:f.commit,title:f.name,commits:f.commits}
      // Without a chat nobody could be told to build it. It still shows, and goes along with any build once it is on main.
      if(f.finished&&chat)ready.push({...item,chat})
      else making.push({...item,chat,left:f.left})
    }
    const last=await Promise.all(Object.entries(line.shipped).sort((a,b)=>b[1].at-a[1].at).map(async([project,s])=>({project:basename(project),commit:s.commit,at:s.at,
      title:s.chat&&await this.host.title(s.chat),number:await this.numberOf(project,s.commit)})))
    return {builds:items,ready,making,last}
  }
  /** A sent build is called after everything in it. */
  private async titleOf(b:Build,ready:Ready[]){
    const parts=(b.parts??[]).map(id=>ready.find(r=>r.id===id)).filter(r=>r!==undefined)
    if(parts.length>1)return (await Promise.all(parts.map(async r=>r.title??await this.host.title(r.chat)??r.branch))).filter(Boolean).join(', ')
    return parts[0]?.title??(b.chat&&this.host.title(b.chat))
  }
  private readonly numbers=new Map<string,number|null>()
  private async numberOf(repo:string,commit:string){
    if(!this.numbers.has(commit)){
      const subject=await run('/usr/bin/git',['-C',repo,'log','-1','--format=%s',commit,'--'],{timeout:10000}).then(r=>r.stdout,()=>'')
      this.numbers.set(commit,Number(/\bbuild (\d+)\b/i.exec(subject)?.[1])||null)
    }
    return this.numbers.get(commit)!
  }
  /** How many commits up to [commit] main lacks. What was pushed counts: the main checkout is often behind. */
  private async unmerged(repo:string,commit:string){
    for(const main of MAIN_REFS){
      const count=await run('/usr/bin/git',['-C',repo,'rev-list','--count',`${main}..${commit}`,'--'],{timeout:10000}).then(r=>Number(r.stdout),()=>null)
      if(count!==null)return count
    }
    return 0
  }

  /** Sends ready work [ids] as one build, and tells the chat that leads. Throws, with the line as before, when that chat cannot be told. */
  async send(ids:string[]){
    const known=(await this.read()).ready, parts=ids.map(id=>known.find(r=>r.id===id)), [lead]=parts
    if(!lead||parts.some(p=>!p))throw new Refused('Not all of it is ready any more.')
    if(!lead.chat.workspaceId)throw new Refused('The folder of its chat is gone.')
    // Its place is taken first, so that a second tap finds nothing to send.
    const found=this.found.filter(f=>ids.includes(f.id)&&f.chat).map(f=>({id:f.id,project:f.project,branch:f.branch,commit:f.commit,chat:f.chat!,at:Date.now(),title:f.name}))
    const said=new Set((readLine(this.agentDir).ready??[]).map(r=>r.id))
    const {build}=send(this.agentDir,ids,Date.now(),found)
    try { await this.host.send({...lead.chat,workspaceId:lead.chat.workspaceId},sendRequest(lead.project,parts as ReadyItem[])) }
    catch(e){
      try {
        leave(this.agentDir,null,build.id)
        // What was only found is found again.
        changeLine(this.agentDir,line=>{ line.ready=line.ready?.filter(r=>said.has(r.id)||!ids.includes(r.id)) })
      } catch {}
      throw e
    }
  }

  /** Asks the chat of build [id] to add what it lacks. False: there is nothing to ask, or nobody. */
  async ask(id:string):Promise<boolean>{
    if(this.asking.has(id))return true
    this.asking.add(id)
    try {
      const b=(await this.read()).builds.find(b=>b.id===id)
      if(!b?.chat?.workspaceId||!b.lacks.length)return false
      if(b.asked)return true
      await this.host.send({...b.chat,workspaceId:b.chat.workspaceId},request(b))
      changeLine(this.agentDir,line=>{ const kept=line.builds.find(k=>k.id===id); if(kept)kept.asked=askedFor(b) })
      return true
    } finally { this.asking.delete(id) }
  }
}
