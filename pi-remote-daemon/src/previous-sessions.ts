import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { WebSocket } from 'ws'
import type { Config } from './config.ts'

const run=promisify(execFile)
const original=/^sess_(?:knowledge_)?[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/
const missing=()=>Object.assign(Error('Previous session unavailable'),{statusCode:404})

// Only for a rolling upgrade on this Mac. Accept no destination from a client.
// Already-authenticated callers may reattach but cannot spawn old hosts.
export type LiveSession = {sessionId:string,workspaceId:string,sessionFile:string|null,running:boolean,terminals:number,attached:boolean,idleMs:number,
  /** The question a turn is stopped on. Absent from a daemon that does not track it. */
  asking?:{title:string,at:number}|null,sessionName?:string|null}

/** Says that a daemon asks, not a phone: a phone has no business with the assistant's session itself. */
export const FROM_DAEMON='x-pi-daemon'
/** With the assistant's own session, which a phone is not told of. A release from before that ignores the question. */
const LISTING='/api/v1/sessions?all=1'
export class PreviousSessions {
  private readonly pid:number
  private readonly port:number
  private readonly headers:Record<string,string>
  constructor(config:Config, pid:number, port:number) {
    if(!Number.isInteger(pid)||pid<2||port===config.port||port<1024||port>65535||
       !Number.isInteger(port)||config.allowedTailscaleUsers.length)throw Error('Invalid previous listener')
    this.pid=pid
    this.port=port
    this.headers={authorization:'Bearer '+config.bearerToken}
  }
  private async origin(id:string) {
    if(!original.test(id))throw missing()
    const result=await run('/usr/sbin/lsof',['-nP','-a','-p',String(this.pid),
      '-iTCP@127.0.0.1:'+this.port,'-sTCP:LISTEN','-t'],{timeout:4000}).catch(()=>null)
    if(result?.stdout.trim()!==String(this.pid))throw missing()
    return '127.0.0.1:'+this.port
  }
  async request(id:string,method:'POST'|'GET'|'DELETE',workspaceId?:string,messages=true) {
    const host=await this.origin(id)
    const suffix=method==='POST'?'':'/'+id+(method==='GET'?'/history'+(messages?'':'?messages=0'):'')
    const response=await fetch('http://'+host+'/api/v1/sessions'+suffix,{
      method,headers:method==='POST'?{...this.headers,'content-type':'application/json'}:this.headers,redirect:'error',signal:AbortSignal.timeout(20000),
      body:method==='POST'?JSON.stringify({workspaceId,sessionId:id}):undefined
    })
    if(!response.ok){
      await response.body?.cancel()
      throw Object.assign(Error('Session rejected'),{statusCode:response.status})
    }
    return method==='DELETE'?undefined:await response.json()
  }
  /** The listening address, after checking the expected process still owns it. Not tied to a session ID. */
  private async address() {
    const result=await run('/usr/sbin/lsof',['-nP','-a','-p',String(this.pid),
      '-iTCP@127.0.0.1:'+this.port,'-sTCP:LISTEN','-t'],{timeout:4000}).catch(()=>null)
    if(result?.stdout.trim()!==String(this.pid))throw missing()
    return '127.0.0.1:'+this.port
  }
  /** Calls a control route on the previous daemon. Null when it does not have the route (an older release). */
  /** [own]: this daemon asks for itself, not for a phone. */
  async call(path:string,method:'GET'|'POST'='GET',body?:object,own=true):Promise<any|null> {
    const host=await this.address()
    const response=await fetch('http://'+host+path,{
      method,headers:{...this.headers,...(own?{[FROM_DAEMON]:'1'}:{}),...(body?{'content-type':'application/json'}:{})},redirect:'error',signal:AbortSignal.timeout(60000),
      body:body?JSON.stringify(body):undefined
    })
    if(response.status===404&&path===LISTING){await response.body?.cancel();return null}
    if(!response.ok){
      await response.body?.cancel()
      throw Object.assign(Error('Previous daemon refused'),{statusCode:response.status})
    }
    return await response.json()
  }
  /** Passes a phone's call on and brings back whatever is said to it. */
  async forward(path:string,method:'GET'|'POST',body?:unknown,whom?:string) {
    const response=await fetch('http://'+await this.address()+path,{
      method,headers:{...this.headers,...(whom?{'x-pi-agent':whom}:{}),...(method==='POST'?{'content-type':'application/json'}:{})},redirect:'error',signal:AbortSignal.timeout(60000),
      body:method==='POST'?JSON.stringify(body??{}):undefined
    })
    return {status:response.status,text:await response.text()}
  }
  /** The previous daemon's live sessions (and those it relays), or null for a release without the listing. */
  async list():Promise<LiveSession[]|null> {
    try { return (await this.call(LISTING))?.sessions ?? null } catch { return null }
  }
  /** True when the previous process answers for this session. */
  async owns(id:string) {
    try { await this.request(id,'GET'); return true } catch { return false }
  }
  async attach(id:string,cursor:number,client:WebSocket,process?:string) {
    client.on('error',()=>client.terminate())
    client.pause()
    let host
    try {host=await this.origin(id)} catch {client.close(4004,'Session unavailable');client.resume();return}
    this.join('ws://'+host+'/ws/v1/sessions/'+id+'?afterSeq='+cursor+(process?'&host='+process:''),client)
  }
  /** Joins a phone's socket with [path] of the previous daemon. */
  async pipe(path:string,client:WebSocket) {
    client.on('error',()=>client.terminate())
    client.pause()
    let host
    try {host=await this.address()} catch {client.close(1013,'Unavailable');client.resume();return}
    this.join('ws://'+host+path,client)
  }
  private join(url:string,client:WebSocket) {
    if(client.readyState!==WebSocket.OPEN)return
    const upstream=new WebSocket(url,
      {headers:this.headers,followRedirects:false,handshakeTimeout:5000,maxPayload:64*1024*1024})
    upstream.on('error',()=>client.terminate())
    for(const [from,to] of [[client,upstream],[upstream,client]]){
      from.on('message',(data,binary)=>{
        if(to.readyState!==WebSocket.OPEN||to.bufferedAmount>16*1024*1024)return from.terminate()
        to.send(data,{binary})
      })
      from.on('close',code=>{
        if(to.readyState===WebSocket.CONNECTING)return to.terminate()
        if(to.readyState===WebSocket.OPEN)to.close(code===1000||code>=3000&&code<=4999?code:1011)
      })
    }
    upstream.once('open',()=>client.resume())
  }
}
