// From an extension of the daemon to the daemon itself (openspec assistant-fixes-himself D1): over the event bus and
// the pipe of the SDK host, so that no port or token is needed. The daemon decides whose calls it takes.
let count=0
/** Longer than any question to the owner waits. */
const PATIENCE=35*60_000
export function studioCall(pi:any){
  return (name:string,args:object,signal?:AbortSignal)=>new Promise<any>((done,fail)=>{
    const requestId='studio_'+process.pid+'_'+(++count)
    const off=pi.events.on('studio:result',(r:any)=>{ if(r?.requestId===requestId){ off(); r.value==null?fail(Error(signal?.aborted?'Stopped.':'The Mac did not answer, so nothing was done.')):done(r.value) } })
    const request={requestId,name,args,signal,timeoutMs:PATIENCE,claimed:false}
    pi.events.emit('studio:call',request)
    if(!request.claimed){ off(); fail(Error('This needs a newer Pi Studio on the Mac.')) }
  })
}
