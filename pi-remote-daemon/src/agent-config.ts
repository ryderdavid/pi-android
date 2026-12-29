// The owner's agent: where Rakazo answers, which agent, its session and its private artwork (openspec
// add-agent-chat C11). Separate owner-only files, because the daemon's own configuration is strict and an
// older release must still load it after a rollback.
import { randomUUID } from 'node:crypto'
import { chmodSync, lstatSync, mkdirSync, readFileSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { z } from 'zod'
import type { Config } from './config.ts'

const origin=(check:(u:URL)=>boolean)=>z.string().max(300).refine(v=>{
  try { const u=new URL(v); return u.origin===v&&check(u) } catch { return false }
})
const settings=z.object({
  /** Loopback only: the session travels on this connection. */
  apiUrl:origin(u=>u.protocol==='http:'&&u.hostname==='127.0.0.1'),
  /** What the owner opens in a browser. */
  webUrl:origin(u=>u.protocol==='https:'||u.hostname==='127.0.0.1'),
  spaceId:z.string().min(1).max(200),
  botId:z.string().min(1).max(200),
}).strict()
export type AgentSettings=z.infer<typeof settings>

export const agentDir=(config:Config)=>config.agentFiles??join(config.agentDir,'agent-link')
const settingsFile=(dir:string)=>join(dir,'agent.json')
const sessionFile=(dir:string)=>join(dir,'agent-session.json')
const stateFile=(dir:string)=>join(dir,'agent-state.json')

/** Null when missing. Throws when it is not the owner's alone or cannot be read. */
export function readPrivate(file:string):unknown{
  const text=readPrivateText(file)
  return text===null?null:JSON.parse(text)
}
export function readPrivateText(file:string):string|null{
  let info
  try { info=lstatSync(file) } catch(e:any){ if(e.code==='ENOENT')return null; throw e }
  if(!info.isFile()||info.uid!==process.getuid!()||(info.mode&0o077)||info.size>1024*1024)throw Error('Private user-owned 0600 file required: '+file)
  return readFileSync(file,'utf8')
}
export function writePrivate(file:string,value:unknown){
  mkdirSync(dirname(file),{recursive:true,mode:0o700})
  const temp=file+'.'+randomUUID()
  try { writeFileSync(temp,JSON.stringify(value)+'\n',{flag:'wx',mode:0o600}); chmodSync(temp,0o600); renameSync(temp,file) }
  catch(e){ rmSync(temp,{force:true}); throw e }
}
/** The same for a text that is no JSON. */
export function writePrivateText(file:string,text:string){
  mkdirSync(dirname(file),{recursive:true,mode:0o700})
  const temp=file+'.'+randomUUID()
  try { writeFileSync(temp,text,{flag:'wx',mode:0o600}); renameSync(temp,file) } catch(e){ rmSync(temp,{force:true}); throw e }
}
export function readSettings(dir:string):AgentSettings|null{
  const raw=readPrivate(settingsFile(dir))
  return raw===null?null:settings.parse(raw)
}
export const writeSettings=(dir:string,value:AgentSettings)=>writePrivate(settingsFile(dir),settings.parse(value))
export function readToken(dir:string):string|null{
  const raw=readPrivate(sessionFile(dir))
  return raw===null?null:z.object({token:z.string().min(1).max(4096)}).parse(raw).token
}
export const writeToken=(dir:string,token:string)=>writePrivate(sessionFile(dir),{token})
/** Changes when the setup command stores a new session or another agent. */
export function filesStamp(dir:string){
  return [settingsFile(dir),sessionFile(dir)].map(f=>{ try { const s=statSync(f); return s.mtimeMs+':'+s.ino } catch { return '' } }).join('|')
}

/** What Rakazo does not keep: runs the owner stopped, and the failure already seen (design C6). */
const state=z.object({stopped:z.array(z.object({runId:z.string(),afterSeq:z.number(),at:z.number()})).max(200).catch([]),seenFailure:z.string().nullable().catch(null)})
export type AgentState=z.infer<typeof state>
export function readState(dir:string):AgentState{
  try { return state.parse(readPrivate(stateFile(dir))??{}) } catch { return {stopped:[],seenFailure:null} }
}
export const writeState=(dir:string,value:AgentState)=>writePrivate(stateFile(dir),{...value,stopped:value.stopped.slice(-200)})

/**
 * The character's spritesheet, kept on the Mac (design: private artwork). `artwork.json` says how to cut it:
 * for each pose its frames as [column, row, milliseconds] and whether they repeat; `still` is the frame shown
 * when Android's animations are off.
 */
const frame=z.tuple([z.int().min(0).max(63),z.int().min(0).max(63),z.int().min(20).max(60_000)])
export const POSES=['idle','greet','work','ask','done','sad'] as const
const artwork=z.object({
  sheet:z.string().regex(/^[A-Za-z0-9_-]{1,80}\.(png|webp)$/),
  cell:z.object({width:z.int().min(8).max(1024),height:z.int().min(8).max(1024)}).strict(),
  /** A pose that is missing is shown as idle. */
  poses:z.partialRecord(z.enum(POSES),z.object({frames:z.array(frame).min(1).max(64),loop:z.boolean(),still:z.int().min(0).max(63)}).strict()
    .refine(p=>p.still<p.frames.length)).refine(p=>!!p.idle),
}).strict()
export type Artwork=z.infer<typeof artwork>&{version:string}
export const MAX_SHEET_BYTES=8*1024*1024
export const artworkDir=(dir:string,who?:string)=>join(dir,'agent-artwork',...(who?[who]:[]))
/** A specialist's own, by its name in the roster. */
export const artworkName=z.string().regex(/^[a-z][a-z0-9-]{0,30}$/)
/** Null when there is none or it cannot be used: the phone then shows its neutral icon. */
export function readArtwork(dir:string,from=artworkDir(dir)):(Artwork&{file:string})|null{
  try {
    const parsed=artwork.parse(JSON.parse(readFileSync(join(from,'artwork.json'),'utf8')))
    const file=join(from,parsed.sheet), info=lstatSync(file), rules=statSync(join(from,'artwork.json'))
    if(!info.isFile()||info.size>MAX_SHEET_BYTES)return null
    return {...parsed,file,version:Math.round(info.mtimeMs).toString(36)+info.size.toString(36)+Math.round(rules.mtimeMs).toString(36)}
  } catch { return null }
}
