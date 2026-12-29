import { constants } from 'node:fs'
import { access, appendFile, mkdir, readFile, readdir, realpath, stat } from 'node:fs/promises'
import { join } from 'node:path'
import { z } from 'zod'
import type { Config } from './config.ts'

const reject=(statusCode:number)=>Object.assign(new Error('Folder unavailable'),{statusCode})
const visible=(s:string)=>!!s && !s.startsWith('.') && !/[\/\\\x00-\x1f\x7f]/.test(s)
const component=z.string().min(1).max(255).refine(visible)
const relativeFolder=z.string().max(4096).refine(p=>p===''||p.split('/').every(visible))
const expected=z.string().min(1).max(4096)
const name=component.refine(s=>s===s.trim()&&!s.includes(':')&&Buffer.byteLength(s)<=255)
export const createAtRoot=z.object({expected,name}).strict()
export const folderRequest=z.discriminatedUnion('action',[
  z.object({action:z.literal('list'),expected:expected.optional(),path:relativeFolder}).strict(),
  z.object({action:z.literal('create'),expected,path:relativeFolder,name}).strict(),
  z.object({action:z.literal('use'),expected,path:relativeFolder}).strict()
])

// Resolve the configured root (often ~/Code is a link) but never follow a link inside it.
// Also re-check saved paths: a formerly selected directory may have been replaced.
export async function projectDirectory(root:string,path:string){
  const base=await realpath(root)
  const target=join(base,relativeFolder.parse(path))
  const resolved=await realpath(target)
  if(resolved.normalize()!==target.normalize())throw reject(403)
  if(!(await stat(resolved)).isDirectory())throw reject(404)
  return resolved
}

export async function createChild(config:Config,root:string,parent:string,child:string){
  const path=parent?parent+'/'+child:child
  relativeFolder.parse(path)
  const dir=await projectDirectory(root,parent)
  if(config.codeRoot!==root)throw reject(409)
  try { await mkdir(join(dir,child),{mode:0o700}) }
  catch(e){ throw reject((e as NodeJS.ErrnoException).code==='EEXIST'?409:400) }
  return path
}

export async function folderLevel(root:string,path:string){
  const dir=await projectDirectory(root,path)
  const children=(await readdir(dir,{withFileTypes:true})).filter(d=>d.isDirectory()&&visible(d.name))
  const folders:{name:string,count:number|null}[]=[]
  // One level only. Bound concurrent reads even when the parent is a large source tree.
  for(let i=0;i<children.length;i+=8){
    folders.push(...await Promise.all(children.slice(i,i+8).map(async ({name})=>{
      const count=await readdir(join(dir,name),{withFileTypes:true})
        .then(items=>items.filter(d=>d.isDirectory()&&visible(d.name)).length,()=>null)
      return {name,count}
    })))
  }
  const writable=await access(dir,constants.W_OK|constants.X_OK).then(()=>true,()=>false)
  return {root,path,folders,writable}
}

// Absolute paths are never read back as destinations. Scope each relative selection to
// the displayed Code root; multiple daemon generations can safely append during rollout.
const index=(config:Config)=>join(config.agentDir,'pi-studio-project-folders.jsonl')
async function selected(config:Config,root:string){
  const data=await readFile(index(config),'utf8').catch(e=>{if(e.code==='ENOENT')return '';throw e})
  const paths=new Set<string>()
  for(const line of data.split('\n')){
    if(!line)continue
    try {
      const item=JSON.parse(line)
      if(item.root===root&&relativeFolder.safeParse(item.path).success&&item.path.includes('/'))paths.add(item.path)
    } catch { /* Ignore a partial record, not the other selections. */ }
  }
  return paths
}

export async function useFolder(config:Config,root:string,path:string){
  if(!path)throw reject(400)
  const dir=await projectDirectory(root,path)
  await access(dir,constants.R_OK|constants.W_OK|constants.X_OK).catch(()=>{throw reject(403)})
  if(path.includes('/')&&!(await selected(config,root)).has(path)){
    await mkdir(config.agentDir,{recursive:true,mode:0o700})
    if(config.codeRoot!==root)throw reject(409)
    await appendFile(index(config),JSON.stringify({root,path})+'\n',{mode:0o600})
  }
  return 'repo:'+path
}

export async function selectedDirectory(config:Config,path:string){
  const root=config.codeRoot
  if(!(await selected(config,root)).has(path))throw reject(404)
  return projectDirectory(root,path)
}

export async function nestedProjects(config:Config){
  const root=config.codeRoot
  const paths=await selected(config,root)
  const projects:{name:string,path:string}[]=[]
  for(const name of paths){
    const path=await projectDirectory(root,name).catch(()=>null)
    if(path)projects.push({name,path})
  }
  return projects
}
