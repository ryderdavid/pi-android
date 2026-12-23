// Moves chats from the old flat folders into Pi's standard project folders, and back
// (openspec standard-session-storage D4 to D6).
//
// The daemon does this because only it knows which chats are live. The SDK reopens a chat's path for every
// entry it writes, so moving a chat that a process holds would leave a second file without a header.
// Every run works from what is on disk, so an interrupted run is finished by running it again. The manifest
// is only needed to undo.
import {constants, linkSync, renameSync, rmSync, statSync, unlinkSync, utimesSync} from 'node:fs'
import {appendFile, copyFile, mkdir, open, readdir, readFile, realpath, stat, writeFile} from 'node:fs/promises'
import {randomUUID} from 'node:crypto'
import {basename, dirname, join, relative} from 'node:path'
import {defaultSessionDir, legacyScratchDir} from './session.ts'

/** A chat written to this recently may still be in use by a program the daemon cannot see. */
export const QUIET_MS=10*60000

export type StorageSkip={file:string,reason:'live'|'recent'|'taken'|'unreadable'|'unknown_folder'}
export type StorageReport={moves:{from:string,to:string}[],parents:string[],skipped:StorageSkip[],backup:string|null}
export type StorageHost={
  agentDir:string
  /** The folder a chat recorded under [cwd] belongs to now. [scratch]: the file is in the old Scratch folder. Null: not known. */
  projectFolder(cwd:string,scratch:boolean):Promise<string|null>
  /** The SDK's name for a project's session folder. */
  folderName(cwd:string):Promise<string>
  /** The chat files open in any daemon, or null while that cannot be told. */
  liveFiles():Promise<Set<string>|null>
  /** False while a session on this daemon is opening a chat. Read synchronously, right before each move. */
  settled(file:string):boolean
  quietMs?:number
}

const roots=(agentDir:string)=>[defaultSessionDir(agentDir),legacyScratchDir(agentDir)]
const isFile=(file:string)=>!!statSync(file,{throwIfNoEntry:false})?.isFile()

/** The header line of a chat and its length in bytes, or null when the file is not a chat. */
export async function readHeader(file:string):Promise<{header:any,bytes:number}|null> {
  const handle=await open(file,constants.O_RDONLY).catch(()=>null)
  if(!handle)return null
  try {
    let head=Buffer.alloc(0)
    while(head.length<1024*1024){
      const chunk=Buffer.alloc(16384)
      const {bytesRead}=await handle.read(chunk,0,chunk.length,head.length)
      if(!bytesRead)break
      head=Buffer.concat([head,chunk.subarray(0,bytesRead)])
      const end=head.indexOf(10)
      if(end<0)continue
      const header=JSON.parse(head.subarray(0,end).toString('utf8'))
      return header?.type==='session'&&typeof header.id==='string'&&typeof header.cwd==='string'?{header,bytes:end}:null
    }
  } catch {} finally { await handle.close() }
  return null
}

/** Every chat file: directly in the storage roots, and one folder down, which is as deep as Pi looks. */
async function chatFiles(agentDir:string) {
  const flat:string[]=[], nested:string[]=[]
  for(const root of roots(agentDir))for(const e of await readdir(root,{withFileTypes:true}).catch(()=>[])){
    const at=join(root,e.name)
    if(e.isFile()&&e.name.endsWith('.jsonl'))flat.push(at)
    else if(e.isDirectory())for(const n of await readdir(at).catch(()=>[]))if(n.endsWith('.jsonl'))nested.push(join(at,n))
  }
  return {flat,nested}
}

/** Where a chat named by an older path is now. The path itself while it exists, or when nothing better is known. */
export async function locateChat(agentDir:string,file:string):Promise<string> {
  if(isFile(file)||!file.endsWith('.jsonl'))return file
  const all=roots(agentDir)
  const real=await Promise.all(all.map(r=>realpath(r).catch(()=>r)))
  if(![...all,...real].some(root=>!relative(root,file).startsWith('..')))return file
  const {flat,nested}=await chatFiles(agentDir)
  return [...nested,...flat].find(f=>basename(f)===basename(file))??file
}

async function blocked(host:StorageHost,file:string,live:Set<string>|null):Promise<'live'|'recent'|null> {
  if(!live||live.has(file)||live.has(await realpath(file).catch(()=>file)))return 'live'
  return Date.now()-(await stat(file)).mtimeMs<(host.quietMs??QUIET_MS)?'recent':null
}

type Move={from:string,to:string}
async function plan(host:StorageHost,live:Set<string>|null) {
  const moves:Move[]=[], skipped:StorageSkip[]=[]
  for(const from of (await chatFiles(host.agentDir)).flat){
    const head=await readHeader(from)
    if(!head){skipped.push({file:from,reason:'unreadable'});continue}
    const folder=await host.projectFolder(head.header.cwd,dirname(from)===legacyScratchDir(host.agentDir))
    if(!folder){skipped.push({file:from,reason:'unknown_folder'});continue}
    const to=join(defaultSessionDir(host.agentDir),await host.folderName(folder),basename(from))
    const why=await blocked(host,from,live)
    if(why)skipped.push({file:from,reason:why})
    else if(isFile(to)&&statSync(to).ino!==statSync(from).ino)skipped.push({file:from,reason:'taken'})
    else moves.push({from,to})
  }
  return {moves,skipped}
}

class Backup {
  readonly dir:string
  private readonly agentDir:string
  constructor(agentDir:string){
    this.agentDir=agentDir
    this.dir=join(agentDir,'session-storage-backup',new Date().toISOString().replace(/[:.]/g,'-')+'_'+randomUUID().slice(0,8))
  }
  /** Copies [file] once per run. On APFS this is a clone and takes no space. */
  async keep(file:string){
    const to=join(this.dir,relative(this.agentDir,file))
    if(isFile(to))return
    await mkdir(dirname(to),{recursive:true,mode:0o700})
    await copyFile(file,to,constants.COPYFILE_EXCL|constants.COPYFILE_FICLONE)
    const s=await stat(file)
    utimesSync(to,s.atimeMs/1000,s.mtimeMs/1000)
  }
  async note(entry:object){
    await mkdir(this.dir,{recursive:true,mode:0o700})
    await appendFile(join(this.dir,'manifest.jsonl'),JSON.stringify(entry)+'\n',{mode:0o600})
  }
}

/** Moves one file without ever replacing another: the link fails if the name is taken. No await, so nothing in this daemon runs in between. */
function moveNow({from,to}:Move) {
  try { linkSync(from,to) } catch(error:any) {
    // Left by a run that stopped between the two steps: the same file under both names.
    if(error.code!=='EEXIST'||statSync(to).ino!==statSync(from).ino)throw error
  }
  unlinkSync(from)
}

async function moveAll(host:StorageHost,moves:Move[],skipped:StorageSkip[],backup:Backup) {
  const done:Move[]=[]
  for(const move of moves){
    await mkdir(dirname(move.to),{recursive:true,mode:0o700})
    await backup.keep(move.from)
    await backup.note(move)
    const size=statSync(move.from).size
    const why=await blocked(host,move.from,await host.liveFiles())
    if(why||!host.settled(move.from)||statSync(move.from).size!==size){skipped.push({file:move.from,reason:why??'live'});continue}
    try { moveNow(move); done.push(move) } catch(error:any) {
      if(error.code!=='EEXIST')throw error
      skipped.push({file:move.from,reason:'taken'})
    }
  }
  return done
}

/** Chats whose recorded parent has moved, with where it is now. [moved] adds moves that are only planned. */
async function staleParents(agentDir:string,moved:Move[]) {
  const {flat,nested}=await chatFiles(agentDir)
  const now=new Map([...flat,...nested].map(f=>[basename(f),f]))
  const planned=new Map(moved.map(m=>[m.from,m.to]))
  const out:{file:string,parent:string}[]=[]
  for(const file of [...flat,...nested]){
    const parent=(await readHeader(file))?.header.parentSession
    if(typeof parent!=='string')continue
    const to=planned.get(parent)??(isFile(parent)?undefined:now.get(basename(parent)))
    if(to&&to!==parent)out.push({file,parent:to})
  }
  return out
}

/** Points chats at their moved parent. Only the header line changes. */
async function fixParents(host:StorageHost,skipped:StorageSkip[],backup:Backup) {
  const done:string[]=[]
  for(const {file,parent} of await staleParents(host.agentDir,[])){
    const why=await blocked(host,file,await host.liveFiles())
    if(why){ if(!skipped.some(s=>s.file===file))skipped.push({file,reason:why}); continue }
    await backup.keep(file)
    const head=await readHeader(file)
    if(!head)continue
    const before=statSync(file), body=await readFile(file)
    const temp=file+'.'+randomUUID()+'.tmp'
    try {
      await writeFile(temp,Buffer.concat([Buffer.from(JSON.stringify({...head.header,parentSession:parent})),body.subarray(head.bytes)]),
        {flag:'wx',mode:before.mode&0o777,flush:true})
      utimesSync(temp,before.atimeMs/1000,before.mtimeMs/1000)
      const now=statSync(file)
      if(!host.settled(file)||now.size!==before.size||now.mtimeMs!==before.mtimeMs){skipped.push({file,reason:'live'});continue}
      renameSync(temp,file)
      done.push(file)
    } finally { rmSync(temp,{force:true}) }
  }
  return done
}

export async function previewStorage(host:StorageHost):Promise<StorageReport> {
  const {moves,skipped}=await plan(host,await host.liveFiles())
  return {moves,skipped,parents:(await staleParents(host.agentDir,moves)).map(p=>p.file),backup:null}
}

const unknownLive=()=>Object.assign(Error('An earlier daemon does not report its live chats'),{statusCode:409})

export async function applyStorage(host:StorageHost):Promise<StorageReport> {
  const live=await host.liveFiles()
  if(!live)throw unknownLive()
  const {moves,skipped}=await plan(host,live)
  const backup=new Backup(host.agentDir)
  const done=await moveAll(host,moves,skipped,backup)
  const parents=await fixParents(host,skipped,backup)
  return {moves:done,skipped,parents,backup:done.length||parents.length?backup.dir:null}
}

/** Returns moved chats to their old folders, with anything added since. Chats created in standard folders stay there. */
export async function undoStorage(host:StorageHost):Promise<StorageReport> {
  const live=await host.liveFiles()
  if(!live)throw unknownLive()
  const base=join(host.agentDir,'session-storage-backup')
  const back=new Map<string,Move>(), skipped:StorageSkip[]=[]
  for(const run of (await readdir(base).catch(()=>[])).sort()){
    const text=await readFile(join(base,run,'manifest.jsonl'),'utf8').catch(()=>'')
    for(const line of text.split('\n').filter(Boolean)){
      const m=JSON.parse(line)
      if(!m.undo&&isFile(m.to))back.set(m.to,{from:m.to,to:m.from})
    }
  }
  const moves:Move[]=[]
  for(const move of back.values()){
    const why=await blocked(host,move.from,live)
    if(why)skipped.push({file:move.from,reason:why})
    else if(isFile(move.to)&&statSync(move.to).ino!==statSync(move.from).ino)skipped.push({file:move.from,reason:'taken'})
    else moves.push(move)
  }
  const backup=new Backup(host.agentDir)
  const note=backup.note.bind(backup)
  backup.note=entry=>note({...entry,undo:true})
  const done=await moveAll(host,moves,skipped,backup)
  const parents=await fixParents(host,skipped,backup)
  return {moves:done,skipped,parents,backup:done.length||parents.length?backup.dir:null}
}
