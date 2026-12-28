import {loadConfig} from '../src/config.ts'
import {supported} from '../src/pi-install.ts'
import WebSocket from 'ws'
const config=loadConfig()
const base=new URL(process.argv[2] ?? 'http://127.0.0.1:'+config.port)
if (!(base.protocol==='https:' && base.hostname.endsWith('.ts.net')) &&
    !(base.protocol==='http:' && base.hostname==='127.0.0.1')) throw Error('Expected tailnet HTTPS or loopback')
const headers={Authorization:'Bearer '+config.bearerToken}
const health=new URL('/api/v1/health',base)
const denied=await fetch(health,{redirect:'error',signal:AbortSignal.timeout(10000)})
if (denied.status!==401) throw Error('Unpaired client was not rejected')
const response=await fetch(health,{headers,redirect:'error',signal:AbortSignal.timeout(10000)})
if (!response.ok) throw Error('Health failed: '+response.status)
const data=await response.json() as {piVersion:string,status:string}
if (!supported(data.piVersion)||data.status!=='ok')throw Error('Unexpected SDK or status')
console.log('Unauthenticated 401, authenticated 200, Pi',data.piVersion)
const socketUrl=new URL('/ws/v1/sessions/probe?afterSeq=0',base)
socketUrl.protocol=base.protocol==='https:'?'wss:':'ws:'
const socket=new WebSocket(socketUrl,{headers,handshakeTimeout:10000})
await new Promise<void>((resolve,reject)=>{
  socket.on('error',reject)
  socket.on('close',code=>code===4004?resolve():reject(Error('Upgrade probe failed '+code)))
})
console.log('Authenticated WebSocket upgrade and unknown-session handling passed')
