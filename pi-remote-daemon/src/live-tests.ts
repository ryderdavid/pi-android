// Live test counts of a session's Gradle runs (openspec add-live-bench D12).
// `scripts/pi-live-tests.init.gradle` appends one JSON line per test event to the file named in PI_LIVE_TESTS.
import { randomUUID } from 'node:crypto'
import { mkdirSync } from 'node:fs'
import { open, rm } from 'node:fs/promises'
import { join } from 'node:path'

/** The newest test task. `total` is that of its last complete run, or null when there was none. */
export type TestRun={task:string,passed:number,failed:number,skipped:number,total:number|null,finished:boolean,startedMsAgo:number}

export class LiveTests {
  readonly file:string
  private offset=0
  private partial=''
  private run:(Omit<TestRun,'startedMsAgo'>&{at:number})|null=null
  private reading:Promise<TestRun|null>|undefined
  constructor(agentDir:string){
    const dir=join(agentDir,'pi-live-tests')
    try { mkdirSync(dir,{recursive:true,mode:0o700}) } catch { /* the listener then has nowhere to write: no counts */ }
    this.file=join(dir,randomUUID()+'.jsonl')
  }
  /** Reads what was appended since the last call. */
  latest(now=Date.now()):Promise<TestRun|null>{
    return this.reading??=this.read(now).finally(()=>{this.reading=undefined})
  }
  private async read(now:number):Promise<TestRun|null>{
    const handle=await open(this.file,'r').catch(()=>null)
    if(handle)try {
      const chunk=Buffer.alloc(256*1024)
      for(;;){
        const {bytesRead}=await handle.read(chunk,0,chunk.length,this.offset)
        if(!bytesRead)break
        this.offset+=bytesRead
        const lines=(this.partial+chunk.toString('utf8',0,bytesRead)).split('\n')
        this.partial=lines.pop()!
        for(const line of lines)this.apply(line)
      }
    } finally { await handle.close() }
    if(!this.run)return null
    const {at,...run}=this.run
    return {...run,startedMsAgo:Math.max(0,now-at)}
  }
  private apply(line:string){
    let e:any
    try { e=JSON.parse(line) } catch { return }
    if(typeof e?.task!=='string')return
    if(e.e==='start'){
      this.run={task:e.task.slice(0,200),passed:0,failed:0,skipped:0,total:Number.isInteger(e.total)&&e.total>0?e.total:null,finished:false,at:Number(e.at)||0}
    } else if(this.run&&this.run.task===e.task){
      if(e.e==='end')this.run.finished=true
      else if(e.e==='test'){ if(e.r==='FAILURE')this.run.failed++; else if(e.r==='SKIPPED')this.run.skipped++; else this.run.passed++ }
    }
  }
  dispose(){ void rm(this.file,{force:true}).catch(()=>{}) }
}
