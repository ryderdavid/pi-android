// One research session that is started and empty, so that a new question need not wait for it (openspec add-research-tab D11).
import type { Session } from './session.ts'

/** What the owner's next question gets, or nothing. The spare is in no list, and there is never more than one. */
export class Spare {
  private held:{session:Session,stamp:string,ready:boolean}|null=null
  private timer?:ReturnType<typeof setTimeout>
  private closed=false
  private readonly o:{
    /** Starts a session that is not the owner's yet. */ make:(ended:()=>void)=>Promise<Session>
    /** What a session is started with. Another stamp: this one would be out of date. */ stamp:()=>Promise<string>
    /** Whether there is room for one more. */ room:()=>boolean
    /** One that nobody took ends after this long. */ keepMs:number }
  constructor(o:Spare['o']){ this.o=o }
  /** Its process, for the count of what runs. */
  get there(){ return !!this.held }

  /** Has one ready, of today. Safe to call often; never throws. */
  async keep():Promise<void>{
    if(this.closed||this.o.keepMs<=0)return
    const stamp=await this.o.stamp().catch(()=>null)
    if(stamp===null||this.closed)return
    if(this.held&&this.held.stamp!==stamp)this.drop()
    if(this.held||!this.o.room())return
    // Taken before the first wait, so that two calls make one.
    const mine:{session:Session,stamp:string,ready:boolean}={session:null as unknown as Session,stamp,ready:false}
    this.held=mine
    try {
      const session=await this.o.make(()=>{ if(this.held===mine)this.held=null })
      mine.session=session
      if(this.held!==mine){ session.stop(); return }
      await session.openNew()
      mine.ready=true
      clearTimeout(this.timer); this.timer=setTimeout(()=>{ if(this.held===mine)this.drop() },this.o.keepMs); this.timer.unref()
    } catch { if(this.held===mine)this.held=null; mine.session?.stop() }
  }
  /** The spare, if it is ready and nothing it was started with has changed. It is the owner's from now on. */
  async take():Promise<Session|null>{
    const mine=this.held
    if(!mine?.ready||mine.session.closed)return null
    const stamp=await this.o.stamp().catch(()=>null)
    if(this.held!==mine)return null
    if(stamp!==mine.stamp){ this.drop(); return null }
    this.held=null; clearTimeout(this.timer)
    return mine.session
  }
  /** Makes room, before any chat of the owner has to. */
  drop(){ const mine=this.held; this.held=null; clearTimeout(this.timer); mine?.session?.stop(); return !!mine }
  close(){ this.closed=true; this.drop() }
}
