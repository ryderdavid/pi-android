import { loadConfig } from './config.ts'
import { buildServer } from './server.ts'
const config=loadConfig()
const server=await buildServer(config)
for (const signal of ['SIGTERM','SIGINT']) process.once(signal,()=>void server.close())
await server.listen({host:config.bindHost,port:config.port})
console.info('Pi remote daemon listening on loopback',config.port)
