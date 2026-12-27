// The screen of the assistant's own computer on the phone (openspec run-assistant-on-pi D4, D5): watching it,
// and the owner's control, which must neither be lost by accident nor kept by a phone that is gone.
//
// The daemon has no way to that computer itself. The package pi-computer brings a small command for it, and what
// the computer calls its screen never leaves this process: the phone gets a pass for a short time.
import { execFile, spawn } from 'node:child_process'
import { randomBytes, timingSafeEqual } from 'node:crypto'
import { mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { extname, join } from 'node:path'
import { Duplex } from 'node:stream'
import type { FastifyInstance } from 'fastify'
import { WebSocket } from 'ws'
import { shim } from './screen-page.ts'

/** The phone says every 30 s that it is still there. */
const LEASE_MS=90_000
/** Between asking for the address and connecting. An open connection is not cut when it runs out. */
const PASS_MS=2*60_000
const PAGE_MS=10*60_000
const MAX_BUFFERED=4*1024*1024
const TYPES:Record<string,string>={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8',
  '.svg':'image/svg+xml','.png':'image/png','.json':'application/json','.woff':'font/woff','.woff2':'font/woff2','.ttf':'font/ttf'}

/** The phone is told that asking again would not help. */
export class ScreenRefused extends Error {}
export type ScreenStatus={state:'running'|'stopped',control:'none'|'owner',leaseId?:string,screen:boolean,width:number,height:number}
type Lease={id:string,token:string,until:number}
type Pass={secret:string,kind:'view'|'control',token:string,until:number,lease?:string}
type Command=(args:string[],ms:number)=>Promise<any>

const secret=()=>randomBytes(24).toString('base64url')

export class AssistantScreen {
  /** Marks what this daemon wrote into the file that it shares with the one before or after it. */
  private readonly me=randomBytes(8).toString('hex')
  private readonly script:string
  private readonly held:string
  private readonly leaseMs:number
  private lease:Lease|null=null
  private timer?:NodeJS.Timeout
  private passes:Pass[]=[]
  private readonly open=new Set<{phone:WebSocket,lease?:string}>()
  private page:{at:number,files:Promise<Map<string,Buffer>>}|null=null
  /** One change of control at a time, so that a late "take" cannot undo a "give". */
  private turn:Promise<unknown>=Promise.resolve()

  /** [script]: pi-computer's `bin/screen.ts`. [agentDir]: where the assistant looks whether the owner has the screen. */
  constructor(script:string,agentDir:string,leaseMs=LEASE_MS){
    this.script=script; this.leaseMs=leaseMs
    this.held=join(agentDir,'assistant','control.json')
    mkdirSync(join(agentDir,'assistant'),{recursive:true,mode:0o700})
  }
  private recovered=false
  /** A daemon that was killed may have left the way in open. Called once he is here: before that another one may have the owner on his screen. */
  recover(){
    if(this.recovered)return
    this.recovered=true
    const lease=this.shared()
    // The owner has the screen through the daemon before this one. He keeps it, as long as his phone says so.
    if(lease){ if(this.lease?.id!==lease.id)this.lease=lease; this.extend(this.lease!) }
    else if(!lease&&(this.told().until??0)>0){ this.tell(0); void this.command(['release'],40_000).catch(()=>{}) }
  }
  private readonly command:Command=(args,ms)=>new Promise((done,fail)=>execFile(process.execPath,[this.script,...args],
    {timeout:ms,maxBuffer:16*1024*1024,cwd:'/'},(error,out)=>{
      if(error)return fail(Error('the screen command '+args[0]+' failed'))
      try { done(JSON.parse(out)) } catch(e){ fail(e) }
    }))
  /**
   * The assistant's own actions on the screen wait until this moment. With the [lease] it is also how two daemons know
   * the same control during an update: the phone may say to either one that it is still there, or give it back.
   */
  private tell(until:number,lease?:Lease){
    writeFileSync(this.held+'.tmp',JSON.stringify({until,...(lease?{id:lease.id,token:lease.token,by:this.me}:{})}),{mode:0o600})
    renameSync(this.held+'.tmp',this.held)
  }
  private told():{until?:number,id?:string,token?:string,by?:string}{ try { return JSON.parse(readFileSync(this.held,'utf8')) } catch { return {} } }
  /** The control that somebody has now, through whichever daemon. */
  private shared():Lease|null{
    const {until,id,token}=this.told()
    return until&&until>Date.now()&&id&&token?{id,token,until}:null
  }
  private inTurn<T>(work:()=>Promise<T>):Promise<T>{ const next=this.turn.then(work,work); this.turn=next.catch(()=>{}); return next }

  async status():Promise<ScreenStatus>{
    const {state}=await this.command(['status'],15_000)
    const lease=this.shared()
    return {state,control:lease?'owner':'none',...(lease?{leaseId:lease.id}:{}),screen:state==='running',width:1280,height:800}
  }
  async wake(){ if((await this.status()).state!=='running')await this.command(['start'],240_000); return this.status() }

  private mine(id:string|undefined):Lease{
    const lease=this.shared()
    if(!lease||lease.id!==id)throw new ScreenRefused()
    if(this.lease?.id!==id)this.lease=lease
    return this.lease!
  }
  async screen(leaseId?:string):Promise<string>{
    const lease=leaseId===undefined?null:this.mine(leaseId)
    const token=lease?.token??(await this.command(['view'],40_000)).token as string
    if(lease)this.mine(leaseId)
    const pass:Pass={secret:secret(),kind:lease?'control':'view',token,until:Date.now()+PASS_MS,...(lease?{lease:lease.id}:{})}
    this.passes=[...this.passes.filter(p=>p.until>Date.now()),pass].slice(-20)
    return '/novnc/session/'+pass.kind+'/'+pass.secret+'/embed.html?view_only='+!lease
  }
  take():Promise<string>{ return this.inTurn(async()=>{
    // The owner has more than one device, and the last one he picks up is the one he means.
    this.lease=this.shared()??this.lease
    if(this.lease)await this.end()
    const lease={id:secret(),token:secret(),until:0}
    // First the assistant stops acting, then the owner gets the mouse.
    this.extend(lease)
    this.lease=lease
    try { await this.command(['control',lease.token],50_000) } catch(e){ await this.end(); throw e }
    return lease.id
  }) }
  private extend(lease:Lease){
    lease.until=Date.now()+this.leaseMs
    this.tell(lease.until,lease)
    clearTimeout(this.timer)
    this.timer=setTimeout(()=>void this.inTurn(async()=>{
      if(this.lease!==lease||lease.until>Date.now())return
      if(this.told().id===lease.id&&this.told().by===this.me)await this.end(); else this.pass()
    }),this.leaseMs+50)
    this.timer.unref()
  }
  keep(leaseId?:string){ if(leaseId!==undefined)this.extend(this.mine(leaseId)) }
  give(leaseId?:string):Promise<void>{ return this.inTurn(async()=>{ if(leaseId===undefined)return; this.mine(leaseId); await this.end() }) }
  /** Another daemon looks after it now, or has ended it. */
  private pass(){ this.lease=null; clearTimeout(this.timer) }
  private async end(){
    const lease=this.lease
    if(!lease)return
    this.lease=null
    clearTimeout(this.timer)
    this.passes=this.passes.filter(p=>p.lease!==lease.id)
    for(const o of this.open)if(o.lease===lease.id)o.phone.close(4001,'Control ended')
    // The assistant goes on only when nobody else can act there any more. Until then he waits, and nobody has the control.
    this.tell(Date.now()+this.leaseMs)
    try { await this.command(['release',lease.token],40_000) } catch { /* a computer that is gone has no way in */ } finally { this.tell(0) }
  }
  async close(){ for(const o of this.open)o.phone.terminate(); await this.inTurn(async()=>{ if(this.told().by===this.me)await this.end(); else this.pass() }) }

  /** What a pass opens, or null. Compared in constant time, because it is all that protects the screen. */
  admitted(kind:string,given:string):Pass|null{
    const a=Buffer.from(given)
    return this.passes.find(p=>{
      const b=Buffer.from(p.secret)
      return p.kind===kind&&a.length===b.length&&timingSafeEqual(a,b)&&(p.until>Date.now()||(!!p.lease&&p.lease===this.lease?.id))
    })??null
  }
  async file(path:string,pass:Pass):Promise<{type:string,body:Buffer|string}|null>{
    if(!this.page||Date.now()-this.page.at>PAGE_MS){
      const files=this.command(['page'],40_000).then(r=>new Map(Object.entries(r.files as Record<string,string>).map(([k,v])=>[k,Buffer.from(v,'base64')])))
      const page=this.page={at:Date.now(),files}
      files.catch(()=>{ if(this.page===page)this.page=null })
    }
    const body=(await this.page.files).get(path), type=TYPES[extname(path)]
    if(!body||!type)return null
    return {type,body:extname(path)==='.html'?shim(body.toString('utf8'),pass.kind==='view'):body}
  }
  join(phone:WebSocket,pass:Pass){
    const child=spawn(process.execPath,[this.script,'pipe'],{stdio:['pipe','pipe','ignore'],cwd:'/'})
    const pipe=Duplex.from({writable:child.stdin,readable:child.stdout})
    pipe.on('error',()=>{}); child.on('error',()=>{})
    const entry={phone,lease:pass.lease}
    this.open.add(entry)
    const computer=new WebSocket('ws://computer/websockify?token='+encodeURIComponent(pass.token),['binary'],
      {createConnection:()=>pipe as any,perMessageDeflate:false,handshakeTimeout:15_000})
    let early:Buffer[]=[]
    const over=()=>{ this.open.delete(entry); computer.terminate(); child.kill(); if(phone.readyState===phone.OPEN)phone.close(1011,'Screen closed') }
    phone.on('message',(data:Buffer)=>{ if(computer.readyState===computer.OPEN)computer.send(data); else if(early.length<20)early.push(data) })
    computer.on('open',()=>{ for(const d of early)computer.send(d); early=[] })
    computer.on('message',(data:Buffer)=>{
      if(phone.readyState!==phone.OPEN)return
      phone.send(data,()=>{ if(phone.bufferedAmount<MAX_BUFFERED/2)computer.resume() })
      if(phone.bufferedAmount>MAX_BUFFERED)computer.pause()
    })
    for(const end of ['close','error'] as const){ computer.on(end,over); phone.on(end,over) }
    child.on('close',over)
  }
}

const PAGE='/novnc/session/'
/** Whether a request brings its own pass, because a page in the phone's viewer cannot send the daemon's token. */
export const isScreenPath=(url:string)=>url.startsWith(PAGE)
export function registerScreen(app:FastifyInstance,screen:AssistantScreen){
  const find=(req:any)=>screen.admitted(req.params.kind,req.params.pass)
  app.get(PAGE+':kind/:pass/websockify',{websocket:true},(socket,req)=>{
    socket.on('error',()=>socket.terminate())
    const pass=find(req)
    if(!pass)return socket.close(4001,'Over')
    screen.join(socket,pass)
  })
  app.get(PAGE+':kind/:pass/*',async(req:any,reply)=>{
    const pass=find(req)
    const file=pass&&await screen.file(req.params['*'],pass).catch(()=>null)
    if(!file)return reply.code(404).send({error:'Not found'})
    // The page comes from the assistant's computer. It gets no origin here, so it could not use this address for more.
    return reply.type(file.type).header('Content-Security-Policy',"sandbox allow-scripts; frame-ancestors 'none'").header('Access-Control-Allow-Origin','*')
      .header('X-Content-Type-Options','nosniff').header('Referrer-Policy','no-referrer').send(file.body)
  })
  app.addHook('preClose',async()=>screen.close())
}
