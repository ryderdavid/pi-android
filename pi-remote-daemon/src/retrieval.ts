import { fastmailConnection } from './fastmail-connection.ts'
import { fastmailItems } from './fastmail.ts'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { StreamableHTTPClientTransport } from '@modelcontextprotocol/sdk/client/streamableHttp.js'
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { readFile, lstat } from 'node:fs/promises'
import { z } from 'zod'

const home = homedir()
export const querySchema = z.object({
  source:z.enum(['notes','mail','calendar','web','exa','contacts']),
  query:z.string().trim().min(1).max(256)
}).strict()
type Request = z.infer<typeof querySchema>

async function profile(source:Request['source']) {
  if(source==='notes') {
    const file=join(home,'.config/obsidian-tailnet/discovery.json')
    const settings=JSON.parse(await readFile(file,'utf8'))
    const [server,vault]=settings.local_mcp.args
    if(vault!==settings.canonical_vault || !server.endsWith('/@bitbonsai/mcpvault/dist/server.js'))
      throw Error('Unverified vault profile')
    return {command:process.execPath,args:[server,vault]}
  }
  if(source==='web') {
    // Opt-in trusted, local MCP server. Credentials are never supplied by the handset.
    const file=join(home,'.config/pi-remote-daemon/web-search.json')
    await checkPrivate(file)
    return z.object({command:z.string().startsWith('/'),args:z.array(z.string())})
      .strict().parse(JSON.parse(await readFile(file,'utf8')))
  }
  return null
}

async function checkPrivate(file:string) {
  const info=await lstat(file)
  if(!info.isFile() || info.uid!==process.getuid!() || (info.mode&0o077)!==0)
    throw Error('Private owner configuration required')
}

export async function retrieve(input:Request, signal?:AbortSignal) {
  const {source,query}=querySchema.parse(input)
  const params=await profile(source)
  const client=new Client({name:'pi-studio-reader',version:'1.0.0'})
  const hosted=(source==='mail'||source==='calendar'||source==='contacts')?await fastmailConnection():null
  const transport=hosted??(params?new StdioClientTransport({...params,stderr:'ignore',maxBufferSize:2*1024*1024}):
    new StreamableHTTPClientTransport(new URL(source==='exa'?'https://mcp.exa.ai/mcp?tools=web_search_exa':'http://127.0.0.1:8091/mcp'),{requestInit:{redirect:'error'}}))
  const options={timeout:18000,signal}
  try {
    await client.connect(transport,options)
    const tools=await client.listTools(undefined,options)
    const name={notes:'search_notes',mail:hosted?'search_email':'search_emails',calendar:hosted?'search_events':'list_calendar_events',web:'web_search',exa:'web_search_exa',contacts:'search_contacts'}[source]
    if(!tools.tools.some(tool=>tool.name===name)) throw Error('Source unavailable')
    const now=new Date()
    const args=source==='contacts'?{query,limit:8}:hosted ? (source==='calendar'?{after:'now',before:'7 days from now',limit:12}:{query:query+' -in:drafts',limit:5}) : source==='calendar'
      ? {startDate:now.toISOString(),endDate:new Date(+now+7*86400000).toISOString(),limit:12}
      : source==='exa'?{query,numResults:5}: source==='mail'?{query,limit:5,excludeDrafts:true}:{query,limit:5}
    const result=await client.callTool({name,arguments:args},undefined,options)
    if(result.isError || !Array.isArray(result.content))throw Error('Source request failed')
    if(hosted&&(source==='mail'||source==='calendar')){
      const content=z.record(z.string(),z.unknown()).parse(result.structuredContent)[source==='mail'?'results':'items']
      if(!Array.isArray(content))throw Error('Malformed Fastmail response')
      return {source,items:fastmailItems(source,JSON.stringify(content))}
    }
    const body=result.content.filter(c=>c.type==='text').map(c=>c.text).join('\n')
    if(source==='contacts'){
      // Read-only lookup for surface pickers (D11): names and addresses only.
      let rows:unknown
      try { rows=JSON.parse(body) } catch { rows=undefined }
      const list=Array.isArray(rows)?rows:Array.isArray((rows as any)?.items)?(rows as any).items:[]
      const items:{title:string,text:string,citation:string}[]=list.slice(0,8).map((c:any)=>({
        title:String(c?.name??c?.fullName??c?.email??'Contact').slice(0,180),
        text:String(c?.email??c?.emails?.[0]?.value??c?.emails?.[0]??'').slice(0,320),
        citation:String(c?.id??c?.email??'').slice(0,256),
      }))
      return {source,items}
    }
    if(source==='mail'||source==='calendar')return {source,items:fastmailItems(source,body)}
    if(source==='exa'){
      const items=[]
      for(const entry of body.split(/^Title: /m).slice(1,6)){
        const [title,url,...lines]=entry.split('\n')
        if(!url?.startsWith('URL: https://'))continue
        const link=URL.parse(url.slice(5).trim())
        if(!link||link.username||link.password)continue
        items.push({title:title.slice(0,180),citation:link.href.slice(0,1024),
          text:lines.filter(line=>!line.startsWith('Author:')&&line!=='Highlights:').join('\n').trim().slice(0,1200)})
      }
      if(body&&!items.length)throw Error('No cited results')
      return {source,items}
    }
    if(source==='notes') {
      let rows
      try { rows=JSON.parse(body) } catch { rows=undefined }
      if(Array.isArray(rows))return {source,items:rows.slice(0,5).map(row=>({
        title:String(row.t||row.p||'Note').slice(0,180),
        text:String(row.ex||'').slice(0,600),citation:String(row.p||'').slice(0,512)
      }))}
    }
    return {source,items:body?[{title:name,text:body.slice(0,6500),citation:source}]:[]}
  } finally {
    if(transport instanceof StreamableHTTPClientTransport)await transport.terminateSession().catch(()=>{})
    await client.close().catch(()=>{})
  }
}
