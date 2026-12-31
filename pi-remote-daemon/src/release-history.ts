// Only Node built-ins: also called by the release script in a clean checkout.
import {mkdirSync,readFileSync,renameSync,writeFileSync} from 'node:fs'
import {join} from 'node:path'
import {locked} from './lock.ts'

export type Receipt={id:string,project:string,commit:string,at:number,label:string,target:'build'|'phone'|'daemon'|'direct'|'none'|'tests'|`destination:${string}`,
  /** Named destinations are verified observations for this revision, not publish attempts. */
  observation?:'verified'|'unverified'|'rolled-back',reason?:string,expected?:string,follow?:string,
  /** Only on transient observations from the running assistant, never written to the journal. */
  activePackages?:string[],failed?:boolean,changes?:string[],parts?:string[],chat?:string,digest?:string,requires?:string[],noCheck?:boolean}
const path=(dir:string)=>join(dir,'release-history.json')
export function history(dir:string):Receipt[]{
  try {
    const data=JSON.parse(readFileSync(path(dir),'utf8'))
    if(data.v!==1||!Array.isArray(data.events))throw Error('Unknown release history format')
    return data.events
  } catch(e:any){if(e.code==='ENOENT')return [];throw e}
}
export function recordRelease(dir:string,event:Receipt){
  mkdirSync(dir,{recursive:true,mode:0o700})
  const file=path(dir)
  locked(file,()=>{
    const events=history(dir)
    if(events.some(e=>e.project===event.project&&e.target===event.target&&e.id===event.id))return
    events.push(event)
    writeFileSync(file+'.tmp',JSON.stringify({v:1,events}),{mode:0o600})
    renameSync(file+'.tmp',file)
  })
}
