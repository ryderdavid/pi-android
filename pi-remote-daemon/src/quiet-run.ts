// A run of a routine in which nothing changed: from its `routine` message to the end of the answer, with a call of the tool
// `routine` that says so (README of pi-routines). The assistant's screen leaves it out, and it gives no notice.

/** What a coding session writes to him (openspec quiet-coding-handoffs D2). The owner reads it in the coding chat. */
export const TALK='coding.message'
/** A step that the owner approved elsewhere: its specialist tells him how it ended. Named in crew-roster.ts as well. */
const ACT='crew.act'
/** The run that [m] begins, if it is one that may be left out. */
export const quietRun=(m:any):QuietRun|null=>m?.customType==='routine'?new QuietRun():m?.customType===TALK||m?.customType===ACT?new QuietRun(true):null

export class QuietRun {
  private readonly hidden:boolean
  /** [hidden]: whatever he says in it, it is for a coding session. */
  constructor(hidden=false){ this.hidden=hidden }
  private readonly calls=new Set<string>()
  private unchanged=false
  private speaks=false
  /** A message of the run, in order. */
  take(m:any){
    if(m?.role==='assistant'){
      if(m.stopReason==='error'||m.stopReason==='aborted')this.speaks=true
      for(const c of Array.isArray(m.content)?m.content:[]){
        if(c?.type!=='toolCall'||c.name!=='routine'||c.arguments?.action!=='result')continue
        // The owner hears of its end.
        if(c.arguments.changed===false&&!c.arguments.done)this.calls.add(c.id)
        else this.speaks=true
      }
    } else if(m?.role==='toolResult'&&!m.isError&&this.calls.has(m.toolCallId))this.unchanged=true
  }
  get quiet(){ return this.hidden||this.unchanged&&!this.speaks }
}
