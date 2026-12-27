// Shows the real computer's screen on this Mac: node scripts/screen-try.ts <pi-computer/bin/screen.ts> [take]
import Fastify from 'fastify'
import websocket from '@fastify/websocket'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { AssistantScreen, registerScreen } from '../src/assistant-screen.ts'
const screen=new AssistantScreen(process.argv[2],mkdtempSync(join(tmpdir(),'screen-try-')),3600_000)
const app=Fastify()
await app.register(websocket)
registerScreen(app,screen)
const at=await app.listen({host:'127.0.0.1',port:0})
const lease=process.argv[3]==='take'?await screen.take():undefined
console.log(at+await screen.screen(lease))
process.on('SIGINT',async()=>{ await app.close(); process.exit() })
