import { inspectProject } from '../src/project.ts'
import { realpath } from 'node:fs/promises'
import test from 'node:test'
import assert from 'node:assert/strict'
import { appendFile, mkdir, mkdtemp, readFile, rm, symlink, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { tmpdir } from 'node:os'
import { randomBytes } from 'node:crypto'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { Heartbeat } from '../src/heartbeat.ts'

test('boot scan, authenticated feed, idempotent publish and durable card state',async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-heartbeat-'))
  const knowledgeRoot=join(root,'knowledge')
  const config=schema.parse({codeRoot:root,knowledgeRoot,bearerToken:randomBytes(32).toString('hex')})
  const path=join(root,'pi-android/openspec/changes/review')
  await mkdir(path,{recursive:true})
  await writeFile(join(path,'proposal.md'),'## Why\nTesting this change.')
  const app=await buildServer(config)
  t.after(async()=>{await app.close();await rm(root,{recursive:true,force:true})})
  const url='/api/v1/control/heartbeat'
  const headers={authorization:'Bearer '+config.bearerToken}
  assert.equal((await app.inject({url})).statusCode,401)
  const list=async()=>(await app.inject({url,headers})).json()
  const feed=new Heartbeat(config)
  await Promise.all([feed.scan(),feed.scan()])
  assert.equal((await list()).unread,1)
  const [card]=(await list()).cards
  assert.equal(card.summary,'Testing this change.')
  const change=(status:string)=>app.inject({method:'POST',url:url+'/'+card.id,headers,payload:{status}})
  const opened=(await change('opened')).json()
  assert.match(opened.seed,/review\/proposal.md/)
  assert.equal((await list()).unread,0)
  await feed.scan()
  assert.equal((await new Heartbeat(config).list())[0].status,'opened')
  assert.equal((await change('hidden')).statusCode,400)
  assert.equal((await change('dismissed')).statusCode,200)
  assert.equal((await list()).cards.length,0)
  await symlink(join(path,'proposal.md'),join(knowledgeRoot,'untrusted.md'))
  await appendFile(feed.file,'invalid\n'+JSON.stringify({...card,seedContextPath:'untrusted.md'})+'\n')
  assert.equal((await change('opened')).statusCode,403)
  assert.ok(!(await readFile(feed.file,'utf8')).includes(config.bearerToken))
  assert.equal((await app.inject({url:'/api/v1/control/search',method:'POST',headers,
    payload:{source:'notes',query:'x',tool:'delete_note'}})).statusCode,400)
})

test('a plain workspace reports its own proposal and no inherited revision',async t=>{
  const root=await realpath(await mkdtemp(join(tmpdir(),'studio-plain-')))
  t.after(()=>rm(root,{recursive:true,force:true}))
  const cwd=join(root,'reader')
  const dir=join(cwd,'openspec/changes/add-search')
  await mkdir(dir,{recursive:true})
  await writeFile(join(dir,'proposal.md'),'# Search\nSupport offline queries.')
  const config=schema.parse({codeRoot:root,bearerToken:randomBytes(32).toString('hex')})
  const result=await inspectProject(config,cwd)
  assert.equal(result.git,null)
  assert.equal(result.proposals?.[0]?.summary,'Support offline queries.')
  assert.equal(result.work,null)
})
