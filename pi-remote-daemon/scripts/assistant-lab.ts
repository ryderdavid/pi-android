// A throwaway daemon with a real assistant, for trying it on the test phone (openspec run-assistant-on-pi).
// Real model, real computer; its own directory, one empty project, and none of the owner's chats.
//
//   ASSISTANT_DIR=<folder made by pi-studio-extensions/tools/assistant.ts> node scripts/assistant-lab.ts [port]
//
// ASSISTANT_WEB=perplexity lets him search the web, ASSISTANT_COMPUTER=off leaves out his computer.
// It keeps everything between runs, so it can be killed and started again in the middle of the work.
// The token is in <ASSISTANT_DIR>/lab/token. The phone reaches it with `adb reverse tcp:<port> tcp:<port>`.
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, realpathSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'

const at=process.env.ASSISTANT_DIR
if(!at)throw Error('ASSISTANT_DIR is needed')
const root=realpathSync(at), lab=join(root,'lab'), files=join(lab,'files'), port=Number(process.argv[2]??4198)
for(const dir of [files,join(lab,'code/reader'),join(lab,'knowledge'),join(lab,'agent')])mkdirSync(dir,{recursive:true,mode:0o700})
// Only a repository counts as a project.
if(!existsSync(join(lab,'code/reader/.git')))execFileSync('/usr/bin/git',['init','-q',join(lab,'code/reader')])
const token=join(lab,'token')
if(!existsSync(token))writeFileSync(token,randomBytes(32).toString('hex'),{mode:0o600})
writeFileSync(join(files,'assistant.json'),JSON.stringify({agentDir:join(root,'agent'),desk:join(root,'desk'),name:process.env.ASSISTANT_NAME??'Assistant',
  screen:join(root,'current/packages/pi-computer/bin/screen.ts'),needs:process.env.ASSISTANT_COMPUTER==='off'?['approvals']:['computer','approvals']}),{mode:0o600})
const app=await buildServer(schema.parse({port,codeRoot:join(lab,'code'),knowledgeRoot:join(lab,'knowledge'),agentDir:join(lab,'agent'),
  bearerToken:readFileSync(token,'utf8').trim(),agentFiles:files,adoptSessions:false,chatWebSearch:process.env.ASSISTANT_WEB??'off'}))
await app.listen({host:'127.0.0.1',port})
console.log(`listening on ${port}, process ${process.pid}`)
for(const signal of ['SIGINT','SIGTERM'] as const)process.once(signal,()=>void app.close().finally(()=>process.exit(0)))
