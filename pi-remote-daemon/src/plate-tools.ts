// What Research paints and shows with (openspec research-pages): the tools `paint`, `plate` and `photo`, the pictures on
// the Mac, and the money. Registered in research sessions only.
import { randomBytes } from 'node:crypto'
import { execFile } from 'node:child_process'
import { mkdir, mkdtemp, readFile, rename, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { Type } from 'typebox'
import { JUDGE, KIND, readVerdict } from './plate-guide.ts'
import { SETTINGS, makePlate, type Image, type Outcome, type PlateOrder, type Step } from './plates.ts'

const run=promisify(execFile)
export type Painting={perDay:number,versions:number,painter:string,judges:string[]}
export const PAINTING:Painting={perDay:3,versions:SETTINGS.versions,painter:'openrouter/google/gemini-nano-banana-3',judges:['anthropic/claude-opus-5-6','openai-codex/gpt-6.3-astra']}
const PICTURES_FOR_AN_ANSWER=24, PLATES_FOR_AN_ANSWER=2
/** Fewer letters than this only say what is being done. */
const LEAST_ANSWER=60
/** What one picture costs when the service does not say. */
const ONE=.04
const WIDEST=1200
export const FILE=/^[a-z0-9][a-z0-9-]{0,70}\.jpg$/

export type Kept={file:string,width:number,height:number,ground:string}
/** Size, and the colour of the ground as it really is: the painter comes close to the one it was told, and the page has to meet it. */
export function measure(bmp:Buffer):{width:number,height:number,ground:string}{
  const at=bmp.readUInt32LE(10), width=bmp.readInt32LE(18), tall=bmp.readInt32LE(22), height=Math.abs(tall), px=bmp.readUInt16LE(28)/8, row=Math.ceil(width*px/4)*4, seen:number[][]=[[],[],[]]
  const inset=Math.min(5,width-1,height-1)
  for(let i=0;i<160;i++)for(const [x,y] of [[Math.floor(i*width/160),inset],[Math.floor(i*width/160),height-1-inset],[inset,Math.floor(i*height/160)],[width-1-inset,Math.floor(i*height/160)]])
    for(let c=0;c<3;c++)seen[c].push(bmp[at+y*row+x*px+2-c])
  return {width,height,ground:'#'+seen.map(v=>v.sort((a,b)=>a-b)[v.length>>1].toString(16).padStart(2,'0')).join('')}
}

/** The pictures of all research chats in one folder. Names are never used twice, so a chat that goes on elsewhere keeps them. */
export class Pictures {
  private readonly dir:string
  constructor(dir:string){this.dir=dir}
  /** As a JPEG no wider than a phone needs. */
  async jpeg(bytes:Buffer):Promise<Buffer>{
    const dir=await mkdtemp(join(tmpdir(),'pi-plate-'))
    try {
      const raw=join(dir,'raw'), out=join(dir,'out.jpg'); await writeFile(raw,bytes)
      const {stdout}=await run('/usr/bin/sips',['-g','pixelWidth','-g','pixelHeight',raw]), sides=[...stdout.matchAll(/pixel(?:Width|Height): (\d+)/g)].map(m=>Number(m[1]))
      if(sides.length<2)throw Error('Not a picture')
      await run('/usr/bin/sips',[...(Math.max(...sides)>WIDEST?['-Z',String(WIDEST)]:[]),'-s','format','jpeg','-s','formatOptions','82',raw,'--out',out])
      return await readFile(out)
    } finally { await rm(dir,{recursive:true,force:true}) }
  }
  async keep(name:string,jpeg:Buffer):Promise<Kept>{
    const slug=name.toLowerCase().replace(/[^a-z0-9]+/g,'-').replace(/^-+|-+$/g,'').slice(0,50)||'picture', file=`${slug}-${randomBytes(4).toString('hex')}.jpg`
    await mkdir(this.dir,{recursive:true,mode:0o700})
    const temp=join(this.dir,'.'+file), bmp=temp+'.bmp'
    await writeFile(temp,jpeg,{mode:0o600})
    try { await run('/usr/bin/sips',['-s','format','bmp',temp,'--out',bmp]); const m=measure(await readFile(bmp)); await rename(temp,join(this.dir,file)); return {file,...m} }
    finally { await rm(bmp,{force:true}); await rm(temp,{force:true}) }
  }
  async load(file:unknown):Promise<{type:string,base64:string}|null>{
    if(typeof file!=='string'||!FILE.test(file))return null
    return readFile(join(this.dir,file)).then(b=>({type:'image/jpeg',base64:b.toString('base64')}),()=>null)
  }
  // ---- the money of a day, kept beside the pictures
  private async spent(day:string):Promise<number>{ try { const s=JSON.parse(await readFile(join(this.dir,'spent.json'),'utf8')); return s.day===day?Number(s.dollars)||0:0 } catch { return 0 } }
  async today(now=new Date()):Promise<number>{ return this.spent(now.toDateString()) }
  private turn:Promise<unknown>=Promise.resolve()
  /** One after the other: three pictures are often ready in the same moment. */
  spend(dollars:number,now=new Date()):Promise<void>{
    const write=async()=>{
      const day=now.toDateString(), file=join(this.dir,'spent.json'), temp=`${file}.${randomBytes(4).toString('hex')}`; await mkdir(this.dir,{recursive:true,mode:0o700})
      await writeFile(temp,JSON.stringify({day,dollars:Math.round((await this.spent(day)+dollars)*1e4)/1e4})); await rename(temp,file)
    }
    const mine=this.turn.then(write,write); this.turn=mine.catch(()=>{}); return mine
  }
}

type Job={order:PlateOrder,step:Step,listeners:Set<(s:Step)=>void>,done:Promise<Outcome>,abort:AbortController}
const split=(id:string):[string,string]=>[id.slice(0,id.indexOf('/')),id.slice(id.indexOf('/')+1)]

export function registerPlates(pi:any,dir:string,painting:Painting=PAINTING){
  const pictures=new Pictures(dir), jobs=new Map<string,Job>()
  let painted=0, ordered=0, spent=0
  const drop=()=>{ for(const j of jobs.values())j.abort.abort(); jobs.clear() }
  pi.on('before_agent_start',async(event:any)=>{ if(event.messageType!=='custom'){ painted=0; ordered=0; spent=await pictures.today() } })
  // What nobody waits for any more is not painted on.
  pi.on('agent_settled',drop); pi.on('session_shutdown',drop)

  function start(order:PlateOrder,registry:any):Job{
    const abort=new AbortController(), listeners=new Set<(s:Step)=>void>()
    const model=registry.findOfType('image',...split(painting.painter))
    const job:Job={order,step:'painting',listeners,abort,done:Promise.resolve({ok:false,reason:'failed',why:'Nothing could be painted.'})}
    if(!model)return job
    job.done=makePlate(order,{
      allows:count=>painted+count<=PICTURES_FOR_AN_ANSWER&&spent+count*ONE<=painting.perDay,
      say:step=>{ job.step=step; for(const tell of listeners)tell(step) },
      async paint(text,images,aspectRatio,signal){
        painted++; spent+=ONE
        const r=await registry.generateImages(model,{input:[{type:'text',text},...images]},{aspectRatio,size:'1K',signal}).catch(()=>null)
        const cost=r?.usage?.cost?.total??(r?.stopReason==='stop'?ONE:0); spent+=cost-ONE; if(cost)await pictures.spend(cost).catch(()=>{})
        const b=r?.stopReason==='stop'?r.output?.find((x:any)=>x.type==='image'):null
        return b?{type:'image',mimeType:'image/jpeg',data:(await pictures.jpeg(Buffer.from(b.data,'base64'))).toString('base64')} satisfies Image:null
      },
      async judge(content,ids,signal){
        for(const id of painting.judges){
          const judge=registry.find(...split(id)); if(!judge)continue
          const m=await registry.streamSimple(judge,{systemPrompt:JUDGE,messages:[{role:'user',content,timestamp:Date.now()}]},{reasoning:'high',signal}).result().catch(()=>null)
          if(signal.aborted)break
          const v=readVerdict((m?.content??[]).filter((c:any)=>c.type==='text').map((c:any)=>c.text).join(''),ids)
          if(v)return v
        }
        // Unseen pictures are never shown.
        throw Error('No judge could look at it')
      },
    },abort.signal,{...SETTINGS,versions:painting.versions}).catch(e=>({ok:false as const,reason:'failed' as const,why:String(e?.message??e).slice(0,200)}))
    return job
  }

  /** Whether something that answers stands under his last question already. */
  const answered=(branch:any[])=>{
    const from=branch.findLastIndex(e=>e?.message?.role==='user')
    return branch.slice(from+1).some(e=>e?.message?.role==='assistant'&&(e.message.content??[]).filter((c:any)=>c.type==='text').map((c:any)=>c.text).join(' ').trim().length>=LEAST_ANSWER)
  }
  // A picture takes a minute or two, and he shall not wait for the first word. Asked for it in words, and reminded, models still
  // left it out, so plate cannot be called without the answer, and what stands there becomes the text of that message.
  pi.on('message_end',({message}:any,ctx:any)=>{
    if(message?.role!=='assistant'||!Array.isArray(message.content))return
    const at=message.content.findIndex((c:any)=>c.type==='toolCall'), answer=message.content.find((c:any)=>c.type==='toolCall'&&c.name==='plate')?.arguments?.answer
    if(typeof answer!=='string'||!answer.trim()||answered([...ctx.sessionManager.getBranch(),{message}]))return
    return {message:{...message,content:[...message.content.slice(0,at),{type:'text',text:answer.trim()},...message.content.slice(at)]}}
  })
  pi.registerTool({
    name:'paint',label:'Paint',
    description:'Orders a painted textbook plate of something living or organic: the inside of a body, organs, tissue, a posture, how an animal or a plant is built inside or works. Several versions are painted at once and a strict judge checks them against real anatomy and biology. It answers at once and goes on in the background: read meanwhile, then get the plate with the tool plate. Not for machines, charts, maps, symbols, portraits of real persons, or for how a real thing looks (that needs a photo).',
    promptSnippet:'Order a checked textbook plate of a body, animal or plant',
    promptGuidelines:['Brief the tool paint like an anatomist, not like an artist, and ask for little: one view, one subject, one point, three to six parts, each with its number and what it is attached to. No insets, no second view, no row of stages in one picture, nothing that only a specialist would miss. Long orders come back wrong. What moves, flows or is counted, such as water, air, blood or bubbles, is drawn by your page over the plate. No labels, arrows or mood: your page adds the words.'],
    parameters:Type.Object({
      name:Type.String({maxLength:60,description:'Short name, such as frog-tongue'}),
      kind:Type.Union(Object.keys(KIND).map(k=>Type.Literal(k)) as any,{description:'body: inside a human. living: animal, plant, fungus. person: someone doing something. tiny: cells and tissue. nature: ground, weather, landscape'}),
      shows:Type.String({maxLength:800,description:'The exact view or cut and the few parts that matter, as real anatomy or biology has them'}),
      point:Type.String({maxLength:300,description:'The one thing it must make clear at first glance'}),
      parts:Type.Array(Type.String({maxLength:60}),{maxItems:6,description:'The parts you want to label'}),
      shape:Type.Optional(Type.Union(['4:3','1:1','16:9','3:4'].map(s=>Type.Literal(s)) as any)),
      ground:Type.Optional(Type.Union([Type.Literal('paper'),Type.Literal('night')],{description:'night only for what glows or happens in the dark'})),
      states:Type.Optional(Type.Array(Type.Object({name:Type.String({maxLength:40}),change:Type.String({maxLength:400,description:'What alone differs from the first picture, and where'})}),{maxItems:3,description:'Other states of the same picture that he can switch to, such as swollen or closed'})),
    }),
    async execute(_id:string,a:any,_signal:unknown,_update:unknown,ctx:any){
      if(ordered>=PLATES_FOR_AN_ANSWER)throw Error(`At most ${PLATES_FOR_AN_ANSWER} plates for one answer`)
      if(jobs.has(a.name))throw Error('A plate of this name is ordered already')
      ordered++; jobs.set(a.name,start(a,ctx.modelRegistry))
      return {content:[{type:'text',text:`Ordered. Go on reading. As soon as you can answer, call plate with the name ${a.name} and your short answer: he reads it while this is painted.`}],details:{plate:a.name,step:'painting',shape:a.shape??'4:3'}}
    },
  })
  pi.registerTool({
    name:'plate',label:'Plate',
    description:'Shows him your short answer at once, waits for a plate that was ordered with paint and returns the picture with the places of its parts.',
    promptSnippet:'Get a plate that was ordered with paint',
    parameters:Type.Object({name:Type.String({maxLength:60}),answer:Type.String({minLength:20,maxLength:900,description:'What you would say if there were no picture: the answer to his question in one to three sentences, in his language, with the numbers of your sources as [1]. He reads it above the picture, so do not say it again in your last message'})}),
    async execute(_id:string,{name}:{name:string},signal:AbortSignal|undefined,onUpdate:any){
      const job=jobs.get(name); if(!job)throw Error(`No plate named ${name} is ordered. Ordered: ${[...jobs.keys()].join(', ')||'none'}`)
      const shape=job.order.shape??'4:3'
      const tell=(step:Step)=>onUpdate?.({content:[{type:'text',text:step}],details:{plate:name,step,shape}})
      tell(job.step); job.listeners.add(tell)
      const stop=()=>job.abort.abort(); signal?.addEventListener('abort',stop,{once:true})
      const out=await job.done.finally(()=>{ job.listeners.delete(tell); signal?.removeEventListener('abort',stop) })
      jobs.delete(name)
      if(!out.ok){
        const next='Do not order the same again, and do not draw the body, animal or plant yourself in its place: a home-made one is worse than none. A page may still show what needs no anatomy, such as the course over time, amounts or a comparison, or a real picture (space action picture, then photo). Otherwise answer in words, and begin your last message with a line with only <!--more-->, since he has read the short answer.'
        const say=out.reason==='limit'?`The limit for painting is reached for now. Say so in one short sentence, once in this chat. ${next}`:out.reason==='refused'?`The judge let no version through. Still wrong: ${out.why}\n${next} The app tells him that no picture was good enough.`:`It could not be painted: ${out.why}\n${next}`
        return {content:[{type:'text',text:say}],details:{plate:name,step:'none',reason:out.reason}}
      }
      const {plate}=out, keep=(n:string,i:Image)=>pictures.keep(n,Buffer.from(i.data,'base64')), first=await keep(name,plate.image)
      const states=await Promise.all(plate.states.map(async s=>s.image?{name:s.name,...await keep(`${name}-${s.name}`,s.image)}:{name:s.name,refused:s.refused}))
      return {content:[{type:'text',text:`Checked and good. In your page: <img src="pictures/${first.file}"> (${first.width} × ${first.height}, its ground is exactly ${first.ground}).`+states.map(s=>'file' in s?`\nState ${s.name}: pictures/${s.file}, same size, lies exactly over the first.`:`\nState ${s.name} was refused, say it in words: ${s.refused}`).join('')
        +`\nPlaces of the parts, from 0 to 1 of width and height: ${JSON.stringify(plate.anchors)}`+(plate.asides.length?`\nWhat is simplified, say it if it matters: ${plate.asides.join(' ')}`:'')},plate.image],
        details:{plate:name,step:'ready',shape,picture:first,states:states.filter(s=>'file' in s)}}
    },
  })
  pi.registerTool({
    name:'photo',label:'Photo',
    description:'Keeps a real picture for your page, from an address that a tool gave you in this chat, such as space action picture. Returns the file name for <img src>. Name its source in the page.',
    promptSnippet:'Keep a real picture that was found, for a page',
    parameters:Type.Object({name:Type.String({maxLength:60}),url:Type.String({maxLength:2000})}),
    async execute(_id:string,{name,url}:{name:string,url:string},signal:AbortSignal|undefined,_update:unknown,ctx:any){
      const found=(ctx.sessionManager.getBranch() as any[]).some(e=>e?.message?.role==='toolResult'&&JSON.stringify(e.message.content).includes(JSON.stringify(url).slice(1,-1)))
      if(!found||!/^https:\/\/[^/@:]+\.[a-z]{2,}(\/|$)/i.test(url))throw Error('Only an https address that a tool returned in this chat')
      const r=await fetch(url,{signal:AbortSignal.any([AbortSignal.timeout(20_000),...(signal?[signal]:[])]),headers:{'user-agent':'PiResearch/1.0 (personal use)',accept:'image/*'}})
      if(!r.ok||!/^image\/(jpeg|png|webp|gif|avif)/.test(r.headers.get('content-type')??''))throw Error('There is no picture at this address')
      const bytes=Buffer.from(await r.arrayBuffer()); if(bytes.length>15_000_000)throw Error('The picture is too large')
      const jpeg=await pictures.jpeg(bytes), kept=await pictures.keep(name,jpeg)
      return {content:[{type:'text',text:`In your page: <img src="pictures/${kept.file}"> (${kept.width} × ${kept.height}). Look at it before you use it, and name its source.`},{type:'image',data:jpeg.toString('base64'),mimeType:'image/jpeg'}],details:{picture:kept}}
    },
  })
  // The app asks for a picture of a page as it asks for one of a small app.
  pi.events.on('a2ui:call',(req:any)=>{
    if(req?.name!=='pagePicture'||typeof req.callId!=='string')return
    req.claimed=true
    void pictures.load(req.args?.file).then(value=>pi.events.emit('a2ui:result',value?{callId:req.callId,value}:{callId:req.callId,error:'There is no such picture'}))
  })
}
