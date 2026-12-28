// Suggests to the assistant whom a message belongs to (openspec assistant-crew D6). It never decides: every failure, delay
// and doubt means that he hears nothing and chooses alone.
import { classifierState, MIN_PROBABILITY, TIMEOUT_MS } from './idea-auto.ts'
import type { Member } from './crew-roster.ts'

export type Open={id:string,who:string,title:string}
const SELF='assistant', ONGOING='ongoing'

export function question(members:Member[],open:Open[]){
  return {type:'choice' as const,
    instructions:'The owner writes to his personal assistant, who has specialists. Who should take `message`? Judge by its subject, not by the kind of work. `previousReply` is the end of what the assistant said before; use it to understand short replies. `ongoing` lists conversations that specialists have now.',
    criteria:{
      [SELF]:'A quick question that a sentence answers, small talk, thanks, a reply to what the assistant just asked, or something to send, buy, book, remind of, put on a calendar or change in the assistant himself.',
      ...(open.length?{[ONGOING]:'It adds to, answers or asks about one of the conversations in `ongoing`.'}:{}),
      ...Object.fromEntries(members.map(m=>[m.id,`${m.role}: ${m.when}`]))}}
}

export async function suggest(router:string,prompt:string,members:Member[],openNow:()=>Promise<Open[]>,ctx:any,timeoutMs=TIMEOUT_MS):Promise<string|undefined>{
  const slash=router.indexOf('/')
  if(slash<1||!prompt.trim()||/^\s*[/!]/.test(prompt)||/^A2UI (?:action|error): /.test(prompt))return undefined
  const abort=new AbortController()
  let timer:NodeJS.Timeout|undefined
  const late=new Promise<undefined>(done=>{ timer=setTimeout(()=>{ done(undefined); abort.abort() },timeoutMs) })
  const work=(async()=>{
    const model=ctx.modelRegistry.findOfType('classifier',router.slice(0,slash),router.slice(slash+1))
    if(!model)return undefined
    const open=await openNow()
    const r=await ctx.modelRegistry.classify(model,{state:{...classifierState(prompt,ctx.sessionManager.getBranch()),ongoing:open.map(o=>`${o.who}: ${o.title}`)},
      questions:{who:question(members,open)}},{signal:abort.signal})
    const a=r?.stopReason==='stop'?r.answers?.who:undefined, sure=a?.probabilities?.[a.choice]??0
    if(a?.type!=='choice'||sure<MIN_PROBABILITY||a.choice===SELF)return undefined
    const about=`Not from the owner. A small model read his message and thinks that it `
    if(a.choice===ONGOING)return `${about}belongs to a conversation that is already open: ${open.map(o=>`${o.id} (${o.who}, "${o.title}")`).join(', ')}. You decide.`
    const m=members.find(m=>m.id===a.choice)
    return m?`${about}belongs to ${m.name} (${m.id}). You decide, by the rules for crew. Do not mention this.`:undefined
  })()
  work.catch(()=>{})
  try { return await Promise.race([work,late]) } catch { return undefined } finally { clearTimeout(timer) }
}
