// Connects the daemon to the owner's agent in Rakazo (openspec add-agent-chat). Run it on the Mac:
//   node scripts/agent-setup.ts                 sign in and choose the agent, or sign in again
//   node scripts/agent-setup.ts --artwork DIR   install the character: artwork.json and its spritesheet
//   node scripts/agent-setup.ts --remove        forget the agent and its session
// The password is asked for without showing it, used once and stored nowhere.
import { chmodSync, copyFileSync, mkdirSync, rmSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { createInterface } from 'node:readline/promises'
import { Writable } from 'node:stream'
import { loadConfig } from '../src/config.ts'
import { agentDir, artworkDir, readArtwork, readSettings, writeSettings, writeToken } from '../src/agent-config.ts'
import { RakazoClient, RakazoError, rakazoSignIn } from '../src/rakazo.ts'

const dir=agentDir(loadConfig()), args=process.argv.slice(2)

if(args[0]==='--remove'){
  for(const file of ['agent.json','agent-session.json','agent-state.json','agent-artwork'])rmSync(join(dir,file),{recursive:true,force:true})
  console.info('Removed. Also end the "Pi Studio daemon" session in Rakazo under Settings, Security.')
} else if(args[0]==='--artwork'&&args[1]){
  const from=resolve(args[1]), to=artworkDir(dir)
  // Checked in place first, so a bad set never replaces a good one.
  const art=readArtwork(join(from,'..'),from)
  if(!art)throw Error('No usable artwork.json and spritesheet in '+from)
  rmSync(to,{recursive:true,force:true}); mkdirSync(to,{recursive:true,mode:0o700})
  for(const file of ['artwork.json',art.sheet]){ copyFileSync(join(from,file),join(to,file)); chmodSync(join(to,file),0o600) }
  console.info('Installed. The phone downloads it the next time it connects.')
} else if(args.length)throw Error('Unknown arguments')
else {
  let hidden=false
  const screen=new Writable({write(chunk,_e,done){ if(!hidden)process.stdout.write(chunk); done() }})
  const rl=createInterface({input:process.stdin,output:screen,terminal:process.stdin.isTTY})
  const ask=async(question:string,fallback='')=>(await rl.question(question+(fallback?' ['+fallback+']':'')+': ')).trim()||fallback
  try {
    const before=readSettings(dir)
    const apiUrl=await ask('Rakazo API on this Mac',before?.apiUrl??'http://127.0.0.1:3100')
    const webUrl=await ask('Rakazo web address',before?.webUrl)
    const email=await ask('Email')
    process.stdout.write('Password (not shown): '); hidden=true
    const password=await rl.question(''); hidden=false; process.stdout.write('\n')
    const token=await rakazoSignIn(apiUrl,webUrl,email,password)
    const agents=await new RakazoClient({apiUrl,webUrl,spaceId:'',botId:''},token).agents()
    if(!agents.length)throw Error('This account has no agents')
    let agent=agents.find(a=>a.id===before?.botId)??(agents.length===1?agents[0]:undefined)
    if(!agent){
      agents.forEach((a,i)=>console.info(`${i+1}. ${a.name}`))
      agent=agents[Number(await ask('Which one'))-1]
      if(!agent)throw Error('No such agent')
    }
    const target={apiUrl,webUrl,spaceId:agent.spaceId,botId:agent.id}, client=new RakazoClient(target,token)
    await client.thread()
    const version=await client.version()
    writeToken(dir,token); writeSettings(dir,target)
    console.info(`Connected to ${agent.name}. Rakazo ${version.name}${version.tested?'':' (not tested with this build)'}.`)
  } catch(e){
    if(e instanceof RakazoError)console.error(e.status===401?'Wrong email or password.':e.status===403?'Rakazo does not accept that web address.':e.message)
    else console.error((e as Error).message)
    process.exitCode=1
  } finally { rl.close() }
}
