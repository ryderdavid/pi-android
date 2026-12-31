// Research, the place to look things up (openspec add-research-tab). It works in what was Scratch: same folder, same chats.
import {readFileSync} from 'node:fs'
import {stat} from 'node:fs/promises'
import {basename,isAbsolute,join} from 'node:path'

/** Work with projects and releases, and what belongs to the assistant that acts for the owner (D6). */
export const WITHOUT_PACKAGES=['@hyxi/pi-openspec','pi-beads','pi-goal-loop','pi-spec-loop','pi-handoff','pi-sign-off','pi-mainline','pi-jobs','pi-design-boards',
  'pi-activity','pi-feed','pi-routines','pi-outbox']
/** Skills from the owner's shared folders that are about coding work. Those of a package go with it. */
export const WITHOUT_SKILLS=['beads','openspec*','paseo*','skill-creator']

/**
 * The assistant's saved elements, lent to look at and to use, as his specialists have them (crew-roster.ts LENT), and the
 * owner's rules about cards, read where the assistant keeps them (D12). Nothing without an assistant.
 */
export function lentBy(assistantDir:string|null):{args:string[],env:Record<string,string>}{
  if(!assistantDir)return {args:[],env:{}}
  let packages:unknown
  try { packages=JSON.parse(readFileSync(join(assistantDir,'settings.json'),'utf8')).packages } catch {}
  const from=(Array.isArray(packages)?packages:[]).map(p=>typeof p==='string'?p:p?.source).find(p=>typeof p==='string'&&isAbsolute(p)&&basename(p)==='pi-elements')
  return {args:from?['--extension',from]:[],env:{PI_RESEARCH_CARDS:assistantDir,...(from?{PI_ELEMENTS_LENT:join(assistantDir,'elements')}:{})}}
}

/** All that a session is started with, so that a spare of before a change is not used (D11). With the day, which it is told. */
export async function startedWith(files:string[],now=new Date()):Promise<string>{
  const marks=await Promise.all(files.map(f=>stat(f).then(s=>s.mtimeMs+':'+s.size,()=>'-')))
  return [now.toDateString(),...marks].join('|')
}

/** Whether an answer has a page that Research wrote (openspec research-pages). */
export const PAGE=/^ {0,3}(`{3,})page[^\n]*\n[\s\S]*?^ {0,3}\1\s*$/gm
export const hasPage=(text:string)=>{ PAGE.lastIndex=0; return PAGE.test(text) }
type Said={role?:string,content?:unknown}
const saidIn=(m:Said)=>typeof m.content==='string'?m.content:(Array.isArray(m.content)?m.content:[]).filter((c:any)=>c?.type==='text').map((c:any)=>c.text).join('\n')
/**
 * The last answer. One with a painted plate comes in two parts: the short answer is said before the plate is there
 * (openspec research-pages D6), and the last message begins with the page.
 */
export function answerOf(messages:Said[]):{text:string,at:number}|null{
  const at=messages.findLastIndex(m=>m.role==='assistant'&&saidIn(m).trim())
  if(at<0)return null
  const last=saidIn(messages[at]).trim()
  if(!/^ {0,3}`{3,}page/.test(last))return {text:last,at}
  const asked=messages.slice(0,at).findLastIndex(m=>m.role==='user'), before=messages.slice(asked+1,at).findLast(m=>m.role==='assistant'&&saidIn(m).trim())
  return {text:before?saidIn(before).trim()+'\n\n'+last:last,at}
}

/** The answer of a chat in one line: the first sentence of its last reply, or two when the first says little (D8). */
export function conclusion(reply:string):string{
  const text=reply.replace(/^(`{3,})[\s\S]*?^\1\s*$/gm,'\n').replace(/<!--[\s\S]*?-->/g,'').replace(/\[\d+\](?!\()/g,'')
    .replace(/!?\[([^\]]*)\]\([^)]*\)/g,'$1').split('\n').map(l=>l.trim()).filter(l=>l&&!/^(#|\||[-=*_]{3,}$)/.test(l)).join('\n').replace(/[*`]+(?=\S)|(?<=\S)[*`]+|(?<![\p{L}\d_])_+(?=\S)|(?<=\S)_+(?![\p{L}\d_])/gu,'')
  const line=(text.split('\n')[0]??'').replace(/^(?:[-*•]|\d+\.)\s+/,'').replace(/\s+/g,' ').replace(/\s+([.,;:!?])/g,'$1').trim()
  // A point inside a number, an abbreviation or an address ends no sentence.
  const parts=line.split(/(?<=[^\s.]{2}[.!?])\s+(?=[\p{Lu}\d"“])/u)
  const said=parts[0].length<25&&parts[1]?parts[0]+' '+parts[1]:parts[0]
  return said.length>220?said.slice(0,219).trimEnd()+'…':said
}

/** For the host (focus.mjs). Its own folder may still have instructions; those for coding stand above it. */
export const researchArgs=()=>[...WITHOUT_PACKAGES.flatMap(p=>['--without-package',p]),...WITHOUT_SKILLS.flatMap(s=>['--without-skill',s]),'--own-instructions']
