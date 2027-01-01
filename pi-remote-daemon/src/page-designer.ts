// The designer of pages (openspec graphics-library D7 to D9): a strong model that does only this. It sees the checked facts, the
// guide, and pages that the owner liked and did not like. Two designs at once, a reader who chooses, one round of corrections.
import { Type } from 'typebox'
import { examples, type Library } from './graphics-library.ts'
import { PLAIN, seeAsHe, seePage, type Seen } from './page-look.ts'
import type { Pages } from './page-place.ts'
import { GUIDE } from './research-pages.ts'

export const DESIGNERS=['openai-codex/gpt-6.3-astra','anthropic/claude-sonnet-5-6']
/** Judges them. It sees more, but thinks for two minutes before it draws (measured on 2027-01-01: 155 s for a page, the others 54 and 93). */
export const READERS=['anthropic/claude-opus-5-6','openai-codex/gpt-6.3-astra']
/** Carries out what the reader wishes, in 25 s where the reader itself needs 60. */
export const CORRECTOR='anthropic/claude-sonnet-5-6'
const MOST=40*1024
/** How long each part may take. He has read the short answer and waits for the picture; a part that is late is left out. */
export const LIMITS={design:150_000,second:3_000,reader:35_000,corrections:45_000}
/** The value, or null when it is not there in time. Raced too: a stuck stream may not honour its signal. */
export const inTime=<T>(work:Promise<T>,ms:number):Promise<T|null>=>{ let timer:NodeJS.Timeout|undefined; return Promise.race([work,new Promise<null>(done=>{ timer=setTimeout(()=>done(null),ms) })]).finally(()=>clearTimeout(timer)) }
/** All that are ready in time. Once the first one is there, the others get a moment and no more: what comes later is looked at when the first is corrected. */
export async function firstAnd<T>(works:Promise<T|null>[],all:number,after:number):Promise<T[]>{
  const got:(T|null)[]=works.map(()=>null), kept=works.map((w,i)=>w.then(v=>{ got[i]=v; return v },()=>null))
  const one=new Promise<void>(done=>{ let left=kept.length; for(const k of kept)void k.then(v=>{ if(v||!--left)done() }) })
  await inTime(one.then(()=>inTime(Promise.all(kept),after)),all)
  return got.filter(v=>v!==null) as T[]
}
const READER=`You are the art director of a newspaper's graphics desk, known for clear pictures and for sending weak ones back. You see small pages for a phone, several designs for the same question, named A, B, C. Of each you see how it opens and, if it has a control, how it looks after that was used. Look at the picture before you read the answer.
Judge in this order:
0. You were shown pages that this person liked and did not like. Would he put this one with the liked ones? Say honestly which it is closer to, and why. This weighs most.
1. Can somebody who sees only the picture say the answer after three seconds? Name what the eye finds first. If that is not the answer, this is the main fault.
2. What is there only for looks, or repeats the text, or would not be missed? It has to go: scenery, objects drawn for mood, rows nobody needs, a control that only reads off what the picture shows anyway.
3. Does each colour mean one thing, and does the strongest one stand for the answer and never for what speaks against it?
4. Craft: words that touch, cross a line or are cut; uneven marks on an axis; crooked spacing; a drawn thing that looks clumsy or childish, or cannot be recognised. Somebody with taste must not be embarrassed by it.
5. Does it say something else than the answer or its own numbers?
Judge each one for itself, then choose the one that you would rather print: the strongest idea wins over the tidiest one, since small faults can be put right and a dull idea cannot.
Answer with one JSON object and nothing else: {"versions":{"A":{"eye":"what the eye finds first","faults":[{"what":"...","fix":"one concrete instruction"}],"verdict":"good|again"}},"best":"A","why":"one sentence"}. At most four faults each, the worst first, none for taste alone. good means you would print it as it is.`

const POOL=`Pages that this person has judged himself. They come before any rule and before your own taste. Work out what the liked ones have and the others lack: how much there is to look at, how the picture is built, its depth, size and colour, how the words sit, what he can do. Do not copy a subject, a layout or a drawing: take over the quality. What he did not like is not repeated in another dress.`

type Block={type:'text',text:string}|{type:'image',data:string,mimeType:string}
type Draft={id:string,html:string,seen:Seen|null}
const broken=(d:Draft)=>d.seen?.faults.find(f=>f.startsWith('script error'))
type Opinion={eye?:string,verdict?:string,faults?:{what:string,fix?:string}[]}
const say=(text:string):Block=>({type:'text',text}), image=(data:string):Block=>({type:'image',data,mimeType:'image/jpeg'})
export const readJson=(t:string):any=>{ try { return JSON.parse(t.slice(t.indexOf('{'),t.lastIndexOf('}')+1)) } catch { return null } }
export const readPage=(t:string)=>(/```(?:page|html)?[ \t]*\n([\s\S]*?)\n```/.exec(t)?.[1]??t).trim()
/** Passages that stand in the page exactly once are replaced; the others are left alone. */
export function edited(html:string,edits:any):{html:string,done:number}{
  let done=0
  for(const e of Array.isArray(edits)?edits:[])if(typeof e?.old==='string'&&e.old&&typeof e.new==='string'&&html.split(e.old).length===2){ html=html.replace(e.old,()=>e.new); done++ }
  return {html,done}
}

/** What he judged, each with its picture in his present theme and his words. */
async function pool(library:Library,form:any,load:(f:string)=>Promise<any>):Promise<Block[]>{
  const look=await library.look()??PLAIN, out:Block[]=[]
  for(const e of examples(await library.all(),form)){
    const p=await library.picture(e,look,async(html,l)=>Buffer.from((await seePage(html,l,load,false)).images[0],'base64')); if(!p)continue
    out.push(say(`${e.verdict==='liked'?'HE LIKED':'HE DID NOT LIKE'}. Question: ${e.question}${e.words?` His words: ${e.words}`:''}`),image(p.toString('base64')))
  }
  return out.length?[say(POOL),...out,say('That was the library. Now the task.')]:[]
}

export function registerDesigner(pi:any,pages:Pages,library:Library,load:(f:string)=>Promise<any>){
  pi.registerTool({name:'page',label:'Page',
    description:'Has a page designed from your checked facts by a designer who knows what he liked: two designs at once, the better one put right. Nothing reaches him before you put [[page:name]] into your last message.',
    promptSnippet:'Have a thing, a place or a process drawn as a page that works',
    parameters:Type.Object({
      name:Type.String({maxLength:40}),
      answer:Type.String({minLength:20,maxLength:900,description:'The answer to his question in one to three sentences, in his language, with the numbers of your sources as [1]. He reads it at once, above the page, so do not say it again in your last message'}),
      facts:Type.String({minLength:40,maxLength:9000}), see:Type.String({maxLength:300}),
      ideas:Type.Array(Type.String({maxLength:400}),{minItems:1,maxItems:2}),
    }),
    async execute(_id:string,a:any,signal:AbortSignal|undefined,update:any,ctx:any){
      const began=Date.now(), times:Record<string,number>={}, mark=(n:string)=>{ times[n]=Math.round((Date.now()-began)/1000) }
      const registry=ctx.modelRegistry, named=(d:string)=>registry.find(d.slice(0,d.indexOf('/')),d.slice(d.indexOf('/')+1)), model=READERS.map(named).find(Boolean)??ctx.model, drawers=DESIGNERS.map(named).filter(Boolean), corrector=named(CORRECTOR)??model
      const step=(s:'drawing'|'checking'|'again')=>update?.({content:[{type:'text',text:s}],details:{page:a.name,step:s}}); step('drawing')
      const branch=ctx.sessionManager.getBranch() as any[], texts=(c:any)=>typeof c==='string'?c:(c??[]).map((x:any)=>x.text??'').join(' ')
      const asked=branch.filter(e=>e?.message?.role==='user').map(e=>texts(e.message.content)).slice(-2).join('\nthen: '), form=branch.findLast(e=>e?.customType==='research-route')?.details?.kind??null
      const ask=async(system:string,content:Block[],reasoning:string,ms:number,by=model)=>{ const late=AbortSignal.timeout(ms), m=await inTime<any>(registry.streamSimple(by,{systemPrompt:system,messages:[{role:'user',timestamp:Date.now(),content}]},{reasoning,signal:signal?AbortSignal.any([signal,late]):late}).result(),ms); return (m?.content??[]).filter((c:any)=>c.type==='text').map((c:any)=>c.text).join('') as string }
      const matter=`He asked: ${asked}\nThe short answer, which stands above the page already: ${a.answer}\nWhat the eye has to find in three seconds: ${a.see}\n\nThe facts. Use no others:\n${a.facts}`
      const known=await pool(library,form,load).catch(()=>[] as Block[]); mark('library')
      const see=(html:string)=>seeAsHe(html,library,load)
      const draft=async(idea:string,id:string,by:any):Promise<Draft|null>=>{
        const html=readPage(await ask(GUIDE,[...known,say(`${matter}\n\nYour design. Somebody else makes another one, so stay with this idea and make the most of it: ${idea}\n\nAnswer with the fence and nothing else.`)],'low',LIMITS.design,by).catch(()=>''))
        return html.includes('<')&&html.length<=MOST?{id,html,seen:await see(html)}:null
      }
      // A page that does not work counts only when nothing else comes.
      const whole:Draft[]=[], lame:Draft[]=[], works=(a.ideas as string[]).map((idea,i)=>draft(idea,'AB'[i],drawers[i%drawers.length]??model).then(d=>{ if(!d)return null; if(broken(d)){ lame.push(d); return null } whole.push(d); return d }))
      let set=await firstAnd(works,LIMITS.design+5000,LIMITS.second); mark('designs'); if(!set.length)set=lame
      if(signal?.aborted)throw Error('Stopped')
      if(!set.length)throw Error('No design came. Answer in words, or with the tool chart if it is made of values.')
      const shown=(d:Draft)=>[say(`Version ${d.id}. Measured: ${d.seen?.faults.join('; ')||'nothing wrong'}`),...(d.seen?.images??[]).map(image)]
      let best=set[0], opinion:Opinion|undefined
      if(set.some(d=>d.seen)){
        step('checking')
        const read=async(of:Draft[])=>{ const v=readJson(await ask(READER,[...known,say(matter),...of.flatMap(shown)],'low',LIMITS.reader).catch(()=>'')); best=of.find(d=>d.id===v?.best)??of[0]; opinion=v?.versions?.[best.id] }
        await read(set); mark('reader')
        if(opinion?.verdict!=='good'||best.seen?.faults.length){
          step('again')
          // What was measured and what the reader wishes are asked for at the same time and apart: a small correction takes seconds and must not be lost with a large one.
          const page=best, correct=async(wrong:string[],ms:number)=>wrong.length?readJson(await ask(GUIDE,[say(`${matter}\n\nThis is your page:\n\`\`\`page\n${page.html}\n\`\`\`\n\nThis is how his phone shows it:`),...(page.seen?.images??[]).map(image),say(`Put these right and leave everything else as it is:\n${wrong.map(w=>'- '+w).join('\n')}\n\nChange only the passages that are at fault. Answer with one JSON object and nothing else: {"edits":[{"old":"a passage copied exactly from the page, long enough to stand there only once","new":"what takes its place"}]}`)],'low',ms,corrector).catch(()=>''))?.edits:null
          const wishes=opinion?.verdict==='good'?[]:(opinion?.faults??[]).map(f=>`${f.what} ${f.fix??''}`)
          for(const edits of await Promise.all([correct(page.seen?.faults??[],LIMITS.corrections),correct(wishes,LIMITS.corrections)])){
            const fix=edited(best.html,edits); if(!fix.done||fix.html.length>MOST)continue
            const seen=await see(fix.html); if(seen&&seen.faults.length<=(best.seen?.faults.length??0))best={id:page.id+'2',html:fix.html,seen}
          }
          mark('corrections')
          // The other design had this time to come. Now it is held against the corrected one.
          const more=whole.filter(d=>!set.includes(d)); if(more.length){ step('checking'); await read([best,...more]); set=[...set,...more]; mark('second') }
        }
      }
      if(broken(best))throw Error(`The page does not work (${broken(best)}). Answer in words.`)
      pages.keep(a.name,best.html)
      return {content:[say(`The page is ready.${opinion?.eye?` What a strict reader sees first: ${opinion.eye}`:''} Hold it against your facts. If it says something wrong, leave it out and answer in words. Otherwise begin your last message with a line with only [[page:${a.name}]].`),...(best.seen?.images.slice(0,1)??[]).map(image)],
        details:{page:a.name,version:best.id,verdict:opinion?.verdict??null,faults:best.seen?.faults??[],seconds:times,drawn:set.map(d=>d.id).join(''),ideas:a.ideas}}
    }})
}
