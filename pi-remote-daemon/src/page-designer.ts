// The designer of pages (openspec graphics-library D7 to D9, D15 to D17): a model that does only this. It sees the checked facts,
// the guide, and pages that the owner liked and did not like. He watches the page while it is written; what can be measured is
// put right afterwards in the page that stands there.
import { Type } from 'typebox'
import { examples, type Library } from './graphics-library.ts'
import { PLAIN, seeAsHe, seePage, type Seen } from './page-look.ts'
import type { Pages } from './page-place.ts'
import { GUIDE } from './research-pages.ts'

/** [fast]: OpenAI's fast lane. The same page in 32 s instead of 45 (twelve drawings on 2027-01-01), at twice the rate against his allowance; the owner said yes to that. */
type Designer={model:string,reasoning:string,fast?:boolean}
/** The second one draws when nothing of the first can be seen in time. Measured on 2027-01-01 with small pages: first stroke after 10 and 22 s, finished after 45 and 42 s; the others think for minutes before they begin. */
export const DESIGNERS:Designer[]=[{model:'openai-codex/gpt-6.3-astra',reasoning:'minimal',fast:true},{model:'google/gemini-4-neon',reasoning:'low'}]
/** Small corrections, in 6 s. */
export const CORRECTOR={model:'anthropic/claude-sonnet-5-6',reasoning:'low'}
const MOST=40*1024
/** How long each part may take, and how often he gets what has been added. */
export const LIMITS={first:35_000,design:110_000,corrections:25_000,every:300}
/** One screen: what is free between the title and the message box on the cover of his phone, less the strip (D15). A little over is no fault. */
export const SIZE={high:400,words:36}
/** The value, or null when it is not there in time. Raced too: a stuck stream may not honour its signal. */
export const inTime=<T>(work:Promise<T>,ms:number):Promise<T|null>=>{ let timer:NodeJS.Timeout|undefined; return Promise.race([work,new Promise<null>(done=>{ timer=setTimeout(()=>done(null),ms) })]).finally(()=>clearTimeout(timer)) }

const POOL=`Pages that this person has judged himself. They come before any rule and before your own taste. Work out what the liked ones have and the others lack: how much there is to look at, how the picture is built, its depth, size and colour, how the words sit, what he can do. Do not copy a subject, a layout or a drawing: take over the quality. What he did not like is not repeated in another dress.`

export type Block={type:'text',text:string}|{type:'image',data:string,mimeType:string}
export const say=(text:string):Block=>({type:'text',text}), image=(data:string):Block=>({type:'image',data,mimeType:'image/jpeg'})
export const readJson=(t:string):any=>{ try { return JSON.parse(t.slice(t.indexOf('{'),t.lastIndexOf('}')+1)) } catch { return null } }
export const readPage=(t:string)=>(/```(?:page|html)?[ \t]*\n([\s\S]*?)\n```/.exec(t)?.[1]??t).trim()
const DRAWN=/<(?:path|rect|circle|ellipse|line|polygon|polyline|use|text|img)\b[^>]*>/
/** What of a page can be shown while it is still being written: whole elements only, without its script. Null while there is nothing to see. */
export function growing(text:string):string|null{
  const at=/```(?:page|html)?[ \t]*\n/.exec(text); let s=at?text.slice(at.index+at[0].length):text.trimStart()
  if(!s.startsWith('<'))return null
  for(const end of [s.indexOf('\n```'),s.search(/<script\b/)])if(end>=0)s=s.slice(0,end)
  s=s.replace(/<!--(?![\s\S]*-->)[\s\S]*$/,'').replace(/<[^>]*$/,'')
  if(s.lastIndexOf('<style')>s.lastIndexOf('</style>'))s=s.slice(0,s.lastIndexOf('<style'))
  return DRAWN.test(s)?s.trimEnd():null
}
/** The words he reads on the page. */
export const wordsOf=(html:string)=>html.replace(/<(style|script|title|desc|defs)\b[\s\S]*?<\/\1>/g,' ').replace(/<[^>]+>/g,' ').split(/\s+/).filter(w=>/[\p{L}\p{N}]/u.test(w)).length
/** What is measured: what Chrome saw, and whether it is small enough. */
export const faultsOf=(html:string,seen:Seen|null)=>[...(seen?.faults??[]),
  ...(seen&&seen.high>SIZE.high?[`too tall: ${seen.high} high, and only 380 fit on his screen. Make the picture lower, or take away what is needed least`]:[]),
  ...(wordsOf(html)>SIZE.words?[`too many words: ${wordsOf(html)}, at most 30`]:[])]
/** Passages that stand in the page exactly once are replaced; the others are left alone. */
export function edited(html:string,edits:any):{html:string,done:number}{
  let done=0
  for(const e of Array.isArray(edits)?edits:[])if(typeof e?.old==='string'&&e.old&&typeof e.new==='string'&&html.split(e.old).length===2){ html=html.replace(e.old,()=>e.new); done++ }
  return {html,done}
}

/** What he judged, each with its picture in his present theme and his words. */
export async function pool(library:Library,form:any,load:(f:string)=>Promise<any>):Promise<Block[]>{
  const look=await library.look()??PLAIN, out:Block[]=[]
  for(const e of examples(await library.all(),form)){
    const p=await library.picture(e,look,async(html,l)=>Buffer.from((await seePage(html,l,load,false)).images[0],'base64')); if(!p)continue
    out.push(say(`${e.verdict==='liked'?'HE LIKED':'HE DID NOT LIKE'}. Question: ${e.question}${e.words?` His words: ${e.words}`:''}`),image(p.toString('base64')))
  }
  return out.length?[say(POOL),...out,say('That was the library. Now the task.')]:[]
}

export function registerDesigner(pi:any,pages:Pages,library:Library,load:(f:string)=>Promise<any>){
  pi.registerTool({name:'page',label:'Page',
    description:'Has one small page drawn from your checked facts by a designer who knows what he liked. He watches it being drawn under your short answer. Afterwards put [[page:name]] at the start of your last message.',
    promptSnippet:'Have a thing, a place or a process drawn as a page that works',
    parameters:Type.Object({
      name:Type.String({maxLength:60}),
      answer:Type.String({minLength:20,maxLength:900,description:'The answer to his question in one to three sentences, in his language, with the numbers of your sources as [1]. He reads it at once, above the page, so do not say it again in your last message'}),
      see:Type.String({maxLength:400,description:'The one thing the eye has to find in three seconds. One thing, one short sentence'}),
      idea:Type.String({maxLength:600,description:'What the picture is made of, in one sentence'}),
      facts:Type.String({minLength:40,maxLength:5000,description:'Only what this one picture shows, in at most 1,000 letters'}),
    }),
    async execute(_id:string,a:any,signal:AbortSignal|undefined,update:any,ctx:any){
      const began=Date.now(), times:Record<string,number>={}, mark=(n:string)=>{ times[n]??=Math.round((Date.now()-began)/1000) }
      const registry=ctx.modelRegistry, named=(d:string)=>registry.find(d.slice(0,d.indexOf('/')),d.slice(d.indexOf('/')+1))
      const show=(step:'drawing'|'checking'|'again',html?:string)=>update?.({content:[{type:'text',text:step}],details:{page:a.name,step,...(html?{html}:{})}}); show('drawing')
      const branch=ctx.sessionManager.getBranch() as any[], texts=(c:any)=>typeof c==='string'?c:(c??[]).map((x:any)=>x.text??'').join(' ')
      const asked=branch.filter(e=>e?.message?.role==='user').map(e=>texts(e.message.content)).slice(-2).join('\nthen: '), form=branch.findLast(e=>e?.customType==='research-route')?.details?.kind??null
      const matter=`He asked: ${asked}\nThe short answer, which stands above the page already: ${a.answer}\nWhat the eye has to find in three seconds: ${a.see}\n\nThe facts. Use no others:\n${a.facts}`
      const known=await pool(library,form,load).catch(()=>[] as Block[]); mark('library')
      const order=(system:string,content:Block[])=>({systemPrompt:system,messages:[{role:'user',timestamp:Date.now(),content}]}), wordsIn=(m:any)=>(m?.content??[]).filter((c:any)=>c.type==='text').map((c:any)=>c.text).join('')

      const draw=async({model,reasoning,fast}:Designer):Promise<string>=>{
        const by=named(model); if(!by)return ''
        const stop=new AbortController(), first=setTimeout(()=>stop.abort(),LIMITS.first); let text='', shown='', at=0
        const work=async()=>{
          const stream=registry.streamSimple(by,order(GUIDE,[...known,say(`${matter}\n\nYour design: ${a.idea}\n\nAnswer with the fence and nothing else.`)]),{reasoning,...(fast?{onPayload:(body:any)=>({...body,service_tier:'priority'})}:{}),signal:AbortSignal.any([stop.signal,AbortSignal.timeout(LIMITS.design),...(signal?[signal]:[])])})
          for await(const e of stream){
            if(e.type!=='text_delta')continue
            text+=e.delta; if(Date.now()-at<LIMITS.every)continue
            const now=growing(text); if(!now||now===shown)continue
            clearTimeout(first); mark('first'); shown=now; at=Date.now(); show('drawing',now)
          }
          const m=await stream.result(); return m?.stopReason==='error'||m?.stopReason==='aborted'?'':wordsIn(m)||text
        }
        const over=new Promise<string>(done=>{ stop.signal.addEventListener('abort',()=>done(''),{once:true}); signal?.addEventListener('abort',()=>done(''),{once:true}) })
        const html=readPage(await inTime(Promise.race([work().catch(()=>''),over]),LIMITS.design)??''); clearTimeout(first); stop.abort()
        return html.startsWith('<')&&html.length<=MOST&&growing(html)?html:''
      }
      let html='', drawn=''
      for(const d of DESIGNERS){ if(signal?.aborted)throw Error('Stopped'); html=await draw(d); drawn=d.model; if(html)break; show('drawing') }
      if(signal?.aborted)throw Error('Stopped')
      if(!html)throw Error('No page came. Answer in words, or with the tool chart if it is made of values.')
      mark('drawn'); show('checking',html)

      const see=(h:string)=>seeAsHe(h,library,load); let seen=await see(html), faults=faultsOf(html,seen); mark('checked')
      if(faults.length){
        show('again',html); const by=named(CORRECTOR.model)??ctx.model
        const reply=await inTime<any>(registry.streamSimple(by,order(GUIDE,[say(`${matter}\n\nThis is your page:\n\`\`\`page\n${html}\n\`\`\`\n\nThis is how his phone shows it:`),...(seen?.images??[]).map(image),
          say(`Put these right and leave everything else as it is:\n${faults.map(f=>'- '+f).join('\n')}\n\nChange only the passages that are at fault. Answer with one JSON object and nothing else: {"edits":[{"old":"a passage copied exactly from the page, long enough to stand there only once","new":"what takes its place"}]}`)]),
          {reasoning:CORRECTOR.reasoning,signal:AbortSignal.any([AbortSignal.timeout(LIMITS.corrections),...(signal?[signal]:[])])}).result(),LIMITS.corrections).catch(()=>null)
        const fix=edited(html,readJson(wordsIn(reply))?.edits)
        if(fix.done&&fix.html.length<=MOST){ const then=await see(fix.html), left=faultsOf(fix.html,then); if(then&&left.length<faults.length){ html=fix.html; seen=then; faults=left } }
        mark('corrected')
      }
      const broken=faults.find(f=>f.startsWith('script error')); if(broken)throw Error(`The page does not work (${broken}). Answer in words.`)
      pages.keep(a.name,html)
      return {content:[say(`The page is ready, and he has watched it being drawn. Begin your last message with a line with only [[page:${a.name}]]. Hold it against your facts: if it says something wrong, say what is right in the first sentence under it.`),...(seen?.images.slice(0,1)??[]).map(image)],
        details:{page:a.name,html,faults,drawn,seconds:times,high:seen?.high??null,words:wordsOf(html)}}
    }})
}
