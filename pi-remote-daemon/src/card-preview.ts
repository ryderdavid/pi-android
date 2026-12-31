import {spawn, type ChildProcessWithoutNullStreams} from 'node:child_process'
import {isAbsolute} from 'node:path'
import {drawn, type Asked, type Drawn} from './element-draw.ts'

// No listening socket, no shell and no inherited daemon credentials. Serial calls:
// Paparazzi owns a single Layoutlib session. A broken pipe invalidates that session.
export class CardPreview {
  private child?:ChildProcessWithoutNullStreams
  private idle?:NodeJS.Timeout
  private pending?: (result:Drawn|null)=>void
  private tail=Promise.resolve()
  private count=0
  private closed=false
  private readonly command:string[]
  private readonly idleMs:number

  constructor(command:string[],idleMs=300_000){this.command=command;this.idleMs=idleMs}

  static configured(){
    const args=process.env.PI_CARD_PREVIEW_ARGS
    if(!args||!isAbsolute(args))return
    const java=process.env.PI_CARD_JAVA_HOME??'/Applications/Android Studio.app/Contents/jbr/Contents/Home'
    return new CardPreview([java+'/bin/java','-Xmx768m','-Djava.awt.headless=true','@'+args])
  }

  private discard(){
    clearTimeout(this.idle)
    const child=this.child
    this.child=undefined
    child?.kill('SIGKILL')
    this.pending?.(null)
  }

  close(){this.closed=true;this.discard()}

  private start(){
    const {HOME,TMPDIR,PATH}=process.env
    const child=spawn(this.command[0],this.command.slice(1),{env:{HOME,TMPDIR,PATH,LANG:'en_US.UTF-8'}})
    this.child=child
    const fail=()=>{if(this.child===child)this.discard()}
    child.once('error',fail).once('close',fail)
    child.stdin.on('error',fail)
    child.stderr.resume()
    let buffer=''
    child.stdout.setEncoding('utf8').on('data',(chunk:string)=>{
      if(this.child!==child)return
      buffer+=chunk
      if(buffer.length>6_000_000)return fail()
      let pos:number
      while((pos=buffer.indexOf('\n'))!==-1){
        const line=buffer.slice(0,pos)
        buffer=buffer.slice(pos+1)
        if(!line.startsWith('PI_CARD:'))continue
        try {
          const reply=drawn.safeParse(JSON.parse(line.slice(8)))
          if(!reply.success||!this.pending)return fail()
          this.pending(reply.data)
        }catch{return fail()}
      }
    })
    return child
  }

  draw(request:Asked,signal:AbortSignal):Promise<Drawn|null>{
    if(this.closed||this.count>=8||signal.aborted)return Promise.resolve(null)
    this.count++
    // Leave time in the existing draw deadline for the phone if the JVM fails.
    const until=Date.now()+25_000
    const result=this.tail.then(()=>{
      if(this.closed||signal.aborted||Date.now()>=until)return null
      clearTimeout(this.idle)
      const child=this.child??this.start()
      return new Promise<Drawn|null>(done=>{
        const abort=()=>this.discard()
        const timer=setTimeout(abort,until-Date.now())
        signal.addEventListener('abort',abort,{once:true})
        this.pending=value=>{
          this.pending=undefined
          clearTimeout(timer)
          signal.removeEventListener('abort',abort)
          if(this.child===child)this.idle=setTimeout(()=>this.discard(),this.idleMs).unref()
          done(value)
        }
        child.stdin.write(JSON.stringify(request)+'\n')
      })
    }).catch(()=>{this.discard();return null})
    this.tail=result.then(()=>{this.count--})
    return result
  }
}
