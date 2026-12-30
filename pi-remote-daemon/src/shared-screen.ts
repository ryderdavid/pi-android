import { mkdirSync } from 'node:fs'
import { join } from 'node:path'
import type { DatabaseSync } from 'node:sqlite'
import { createRequire } from 'node:module'

export const SCREEN_TOOLS=['browser_navigate','browser_snapshot','browser_act','computer_observe','computer_act']

// The SDK runs the captain and each specialist in different processes. A SQLite writer
// lock spans the entire sequence of observations and actions, and dies with its process.
// Never queue an action behind a different agent: its refs or coordinates may be stale.
export function registerSharedScreen(pi:any,root:string|undefined){
  let claim:DatabaseSync|undefined
  const release=()=>{ claim?.close(); claim=undefined }
  pi.on('agent_end',release)
  pi.on('session_shutdown',release)
  pi.on('tool_call',({toolName}: {toolName:string})=>{
    if(claim||(!SCREEN_TOOLS.includes(toolName)&&toolName!=='ask_for_help'))return
    let db:DatabaseSync|undefined
    try {
      if(!root)throw Error('missing screen directory')
      const dir=join(root,'assistant')
      mkdirSync(dir,{recursive:true,mode:0o700})
      // Load only for a screen turn, not in ordinary coding chats.
      const sqlite:typeof import('node:sqlite')=createRequire(import.meta.url)('node:sqlite')
      db=new sqlite.DatabaseSync(join(dir,'screen-turn.sqlite'))
      db.exec('BEGIN IMMEDIATE')
      claim=db
    } catch {
      db?.close()
      return {block:true,reason:'The shared screen is busy or unavailable. Do not retry actions. Work without it or try a fresh observation in a later turn.'}
    }
  })
  pi.on('session_start',(_event:unknown,ctx:any)=>{ if(root)ctx.ui.setStatus('screen-guard','shared screen') })
}
