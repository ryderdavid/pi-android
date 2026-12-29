import { test } from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { mkdtemp, readdir, rm, symlink } from 'node:fs/promises'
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
  assert.deepEqual(result.workspaces.filter((w:{id:string})=>w.id.startsWith('repo:')),[folder])
  assert.deepEqual(await readdir(folder.path),[])
})
