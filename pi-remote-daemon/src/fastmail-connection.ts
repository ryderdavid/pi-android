import { spawn } from 'node:child_process'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { lstat, readFile } from 'node:fs/promises'
import { StreamableHTTPClientTransport } from '@modelcontextprotocol/sdk/client/streamableHttp.js'

export async function fastmailConnection() {
  const file=join(homedir(),'.config/pi-remote-daemon/fastmail-connect.json')
  const info=await lstat(file).catch(error=>{if(error.code!=='ENOENT')throw error})
  if(!info)return null
  if(!info.isFile()||info.uid!==process.getuid!()||(info.mode&0o077)||info.size>512||
     JSON.parse(await readFile(file,'utf8')).provider!=='fastmail-mcp')throw Error('Invalid Fastmail configuration')
  const credential=await new Promise<string>((resolve,reject)=>{
    const python=join(homedir(),'Code/HomeAgentic/onepassword-mcp/.venv/bin/python')
    const child=spawn(python,['-I',join(import.meta.dirname,'../scripts/fastmail-connect.py')],
      {stdio:['ignore','ignore','ignore','pipe'],timeout:12000})
    const fail=()=>reject(Error('Fastmail credential unavailable'))
    child.on('error',fail)
    const channel=child.stdio[3]!
    let token=''
    channel.on('error',fail)
    channel.on('data',(chunk:Buffer)=>{token+=chunk.toString('ascii')})
    child.on('close',code=>{if(code!==0||!token||token.length>8192)fail();else resolve(token)})
  })
  return new StreamableHTTPClientTransport(new URL('https://api.fastmail.com/mcp'),{
    requestInit:{redirect:'error',headers:{Authorization:'Bearer '+credential}}
  })
}
