import { buildServer } from '../src/server.ts'
import { schema } from '../src/config.ts'
import { randomBytes } from 'node:crypto'
import { mkdtemp,mkdir,writeFile,rm } from 'node:fs/promises'
import { join } from 'node:path'
import { tmpdir } from 'node:os'

// Test-only isolated configuration. No account files or model calls.
const root=await mkdtemp(join(tmpdir(),'pi-jvm-'))
const config=schema.parse({
  codeRoot:join(root,'code'),agentDir:join(root,'agent'),knowledgeRoot:join(root,'knowledge'),attachmentsRoot:join(root,'attachments'),
  ringBufferSize:16,bearerToken:randomBytes(32).toString('hex')
})
for(const dir of [config.agentDir,config.knowledgeRoot,join(config.codeRoot,'demo')])await mkdir(dir,{recursive:true})
await writeFile(join(config.codeRoot,'demo','test.txt'),'Kotlin → Pi')
const app=await buildServer(config)
const endpoint=await app.listen({host:'127.0.0.1',port:0})
// Private pipe to test runner. Never sent to the Gradle log.
process.stdout.write(JSON.stringify({endpoint,token:config.bearerToken})+'\n')
process.stdin.on('data',()=>{for (const socket of app.websocketServer.clients) socket.terminate()})
process.stdin.on('end',async()=>{await app.close();await rm(root,{recursive:true,force:true})})
process.stdin.resume()
