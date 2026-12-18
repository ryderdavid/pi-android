import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { randomBytes } from 'node:crypto'
import { schema } from '../src/config.ts'
import { Heartbeat } from '../src/heartbeat.ts'

test('external watchers require explicit opt-in and do not accept URLs or command flags',()=>{
  const defaults=schema.parse({bearerToken:randomBytes(32).toString('hex')})
  assert.deepEqual(defaults.briefings,{pullRequests:[],calendar:false,mailQueries:[],research:[]})
  for(const repo of ['--help','owner/../other','https://github.com/example/project']){
    assert.throws(()=>schema.parse({...defaults,briefings:{pullRequests:[repo]}}))
  }
})

test('live GitHub PR cards contain source citations and repeated polls deduplicate',
  {skip:process.env.STUDIO_LIVE_GITHUB!=='1'},async t=>{
  const root=await mkdtemp(join(tmpdir(),'studio-watch-'))
  t.after(()=>rm(root,{recursive:true,force:true}))
  const feed=new Heartbeat(schema.parse({knowledgeRoot:root,watchedProjects:[],bearerToken:randomBytes(32).toString('hex'),
    briefings:{pullRequests:['heikeyangle-code/pi-android']}}))
  await feed.scanSources()
  assert.deepEqual(feed.unavailable,[])
  const first=await feed.list()
  assert.ok(first.length>0)
  await feed.scanSources()
  assert.deepEqual(await feed.list(),first)
  assert.match((await feed.change(first[0].id,'opened')).seed!,/https:\/\/github.com\/heikeyangle-code\/pi-android\/pull\/\d+/)
})
test('explicit web search has HTTPS citations and never passes caller-selected MCP tools',
  {skip:process.env.STUDIO_LIVE_EXA!=='1'},async()=>{
  const {retrieve,querySchema}=await import('../src/retrieval.ts')
  const input={source:'exa' as const,query:'Android Developers Jetpack Compose adaptive layouts guide'}
  assert.throws(()=>querySchema.parse({...input,tool:'web_fetch_exa'}))
  const {items}=await retrieve(input)
  assert.ok(items.length>0&&items.length<=5)
  assert.ok(items.some(item=>item.citation.startsWith('https://developer.android.com/')))
  assert.ok(items.every(item=>item.title&&item.citation.startsWith('https://')))
})
