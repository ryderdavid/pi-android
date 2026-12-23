// From one approved brief to the files of an OpenSpec change (openspec fix-openspec-brief-handoff).
// The rules shared with the phone (names, repositories, fingerprints) are tested on both sides against
// test/fixtures/handoff-contract.json.
import { createHash } from 'node:crypto'
import { z } from 'zod'

/** OpenSpec's own grammar for change names, 2 to 48 characters. */
export const changeName=z.string().min(2).max(48).regex(/^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$/)

export type Code='not_found'|'superseded'|'malformed'|'too_large'|'missing'|'empty'|'too_long'|'too_many'|
  'wrong_type'|'unsafe_text'|'duplicate'|'invalid_name'
export type Diagnostic={code:Code,field:string,limit?:number}
/** `accept`: the owner must agree before setup. False when the brief only spelled the same thing differently. */
export type Correction={field:'repo'|'change',from:string|null,to:string,accept:boolean}
export type Repository={name:string,path:string,aliases:string[]}
export type Artifact={path:string,body:string}
type Message={role:string,text:string}

const MAX_CARD=65536

// Only data fields cross from Chat. Paths, Markdown structure and task status belong to Studio.
const line=(max=1000)=>z.string().trim().min(1).max(max).regex(/^[^\p{Cc}\p{Zl}\p{Zp}<>]+$/u)
const list=z.array(line()).min(1).max(40)
const brief=z.object({
  type:z.literal('brief'),repo:line().optional(),change:line().optional(),
  title:line(200),summary:line(),why:line(),impact:line(),decisions:list,tasks:list,
  exclusions:z.array(line()).max(40).optional(),
  requirements:z.array(z.object({
    capability:changeName.optional(),name:line(160),behavior:line(420),when:line(),then:line()
  })).min(1).max(20)
})
export type Brief=z.infer<typeof brief>

/** The project a brief means, by folder name or by its current or former path. Never a path of its own. */
export function resolveRepository(value:string|undefined,offered:Repository[]):string|undefined {
  const wanted=value?.trim().replace(/(?<=.)\/+$/,'')
  if(!wanted)return
  if(wanted.startsWith('/'))return offered.find(r=>r.path===wanted||r.aliases.includes(wanted))?.name
  const exact=offered.find(r=>r.name===wanted)
  if(exact)return exact.name
  const close=offered.filter(r=>r.name.toLowerCase()===wanted.toLowerCase())
  return close.length===1?close[0].name:undefined
}

const bare=(text:string)=>text.replace(/^[ \t>]+|[ \t]+$/g,'')
/** Identifies a card by its text. JSON strings cannot span lines, so this ignores only indentation and quoting. */
export function fingerprint(body:string) {
  return createHash('sha256').update(body.split(/\r\n|\n|\r/).map(bare).filter(Boolean).join('\n')).digest('hex')
}

/** Bodies of the closed `pi-ui` fences of a message. A fence shown inside a longer fence is an example, not a card. */
export function cards(markdown:string):string[] {
  const found:string[]=[]
  let open:{marker:string,card:boolean,body:string[]}|undefined
  for(const text of markdown.split(/\r\n|\n|\r/)){
    const [,marker,info]=/^(`{3,}|~{3,})(.*)$/.exec(bare(text))??[]
    if(open){
      if(marker&&!info.trim()&&marker[0]===open.marker[0]&&marker.length>=open.marker.length){
        if(open.card)found.push(open.body.join('\n'))
        open=undefined
      }else open.body.push(text)
    }else if(marker)open={marker,card:info.trim().split(/\s/)[0].toLowerCase()==='pi-ui',body:[]}
  }
  return found
}

function parsed(body:string):any {
  try { return JSON.parse(body.split(/\r\n|\n|\r/).map(bare).join('\n')) } catch { return }
}
const isBrief=(card:any)=>card?.type==='brief'

type Selection={body:string}|{diagnostics:Diagnostic[]}
/** The card the owner tapped, wherever it is in the conversation. Never another one in its place. */
export function selectCard(messages:Message[],wanted:string):Selection {
  const all=messages.filter(m=>m.role==='assistant').flatMap(m=>cards(m.text))
  const at=all.findLastIndex(body=>fingerprint(body)===wanted)
  if(at<0)return {diagnostics:[{code:'not_found',field:'brief'}]}
  const chosen=parsed(all[at])
  const same=(a:unknown,b:unknown)=>typeof a==='string'&&typeof b==='string'&&a.trim().toLowerCase()===b.trim().toLowerCase()
  const newer=all.slice(at+1).map(parsed).some(card=>isBrief(card)&&(same(card.change,chosen?.change)||same(card.title,chosen?.title)))
  return newer?{diagnostics:[{code:'superseded',field:'brief'}]}:{body:all[at]}
}
/** For phones that do not say which card they mean: the newest reply, when it holds exactly one brief. */
export function onlyCard(messages:Message[]):string|undefined {
  const last=messages.at(-1)
  const found=last?.role==='assistant'?cards(last.text).filter(body=>isBrief(parsed(body))):[]
  return found.length===1?found[0]:undefined
}

/** Reads a card as a complete brief, or names everything that keeps it from being one. */
export function readBrief(body:string):{brief:Brief}|{diagnostics:Diagnostic[]} {
  if(Buffer.byteLength(body)>MAX_CARD)return {diagnostics:[{code:'too_large',field:'brief'}]}
  const data=parsed(body)
  if(!data||typeof data!=='object'||Array.isArray(data)||!isBrief(data))return {diagnostics:[{code:'malformed',field:'brief'}]}
  const result=brief.safeParse(data)
  const problems=new Map<string,Diagnostic>()
  const add=(d:Diagnostic)=>{if(!problems.has(d.field))problems.set(d.field,d)}
  for(const issue of result.error?.issues??[]){
    const field=issue.path.map((p,i)=>typeof p==='number'?`[${p}]`:(i?'.':'')+String(p)).join('')
    const value=issue.path.reduce((v:any,p)=>v?.[p],data)
    if(field.endsWith('.capability'))add({code:'invalid_name',field})
    else if(value===undefined||value===null)add({code:'missing',field})
    else if(issue.code==='too_small')add({code:'empty',field})
    else if(issue.code==='too_big')add({code:Array.isArray(value)?'too_many':'too_long',field,limit:Number(issue.maximum)})
    else if(issue.code==='invalid_format')add({code:'unsafe_text',field})
    else add({code:'wrong_type',field})
  }
  const seen=new Set<string>()
  for(const [i,r] of (Array.isArray(data.requirements)?data.requirements:[]).entries()){
    if(typeof r?.name!=='string'||!r.name.trim())continue
    const key=r.name.trim().replace(/\s+/g,' ').toLowerCase()
    if(seen.has(key))add({code:'duplicate',field:`requirements[${i}].name`})
    seen.add(key)
  }
  return problems.size||!result.success?{diagnostics:[...problems.values()]}:{brief:result.data}
}

/** What the chosen destination changes about the brief's own identifiers. */
export function correctionsFor(b:Brief,repo:string,change:string,offered:Repository[]):Correction[] {
  const out:Correction[]=[]
  if(b.repo!==repo)out.push({field:'repo',from:b.repo??null,to:repo,accept:!!b.repo&&resolveRepository(b.repo,offered)!==repo})
  if(b.change!==change)out.push({field:'change',from:b.change??null,to:change,accept:!!b.change})
  return out
}

/** The planning files. [existing]: capabilities the destination already specifies. */
export function draftSpec(b:Brief,change:string,existing:ReadonlySet<string>):Artifact[] {
  const bullets=(items:string[])=>items.map(item=>'- '+item).join('\n')
  const capabilities=new Map<string,Brief['requirements']>()
  for(const r of b.requirements){
    const name=r.capability??change
    capabilities.set(name,[...capabilities.get(name)??[],r])
  }
  const listed=(known:boolean)=>bullets([...capabilities].filter(([name])=>existing.has(name)===known)
    .map(([name,rs])=>`\`${name}\`: ${rs.map(r=>r.name).join('; ')}`))||'None.'
  const exclusions=b.exclusions?.length?bullets(b.exclusions):'None were stated in the approved brief.'
  const proposal=`# ${b.title}\n\n## Why\n\n${b.why}\n\n## What Changes\n\n${b.summary}\n\n${
    bullets(b.requirements.map(r=>`${r.name}: ${r.behavior}`))}\n\n## Capabilities\n\n### New Capabilities\n\n${listed(false)
    }\n\n### Modified Capabilities\n\n${listed(true)}\n\n## Out of Scope\n\n${exclusions}\n\n## Impact\n\n${b.impact}\n`
  const design=`## Context\n\n${b.why}\n\nImpact and constraints: ${b.impact}\n\n## Goals / Non-Goals\n\nGoal: ${b.summary}\n\nNon-goals:\n\n${
    exclusions}\n\n## Decisions\n\n${bullets(b.decisions)}\n\n## Verification\n\n${
    bullets(b.requirements.map(r=>`${r.name}: when ${r.when}, verify ${r.then}`))}\n`
  const specs=[...capabilities].map(([name,rs])=>{
    // OpenSpec asks for a purpose of at least 50 characters, only where the capability is new.
    const purpose=[b.summary,b.summary+' '+b.why].find(s=>s.length>=50)
    return {path:`specs/${name}/spec.md`,body:(existing.has(name)||!purpose?'':`## Purpose\n\n${purpose}\n\n`)+
      '## ADDED Requirements\n\n'+rs.map(r=>
        `### Requirement: ${r.name}\nThe system SHALL ${r.behavior}\n\n#### Scenario: ${r.name}\n- **WHEN** ${r.when}\n- **THEN** ${r.then}\n`
      ).join('\n')}
  })
  const tasks='## 1. Implementation\n\n'+b.tasks.map((task,i)=>`- [ ] 1.${i+1} ${task}`).join('\n')+
    `\n\n## 2. Verification\n\n- [ ] 2.1 Check every scenario in specs/ and record the evidence, then run openspec validate ${change} --strict.\n`
  return [{path:'proposal.md',body:proposal},{path:'design.md',body:design},...specs,{path:'tasks.md',body:tasks}]
}
