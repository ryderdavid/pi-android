// Research, the place to look things up (openspec add-research-tab). It works in what was Scratch: same folder, same chats.
import {readFileSync} from 'node:fs'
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

/** For the host (focus.mjs). Its own folder may still have instructions; those for coding stand above it. */
export const researchArgs=()=>[...WITHOUT_PACKAGES.flatMap(p=>['--without-package',p]),...WITHOUT_SKILLS.flatMap(s=>['--without-skill',s]),'--own-instructions']
