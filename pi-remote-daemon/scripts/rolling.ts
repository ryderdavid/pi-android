import { loadConfig } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { PreviousSessions } from '../src/previous-sessions.ts'

const config=loadConfig()
const [pid,port]=process.argv.slice(2).map(Number)
const previous=new PreviousSessions(config,pid,port)
const server=await buildServer(config,previous)
for(const signal of ['SIGTERM','SIGINT'])process.once(signal,()=>void server.close())
await server.listen({host:config.bindHost,port:config.port})
