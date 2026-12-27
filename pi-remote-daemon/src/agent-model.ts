// A cloud model for one reply (openspec agent-mail-and-model). Rakazo has one model per agent and reads it when
// a run starts, so the daemon sets it, sends the message and sets it back when the reply has ended. The choice
// is on disk before Rakazo is changed: a daemon that stops in between finishes this after a restart.
import { z } from 'zod'
import { readPrivate, writePrivate } from './agent-config.ts'
import { join } from 'node:path'
import type { AgentThread, RakazoModels } from './rakazo.ts'

export type ModelChoice={id:string,name:string,by:string}
/** `here`: the model on this Mac. `now`: the cloud model he uses, or null. `once`: it goes back by itself. */
export type AgentModel={/** The one he goes back to after `once`, where he has none on this Mac. */usual?:ModelChoice,here:string,now:ModelChoice|null,once:boolean,choices:ModelChoice[]}

const once=z.object({choice:z.string(),nonce:z.string(),at:z.number(),runId:z.string().nullable(),seq:z.number().nullable()})
/** A cloud model in use for one message. [seq] and [runId] are null until Rakazo has said that it has the message. */
export type Once=z.infer<typeof once>
const onceFile=(dir:string)=>join(dir,'agent-model-once.json')
export function readOnce(dir:string):Once|null{
  try { return once.nullable().parse(readPrivate(onceFile(dir))) } catch { return null }
}
export const writeOnce=(dir:string,value:Once|null)=>writePrivate(onceFile(dir),value)

/** The checkers the daemon set itself, as "provider/id". Two while it changes from one to the other. */
const checkerFile=(dir:string)=>join(dir,'agent-checker.json')
export function readCheckers(dir:string):string[]{
  try { return z.array(z.string()).nullable().parse(readPrivate(checkerFile(dir)))??[] } catch { return [] }
}
export const writeCheckers=(dir:string,value:string[])=>writePrivate(checkerFile(dir),value)
/** Rakazo's own review model of each provider. */
const REVIEW:Record<string,string>={anthropic:'claude-haiku-5-5',openai:'gpt-6-luna','openai-codex':'gpt-6-luna'}
/** Who checks what he does with [key]: a fast model of the same provider, or null for the model of this Mac. */
export function checkerFor(key:string|null):string|null{
  if(!key||key.startsWith('local/'))return null
  const {provider}=splitKey(key)
  return Object.hasOwn(REVIEW,provider)?modelKey({provider,id:REVIEW[provider]}):key
}

/** How long a message may stay unheard of before the model is set back without it. */
export const LOST_MS=120_000

/** Whether the reply has ended, or never began. A snapshot from before the message says nothing about it. */
export function isOver(o:Once,thread:AgentThread,now:number):boolean{
  // It is not there yet, it never arrived, or the conversation was cleared.
  if(o.seq===null||(thread.messages.findLast(m=>Number.isInteger(m.seq))?.seq??-1)<o.seq)return now-o.at>LOST_MS
  const runId=o.runId??thread.messages.find(m=>m.seq===o.seq)?.runId
  return runId?!thread.active.includes(runId):!thread.active.length
}

const BY:Record<string,string>={anthropic:'Anthropic',openai:'OpenAI','openai-codex':'OpenAI'}
export const modelKey=(m:{provider:string,id:string})=>m.provider+'/'+m.id
export const splitKey=(key:string)=>({provider:key.slice(0,key.indexOf('/')),id:key.slice(key.indexOf('/')+1)})
/** "Claude Opus 5.6" and "Qwen 4 (Mac Studio)" without what the picker says anyway. */
export const short=(label:string)=>label.replace(/^Claude /,'').replace(/ \([^)]*\)$/,'')

/**
 * What the owner can choose from, or null when the account's main model is not the one on this Mac: "This Mac"
 * would not be true then. The private `agent-models.json` lists models as "provider/id"; without it each
 * connected account offers its own.
 */
export function offered(dir:string,m:RakazoModels):{here:string,choices:ModelChoice[]}|null{
  if(m.main?.provider!=='local')return null
  let wanted:string[]|null=null
  try { wanted=z.array(z.string().regex(/^[\w.-]+\/.+$/)).max(8).nullable().parse(readPrivate(join(dir,'agent-models.json'))) }
  catch(e){ console.warn('agent models:',(e as Error).message.slice(0,200)) }
  const connected=new Set(m.accounts.map(a=>a.provider))
  const choices=(wanted??m.accounts.flatMap(a=>a.id?[modelKey({provider:a.provider,id:a.id})]:[])).flatMap(key=>{
    const {provider}=splitKey(key), known=m.catalog.get(key)
    return known&&connected.has(provider)&&provider!=='local'?[{id:key,name:short(known),by:BY[provider]??provider}]:[]
  })
  return {here:short(m.catalog.get(modelKey(m.main))??m.main.id),choices}
}
