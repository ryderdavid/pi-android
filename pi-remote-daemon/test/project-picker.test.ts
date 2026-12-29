import { test } from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { mkdir, mkdtemp, readdir, realpath, rm, symlink } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'

test('Mac picker creates only a fresh direct workspace in the displayed root', async t => {
  const root = await mkdtemp(join(tmpdir(), 'pi-picker-'))
  t.after(() => rm(root, {recursive:true, force:true}))
  const config = schema.parse({codeRoot:root, agentDir:root, bearerToken:randomBytes(32).toString('hex')})
  const app = await buildServer(config)
  t.after(async () => { await app.close() })
  const url='/api/v1/workspaces', headers={authorization:'Bearer '+config.bearerToken}
  const create=(name:string,expected=root)=>app.inject({url,method:'POST',headers,payload:{name,expected}})
  assert.equal((await app.inject({url,method:'POST',payload:{name:'No',expected:root}})).statusCode,401)
  assert.equal((await create('No',root+'x')).statusCode,409)
  for(const bad of ['',' ','..','.git','../escape','a/b','a\\b','/tmp','a\0']) assert.equal((await create(bad)).statusCode,400)
  await symlink(tmpdir(),join(root,'alias'))
  assert.equal((await create('alias')).statusCode,409)
  const name='My project', folder={name,path:join(root,name),id:'repo:'+name}
  assert.deepEqual((await create(name)).json(),folder)
  assert.equal((await create(name)).statusCode,409)
  const result=(await app.inject({url,headers})).json()
  assert.equal(result.codeRoot,root)
  const actual=await realpath(folder.path)
  const listed=actual===folder.path?folder:{...folder,aliases:[actual]}
  assert.deepEqual(result.workspaces.filter((w:{id:string})=>w.id.startsWith('repo:')),[listed])
  assert.deepEqual(await readdir(folder.path),[])
})

test('only an explicit choice publishes a nested folder; no traversal, link, stale or root selection',async t=>{
  const tmp=await realpath(await mkdtemp(join(tmpdir(),'picker-nested-')))
  t.after(()=>rm(tmp,{recursive:true,force:true}))
  const root=join(tmp,'Code'), dir='pi-android/app/src'
  await mkdir(join(root,dir,'main'),{recursive:true})
  await mkdir(join(root,dir,'.git'))
  await symlink(tmp,join(root,dir,'link'))
  const config=schema.parse({codeRoot:root,agentDir:join(tmp,'agent'),bearerToken:randomBytes(32).toString('hex')})
  const app=await buildServer(config)
  t.after(()=>app.close())
  const url='/api/v1/control/project-folders',headers={authorization:'Bearer '+config.bearerToken}
  const request=(action:string,path:string,name?:string,expected=root)=>app.inject({url,method:'POST',headers,payload:{action,path,name,expected}})
  assert.equal((await app.inject({url,method:'POST',payload:{action:'list',path:''}})).statusCode,401)
  assert.deepEqual((await request('list',dir)).json().folders,[{name:'main',count:0}])
  for(const path of ['..','/tmp','pi-android//app',dir+'/.git',dir+'/../x',dir+'/link']){
    for(const action of ['list','use','create'])assert.ok([400,403].includes((await request(action,path,action==='create'?'outside':undefined)).statusCode))
  }
  assert.equal((await request('use','')).statusCode,400)
  assert.equal((await request('create',dir,'main')).statusCode,409)
  assert.equal((await request('create',dir,'new','/wrong')).statusCode,409)
  assert.equal((await request('create',dir,'../new')).statusCode,400)
  const path=dir+'/My demo',id='repo:'+path
  assert.deepEqual((await request('create',dir,'My demo')).json(),{root,path,folders:[],writable:true})
  const files=()=>app.inject({url:'/api/v1/workspaces/'+encodeURIComponent(id)+'/files',headers})
  assert.equal((await files()).statusCode,404)
  assert.equal((await request('use',path)).json().id,id)
  assert.equal((await files()).statusCode,200)
  assert.equal((await request('use',path)).json().workspaces.filter((w:any)=>w.id===id).length,1)
  assert.equal((await request('use','pi-android')).json().id,'repo:pi-android')
  await rm(join(root,path),{recursive:true})
  await symlink(tmp,join(root,path))
  assert.equal((await files()).statusCode,403)
  assert.equal((await app.inject({url:'/api/v1/workspaces',headers})).json().workspaces.some((w:any)=>w.id===id),false)
})
