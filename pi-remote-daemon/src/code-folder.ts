import {randomUUID} from 'node:crypto'
import {constants, renameSync, rmSync, writeFileSync} from 'node:fs'
import {access, mkdir, readFile, realpath, stat} from 'node:fs/promises'
import {homedir} from 'node:os'
import {isAbsolute, join, relative, resolve} from 'node:path'
import {z} from 'zod'
import type {Config} from './config.ts'

const path=z.string().min(1).max(4096).refine(s=>isAbsolute(s)&&!s.includes('\0'))
const settings=z.object({folder:path,previous:z.array(path)})
export const codeChange=z.object({folder:path,expected:path,confirmed:z.literal(true)}).strict()
const file=(config:Config)=>join(config.agentDir,'pi-studio-code.json')

export async function checkedFolder(input:string) {
  const folder=await realpath(input)
  const home=await realpath(homedir())
  const volume=folder.match(/^\/Volumes\/[^/]+\//)?.[0]
  if(folder===home||folder==='/'||/^\/Volumes(?:\/[^/]+)?$/.test(folder))throw Error('Too broad')
  if(!folder.startsWith(home+'/')){
    if(!volume||(await stat(volume)).dev===(await stat('/Volumes')).dev)throw Error('Not on a mounted drive')
  }
  if(!(await stat(folder)).isDirectory())throw Error('Not a directory')
  await access(folder,constants.R_OK|constants.X_OK)
  return folder
}

export async function codeFolders(config:Config) {
  const target=file(config)
  const raw=await readFile(target,'utf8').catch(error=>{
    if(error.code!=='ENOENT')throw error
    return null
  })
  let previous:string[]=[]
  if(raw!==null){
    const saved=settings.parse(JSON.parse(raw))
    config.codeRoot=saved.folder
    previous=saved.previous
  }
  return {
    aliases(cwd:string){
      const suffix=relative(config.codeRoot,cwd)
      if(!suffix||suffix==='..'||suffix.startsWith('../'))return []
      return previous.map(root=>join(root,suffix))
    },
    async prepare(folder:string){
      const old=await realpath(config.codeRoot).catch(()=>resolve(config.codeRoot))
      const roots=[...new Set([...previous,resolve(config.codeRoot),old])].filter(root=>root!==folder)
      await mkdir(config.agentDir,{recursive:true,mode:0o700})
      // No await between the final idle/staleness check, atomic rename and live publication.
      return ()=>{
        const temp=target+'.'+randomUUID()
        try {
          writeFileSync(temp,JSON.stringify({folder,previous:roots}),{flag:'wx',mode:0o600})
          renameSync(temp,target)
        } catch(error){rmSync(temp,{force:true});throw error}
        config.codeRoot=folder
        previous=roots
      }
    }
  }
}
