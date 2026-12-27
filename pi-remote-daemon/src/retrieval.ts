import { fastmailConnection } from './fastmail-connection.ts'
import { fastmailItems } from './fastmail.ts'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { StreamableHTTPClientTransport } from '@modelcontextprotocol/sdk/client/streamableHttp.js'
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { readFile, lstat } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'
import { z } from 'zod'
import { fetchKey, keyPlace, NoKey, origin } from './one-password.ts'

const home = homedir()
export const querySchema = z.object({
  source:z.enum(['notes','mail','calendar','web','exa','perplexity','contacts']),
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

/** Why the web cannot be searched. Unlike other failures this may be said aloud: nothing private is in it. */
export class SearchSays extends Error { readonly aloud=true }
export class SearchLimit extends SearchSays {
  constructor(){ super('The web search has reached its limit for now. Try again in a few minutes, or search another way, such as in a browser.') }
}
const perplexityPlace=z.object({...keyPlace,
  /** For tests. Loopback only: the key travels to it. */
  baseUrl:origin(u=>u.protocol==='http:'&&u.hostname==='127.0.0.1').default('https://api.perplexity.ai')}).strict()
let held:{from:string,key:string}|null=null
const tidy=(title:unknown,url:unknown,text:unknown)=>{
  const link=URL.parse(String(url))
  if(!link||link.protocol!=='https:'||link.username||link.password||link.href.length>1024)return []
  return [{title:String(title||link.hostname).slice(0,180),citation:link.href,text:String(text??'').trim().slice(0,1200)}]
}
/** Perplexity's Search API: results of the web, no answer of its own. Only the query leaves the Mac. */
export async function perplexity(query:string,signal?:AbortSignal,file=join(home,'.config/pi-remote-daemon/web-search-key.json')){
  await checkPrivate(file)
  const text=await readFile(file,'utf8'), {baseUrl,...place}=perplexityPlace.parse(JSON.parse(text))
  try { if(held?.from!==text)held={from:text,key:await fetchKey(place)} }
  catch(e){ throw e instanceof NoKey?new SearchSays('The key for the web search could not be read from 1Password. The owner has to look at that; search another way for now, such as in a browser.'):e }
  const late=AbortSignal.timeout(18_000)
  const answer=await fetch(baseUrl+'/search',{method:'POST',redirect:'error',signal:signal?AbortSignal.any([signal,late]):late,
    headers:{authorization:'Bearer '+held!.key,'content-type':'application/json'},body:JSON.stringify({query,max_results:5,max_tokens_per_page:400})})
  if(answer.status===429)throw new SearchLimit()
  if([401,402,403].includes(answer.status)){
    // The key may have been changed in the password manager: the next try reads it again.
    held=null
    const spent=answer.status===402||/insufficient_quota/.test(await answer.text().catch(()=>''))
    throw new SearchSays((spent?'The Perplexity account for the web search has no credit left.':'Perplexity does not accept the key for the web search.')+' The owner has to look at that; search another way for now, such as in a browser.')
  }
  if(!answer.ok)throw Error('Source request failed')
  const {results}=z.object({results:z.array(z.object({title:z.unknown().optional(),url:z.unknown().optional(),snippet:z.unknown().optional()}))}).parse(await answer.json())
  return {source:'perplexity' as const,items:results.slice(0,5).flatMap(r=>tidy(r.title,r.url,r.snippet))}
}
/** Exa and Perplexity count requests over a short time, so the next one often goes through. */
export async function patiently<T>(work:()=>Promise<T>,signal?:AbortSignal,pauses=[1500,4000]):Promise<T>{
  for(const pause of pauses){
    try { return await work() } catch(e){ if(!(e instanceof SearchLimit))throw e }
    await delay(pause,undefined,{signal})
  }
  return work()
}

/** Exa stands in while Perplexity refuses, so that a used-up credit does not end the search. If it fails too, Perplexity's reason counts. */
export async function insteadOf<T>(first:()=>Promise<T>,second:()=>Promise<T>,signal?:AbortSignal):Promise<T>{
  try { return await first() } catch(e){
    if(!(e instanceof SearchSays))throw e
    console.warn('web search: '+e.message.split('.')[0]+'; asking Exa')
    return second().catch(late=>{ throw signal?.aborted?late:e })
  }
}
export const retrieve=(input:Request,signal?:AbortSignal)=>{
  const ask=(source:Request['source'])=>patiently(()=>once({...input,source},signal),signal)
  return input.source==='perplexity'?insteadOf(()=>ask('perplexity'),()=>ask('exa'),signal):ask(input.source)
}
async function once(input:Request, signal?:AbortSignal) {
  const {source,query}=querySchema.parse(input)
  if(source==='perplexity')return perplexity(query,signal)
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
    if(source==='exa'&&result.isError&&/rate limit/i.test(JSON.stringify(result.content)))throw new SearchLimit()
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
