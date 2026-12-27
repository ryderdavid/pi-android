// A run of a routine in which nothing changed: from its `routine` message to the end of the answer, with a call of the tool
// `routine` that says so (README of pi-routines). The assistant's screen leaves it out, and it gives no notice.

export const startsRoutine=(m:any)=>m?.customType==='routine'

export class QuietRun {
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
  get quiet(){ return this.unchanged&&!this.speaks }
}
