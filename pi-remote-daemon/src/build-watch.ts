// The builds in line as the phone shows them (openspec show-builds-in-line D4, D5, D9 to D11). Reads what
// build-line.ts keeps, asks Git what contains what, and leaves out builds whose process is gone.
import { execFile } from 'node:child_process'
import { basename } from 'node:path'
import { promisify } from 'node:util'
import { PS_ENV, changeLine, inOrder, lineStamp, psArgs, readLine, type Build, type BuildChat } from './build-line.ts'

const run=promisify(execFile)

/** The name of a build is its chat's name; null when it has none. */
export type Lacked={id:string|null,title:string|null,branch:string|null,commit:string,shipped:boolean}
export type BuildItem={id:string,project:string,branch:string|null,commit:string,state:'building'|'ready'|'working',title:string|null,
  /** Null: started outside a chat. */
  chat:{id:string,sessionFile:string,workspaceId:string|null}|null,
  startedAt:number|null,lacks:Lacked[],/** Its chat was asked for exactly this. */ asked:boolean}

export type BuildHost={
  title(chat:BuildChat):Promise<string|null>
  /** Where the chat's file is now, and the workspace it belongs to. */
  place(chat:BuildChat):Promise<{sessionFile:string,workspaceId:string|null}>
  /** Chats with a turn going on. */
  busy():Promise<Set<string>>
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

Merge or rebase so that your branch contains ${many?'them':'it'}, keep both sides' work, and run the affected tests again. Then say here that it is ready. This is not yet a yes to release.`
}

export class BuildWatch {
  private readonly agentDir:string
  private readonly host:BuildHost
  /** What contains what never changes, so each pair is asked once. */
  private readonly known=new Map<string,boolean>()
  private readonly asking=new Set<string>()
  private shown='[]'
  private reading:Promise<BuildItem[]>|undefined
  items:BuildItem[]=[]
  constructor(agentDir:string,host:BuildHost){ this.agentDir=agentDir; this.host=host }

  /** Reads the line again. True when the phone has to hear of it. */
  async refresh():Promise<boolean>{
    this.items=await(this.reading??=this.read().finally(()=>{this.reading=undefined}))
    const now=JSON.stringify(this.items)
    if(now===this.shown)return false
    this.shown=now
    return true
  }

  private async contains(repo:string,commit:string,earlier:string){
    if(commit===earlier)return true
    const key=commit+' '+earlier, known=this.known.get(key)
    if(known!==undefined)return known
    const answer=await run('/usr/bin/git',['-C',repo,'merge-base','--is-ancestor',earlier,commit],{timeout:10000}).then(()=>true,e=>e.code===1?false:null)
    // Git no longer has one of them: nothing can be said, so nothing is claimed to be missing.
    if(answer===null)return true
    if(this.known.size>=500)this.known.clear()
    this.known.set(key,answer)
    return answer
  }
  private async tip(b:Build){
    if(b.state==='running'||!b.branch)return b.commit
    return run('/usr/bin/git',['-C',b.project,'rev-parse','--verify','--quiet',`refs/heads/${b.branch}^{commit}`],{timeout:10000}).then(r=>r.stdout.trim(),()=>b.commit)
  }
  private async read():Promise<BuildItem[]>{
    if(!lineStamp(this.agentDir))return []
    const line=readLine(this.agentDir)
    if(!line.builds.length)return []
    const alive=(await Promise.all(line.builds.map(async b=>b.state==='waiting'
      ||await run('/bin/ps',psArgs(b.pid!),{timeout:10000,env:PS_ENV}).then(r=>r.stdout.trim()===b.pidStart,()=>false)?b:null))).filter(b=>b!==null)
    const busy=alive.some(b=>b.state==='waiting'&&b.chat)?await this.host.busy():new Set<string>()
    const items:BuildItem[]=[]
    // The project with the build that is furthest along comes first.
    for(const project of new Set(inOrder(alive).map(b=>b.project))){
      const out=line.shipped[project], ahead:Lacked[]=[]
      if(out)ahead.push({id:null,title:out.chat&&await this.host.title(out.chat),branch:out.branch,commit:out.commit,shipped:true})
      for(const b of inOrder(alive.filter(b=>b.project===project))){
        const commit=await this.tip(b), title=b.chat&&await this.host.title(b.chat), lacks:Lacked[]=[]
        for(const a of ahead)if(!await this.contains(project,commit,a.commit))lacks.push(a)
        const at=b.chat&&await this.host.place(b.chat)
        items.push({id:b.id,project:basename(project),branch:b.branch,commit,state:b.state==='running'?'building':b.chat&&busy.has(b.chat.id)?'working':'ready',title,
          chat:b.chat&&{id:b.chat.id,...at!},startedAt:b.startedAt??null,lacks,asked:!!b.asked&&b.asked===askedFor({commit,lacks})})
        ahead.push({id:b.id,title,branch:b.branch,commit,shipped:false})
      }
    }
    return items
  }

  /** Asks the chat of build [id] to add what it lacks. False: there is nothing to ask, or nobody. */
  async ask(id:string):Promise<boolean>{
    if(this.asking.has(id))return true
    this.asking.add(id)
    try {
      const b=(await this.read()).find(b=>b.id===id)
      if(!b?.chat?.workspaceId||!b.lacks.length)return false
      if(b.asked)return true
      await this.host.send({...b.chat,workspaceId:b.chat.workspaceId},request(b))
      changeLine(this.agentDir,line=>{ const kept=line.builds.find(k=>k.id===id); if(kept)kept.asked=askedFor(b) })
      return true
    } finally { this.asking.delete(id) }
  }
}
