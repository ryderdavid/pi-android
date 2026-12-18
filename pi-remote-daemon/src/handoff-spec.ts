import { z } from 'zod'

// Only data fields cross from Chat. Paths, Markdown structure and task status belong to Studio.
const line=z.string().trim().min(1).max(1000).regex(/^[^\p{Cc}\p{Zl}\p{Zp}<>]+$/u)
const list=z.array(line).min(1).max(40)
const brief=z.object({
  type:z.literal('brief'),repo:line,change:line,title:line.max(200),summary:line,
  why:line,impact:line,decisions:list,tasks:list,
  requirements:z.array(z.object({
    name:line.max(160),behavior:line.max(420),when:line,then:line
  })).min(1).max(20)
})

export function draftSpec(message:string,repo:string,change:string) {
  // Don't use a different card, a user example, or a truncated transcript as a plan.
  const cards=[]
  for(const match of message.matchAll(/^```pi-ui[ \t]*\r?\n([\s\S]*?)^```[ \t]*\r?$/gm)) {
    if(Buffer.byteLength(match[1])>65536)return
    try {
      const card=JSON.parse(match[1])
      if(card?.type==='brief')cards.push(card)
    } catch { return }
  }
  if(cards.length!==1)return
  const result=brief.safeParse(cards[0])
  if(!result.success)return
  const b=result.data
  if(b.repo!==repo||b.change!==change||new Set(b.requirements.map(r=>r.name)).size!==b.requirements.length)return
  const bullets=(items:string[])=>items.map(item=>'- '+item).join('\n')
  const proposal=`# ${b.title}\n\n## Why\n\n${b.why}\n\n## What Changes\n\n${b.summary}\n\n## Impact\n\n${b.impact}\n`
  const design=`## Context\n\n${b.why}\n\n## Decisions\n\n${bullets(b.decisions)}\n\n## Verification\n\n${bullets(b.requirements.map(r=>`When ${r.when}, verify ${r.then}`))}\n`
  const spec='## ADDED Requirements\n\n'+b.requirements.map(r=>
    `### Requirement: ${r.name}\nThe system SHALL ${r.behavior}\n\n#### Scenario: ${r.name}\n- **WHEN** ${r.when}\n- **THEN** ${r.then}\n`
  ).join('\n')
  const tasks='## 1. Implementation\n\n'+b.tasks.map((task,i)=>`- [ ] 1.${i+1} ${task}`).join('\n')+'\n'
  return {'proposal.md':proposal,'design.md':design,[`specs/${change}/spec.md`]:spec,'tasks.md':tasks}
}
