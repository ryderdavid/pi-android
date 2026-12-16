import test from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes,randomUUID } from 'node:crypto'
import { mkdtemp, readdir, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { buildServer } from '../src/server.ts'
import { schema } from '../src/config.ts'

test('invalid requests and unapproved preparation cannot create a project',async t=>{
  const root=await mkdtemp(join(tmpdir(),'pi-handoff-'))
  const config=schema.parse({codeRoot:root,knowledgeRoot:root,watchedProjects:[],bearerToken:randomBytes(32).toString('hex')})
  const app=await buildServer(config)
  t.after(async()=>{await app.close();await rm(root,{recursive:true,force:true})})
  const post=async(path:string,payload:object)=> (await app.inject({
    url:'/api/v1/control/handoff'+path,method:'POST',headers:{authorization:'Bearer '+config.bearerToken},payload
  })).statusCode
  const req={sourceSessionId:'sess_knowledge_'+randomUUID(),targetMode:'new_repo',targetRepo:'example',
    branchOrWorktree:'reader',createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false}
  assert.equal(await post('/preview',{...req,targetRepo:'../escape'}),400)
  assert.equal(await post('/preview',{...req,branchOrWorktree:'-override'}),400)
  assert.equal(await post('/preview',{...req,autoStartGoalLoop:true}),400)
  assert.equal(await post('/preview',req),404)
  assert.equal(await post('',{nonce:randomUUID(),approvePreparation:false,autoStartGoalLoop:false}),400)
  assert.equal(await post('',{nonce:randomUUID(),approvePreparation:true,autoStartGoalLoop:false}),409)
  assert.deepEqual(await readdir(root),[])
})
