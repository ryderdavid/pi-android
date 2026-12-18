// Which Chat implementation a Chat session loads (openspec add-packaged-chat-switch).
import { existsSync, readFileSync, statSync } from 'node:fs'
import { isAbsolute, join, resolve } from 'node:path'
import type { Config } from './config.ts'

const refuse=(reason:string)=>Object.assign(new Error('Chat cannot start: '+reason),{statusCode:409,reason})

/** Names of packages in the agent settings that are pi-chat (by their package.json name). */
function installedPiChat(agentDir:string):string[] {
  let settings:any
  try { settings=JSON.parse(readFileSync(join(agentDir,'settings.json'),'utf8')) } catch { return [] }
  const found:string[]=[]
  for(const entry of Array.isArray(settings?.packages)?settings.packages:[]){
    const source=typeof entry==='string'?entry:entry?.source
    if(typeof source!=='string')continue
    if(/^npm:pi-chat(@|$)/.test(source)){found.push(source);continue}
    if(source.startsWith('npm:')||source.startsWith('git:')||/^https?:/.test(source))continue
    const dir=isAbsolute(source)?source:resolve(agentDir,source)
    try { if(JSON.parse(readFileSync(join(dir,'package.json'),'utf8')).name==='pi-chat')found.push(source) } catch { /* not a package */ }
  }
  return found
}

/**
 * The --extension arguments for a Chat session. Throws (409) when the configuration would load
 * Chat twice or names no usable package. Open Chat loads the agent's own packages, so a pi-chat
 * installed there counts; read-only Chat loads only explicit extensions.
 */
export function chatExtensions(config:Config, open:boolean):string[] {
  const here=import.meta.dirname
  const installed=open?installedPiChat(config.agentDir):[]
  if(installed.length) throw refuse('pi-chat is installed in the agent settings ('+installed.join(', ')+') and would load twice')
  if(config.chatImplementation!=='package') return ['--extension',join(here,'knowledge-extension.mjs')]
  const dir=config.chatPackagePath
  if(!dir||!existsSync(join(dir,'package.json'))||!statSync(dir).isDirectory()) throw refuse('chatPackagePath is not a package directory')
  return ['--extension',join(here,'chat-host-extension.mjs'),'--extension',dir]
}
