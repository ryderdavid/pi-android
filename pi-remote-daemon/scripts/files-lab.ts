// A throwaway daemon for attaching files to a message for the assistant (openspec assistant-attachments), with a scripted
// model and a stand-in for pi-computer. For AgentFilesLiveTest and for looking at it on a phone.
//
//   node scripts/files-lab.ts [port]
import { studio } from '../test/studio-harness.ts'

const ends:(()=>unknown)[]=[], port=Number(process.argv[2]??4298)
const PACKAGE=`export default pi => pi.on('session_start', (_e, ctx) => { ctx.ui.setStatus('files','yes'); ctx.ui.setStatus('computer','own computer') })`
const l=await studio({after:f=>ends.push(f)},{assistant:{times:{pauses:[0,50,50],steadyMs:60_000,readyMs:20_000,lockMs:100},extension:PACKAGE},config:{port}} as any)
l.scripts((r:any)=>{
  const said=JSON.stringify(r.messages.findLast((m:any)=>m.role==='user')?.content??'')
  return {text:`Got ${(said.match(/\.pi\/attachments\/|\/attachments\/\d{4}-/g)??[]).length} files.`}
})
console.log(JSON.stringify({base:l.base,token:l.config.bearerToken}))
for(const signal of ['SIGINT','SIGTERM'] as const)process.once(signal,async()=>{ for(const f of ends)await f(); process.exit(0) })
