// The assistant while an earlier daemon still has him (openspec run-assistant-on-pi D12): during an update the phone
// already talks to the new one, but he only moves when he is idle. Until then his screen's calls go to where he is, so
// that a question that waits can be answered.
import type { FastifyReply, FastifyRequest } from 'fastify'
import type { WebSocket } from 'ws'
import type { AgentSummary } from './agent-link.ts'
import { ASSISTANT } from './assistant.ts'
import type { PreviousSessions } from './previous-sessions.ts'

export class AgentRelay {
  private readonly previous:PreviousSessions
  private readonly o:{here():boolean,changed():void,everyMs:number}
  private readonly sockets=new Set<WebSocket>()
  private timer:NodeJS.Timeout|undefined
  private closed=false
  /** An earlier daemon has him. */
  held=false
  summary:AgentSummary|null=null
  /** Until the first look nobody knows where he is. */
  readonly known:Promise<void>

  constructor(previous:PreviousSessions,o:AgentRelay['o']){
    this.previous=previous; this.o=o
    this.known=this.look()
  }
  private async look():Promise<void>{
    let held=false, summary:AgentSummary|null=null
    try {
      if(!this.o.here()&&(await this.previous.list())?.some(s=>s.workspaceId===ASSISTANT)){
        summary=(await this.previous.call('/api/v1/agent'))?.agent??null
        // An earlier release has him, but not behind his own screen.
        held=summary?.engine==='pi'
      }
    } catch {}
    if(this.closed)return
    if(this.o.here())held=false
    const news=held!==this.held||JSON.stringify(summary)!==JSON.stringify(this.summary)
    this.held=held; this.summary=held?summary:null
    // The phones come back at once, and are then answered from here.
    if(!held)for(const s of this.sockets)s.close(1012,'Moved')
    if(news)this.o.changed()
    if(!this.o.here())this.timer=setTimeout(()=>void this.look(),this.o.everyMs).unref()
  }
  /** He has come here. */
  moved(){ clearTimeout(this.timer); void this.look() }
  close(){ this.closed=true; clearTimeout(this.timer); for(const s of this.sockets)s.close(1001,'Closing') }

  async forward(req:FastifyRequest,reply:FastifyReply,body:unknown=req.body){
    const answer=await this.previous.forward(req.url,req.method as 'GET'|'POST',body,req.headers['x-pi-agent'] as string|undefined)
    return reply.code(answer.status).type('application/json').send(answer.text)
  }
  async attach(socket:WebSocket,path='/ws/v1/agent'){
    this.sockets.add(socket)
    socket.on('close',()=>this.sockets.delete(socket))
    await this.previous.pipe(path,socket)
  }
}
