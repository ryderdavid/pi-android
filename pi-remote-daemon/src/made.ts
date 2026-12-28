// What the assistant and his specialists made for the owner (openspec made-things-gallery). It only reads what is there:
// his spaces and his chat files, also those of cleared conversations. What the owner does with a thing is kept beside it.
import { closeSync, existsSync, openSync, readFileSync, readSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { z } from 'zod'
import { mendCards } from './agent-cards.ts'
import { contentText, load, save } from './assistant.ts'
import { REPORT } from './crew-roster.ts'
import { RakazoError } from './rakazo.ts'

export type MadeType='space'|'report'|'card'
/** [rev] names its present state, for a picture of it. [message]: where it came up last, if that is in the present conversation. */
export type MadeThing={key:string,type:MadeType,name:string,title:string,by:string,made:number,changed:number,rev:string,pinned?:true,archived?:true,message?:string}
type Thread={id:string,who:string,title:string}
type Found={key:string,type:'report'|'card',title:string,at:number,text:string,entry:string}
/** One chat file as far as it was read. */
type Read={size:number,found:Found[],spaces:Map<string,string>}

/** Cards that show something. All others ask, or end with the moment. */
const SHOWS=new Set(['Comparison','Chart','Flow','Sketch','Brief','DecisionMatrix','Timeline','Entity','Briefing','Canvas','Places','DayOut','Trip','Watching','Waiting','Deadline','BuyCheck','Offers','FamilyWeek','Proof',
  'comparison','chart','flow','sketch','brief'])
const FENCE=/```(a2ui|pi-ui)[ \t]*\n([\s\S]*?)\n[ \t]*```(?=\s|$)/g
const SPACE_SURFACE=/^space-([a-z0-9][a-z0-9-]*)-\d+$/, ELEMENT_SURFACE=/^element-([a-z0-9]{8})-/
const spaceShape=z.object({id:z.string(),title:z.string(),rev:z.number(),created:z.string(),updated:z.string(),archived:z.boolean().optional()})
const markShape=z.object({name:z.string().optional(),pinned:z.boolean().optional(),archived:z.boolean().optional()})
type Mark=z.infer<typeof markShape>

const ARTICLE=/^(the|a|an|your|my|our)\s+(?=\S)/i
const SMALL=/^(a|an|and|as|at|by|for|from|in|into|is|of|on|or|the|to|vs|with|your|my|our|&|-|–|—)$/i
/** At most three words of [title], as the owner would call it. */
export function shortName(title:string):string{
  const plain=title.replace(/[*_`#]/g,'').replace(/\s+/g,' ').trim()
  const head=plain.split(/\s*[:;,(|–—]\s*|\s+-\s+|[.!?](?:\s|$)/).find(p=>/[\p{L}\p{N}]/u.test(p))??plain
  const words=(head.replace(ARTICLE,'')||head).split(' ').slice(0,3)
  while(words.length>1&&SMALL.test(words.at(-1)!))words.pop()
  const name=words.join(' ')
  // A language without spaces, or one very long word.
  const short=[...name].length>28?[...name].slice(0,27).join('')+'…':name
  return short.charAt(0).toUpperCase()+short.slice(1)
}
/** "WeekAgenda" as words. */
const spelled=(name:string)=>{ const s=name.replace(/([a-z0-9])([A-Z])/g,'$1 $2').toLowerCase(); return s.charAt(0).toUpperCase()+s.slice(1) }
const json=(s:string)=>{ try { return JSON.parse(s) } catch { return null } }
const text=(file:string)=>{ try { return readFileSync(file,'utf8') } catch { return '' } }
const firstLine=(s:string)=>s.split('\n').map(l=>l.replace(/^[\s#>*-]+/,'').trim()).find(l=>/[\p{L}\p{N}]/u.test(l))??'Report'

/** The cards of one message that count, and the spaces it shows. */
export function cardsIn(said:string,names:{element(id:string):string|null,routine(id:string):string|null}){
  const cards:{key:string,title:string,text:string}[]=[], spaces:string[]=[]
  for(const [whole,kind,body] of mendCards(said).matchAll(FENCE)){
    if(kind==='pi-ui'){
      const o=json(body)
      if(SHOWS.has(o?.type)){ const title=String(o.title||spelled(o.type)); cards.push({key:`card:${o.type}:${title.toLowerCase()}`.slice(0,300),title,text:whole}) }
      continue
    }
    const made=body.split('\n').map(json).find(o=>o?.createSurface)?.createSurface, id=String(made?.surfaceId??'')
    const space=SPACE_SURFACE.exec(id)?.[1]
    if(space){ spaces.push(space); continue }
    const element=ELEMENT_SURFACE.exec(id)?.[1], called=element&&names.element(element)
    if(called){ cards.push({key:'element:'+called,title:spelled(called),text:whole}); continue }
    const root=Array.isArray(made?.components)?made.components.find((c:any)=>c?.id==='root'):null
    if(!SHOWS.has(root?.component))continue
    const path=typeof root.title?.['@path']==='string'?root.title['@path'].slice(1):null
    const routine=typeof root.routine==='string'?root.routine:null
    const title=String((routine&&names.routine(routine))||(typeof root.title==='string'&&root.title)||(path&&made.dataModel?.[path])||spelled(root.component))
    cards.push({key:(routine?'routine:'+routine:`card:${root.component}:${title.toLowerCase()}`).slice(0,300),title,text:whole})
  }
  return {cards,spaces}
}

export class Made {
  private readonly o:{dir():string,name():string,file():string|undefined,members():{id:string,name:string}[],threads():Thread[]}
  private readonly files=new Map<string,Read>()
  constructor(o:Made['o']){ this.o=o }

  private get store(){ return join(this.o.dir(),'assistant','made.json') }
  private marks():Record<string,Mark>{ return load(this.store,z.record(z.string(),markShape),{}) }
  private element=(id:string)=>{ const name=json(text(join(this.o.dir(),'elements','cards',id+'.json')))?.element; return typeof name==='string'?name:null }
  private routine=(id:string)=>{ const all=json(text(join(this.o.dir(),'routines','routines.json'))), r=Array.isArray(all)?all.find((x:any)=>x?.id===id):null; return r?String(r.title):null }

  private take(line:string,read:Read){
    // Most lines are long tool results: only those that can hold something are read.
    if(!line.includes('```')&&!line.includes(REPORT))return
    const e=json(line)
    if(e?.type==='custom_message'&&e.customType===REPORT){
      const said=contentText(e.content), body=said.slice(said.indexOf('\n')+1).trim()
      if(body&&e.details?.crew)read.found.push({key:'report:'+e.details.crew,type:'report',title:'',at:Date.parse(e.timestamp)||0,text:mendCards(body),entry:e.id})
      return
    }
    if(e?.type!=='message'||e.message?.role!=='assistant')return
    const at=Number(e.message.timestamp)||Date.parse(e.timestamp)||0
    const {cards,spaces}=cardsIn(contentText(e.message.content),{element:this.element,routine:this.routine})
    for(const c of cards)read.found.push({...c,type:'card',at,entry:e.id})
    for(const s of spaces)read.spaces.set(s,e.id)
  }
  /** Reads on from where the last look ended: a chat file only grows. */
  private read(file:string):Read{
    const size=statSync(file).size
    let read=this.files.get(file)
    if(!read||size<read.size)this.files.set(file,read={size:0,found:[],spaces:new Map()})
    if(size>read.size){
      const part=Buffer.alloc(size-read.size), handle=openSync(file,'r')
      try { readSync(handle,part,0,part.length,read.size) } finally { closeSync(handle) }
      // Only whole lines: the last one may still be written.
      const end=part.lastIndexOf(10)+1
      for(const line of part.subarray(0,end).toString('utf8').split('\n'))this.take(line,read)
      read.size+=end
    }
    return read
  }
  private chats(){
    const root=join(this.o.dir(),'sessions')
    return existsSync(root)?readdirSync(root,{recursive:true,encoding:'utf8'}).filter(f=>f.endsWith('.jsonl')).map(f=>join(root,f)).sort():[]
  }
  private spaces(){
    const root=join(this.o.dir(),'spaces')
    return existsSync(root)?readdirSync(root).flatMap(id=>{ const s=spaceShape.safeParse(json(text(join(root,id,'space.json')))); return s.success&&s.data.id===id?[s.data]:[] }):[]
  }

  private all(){
    const now=this.o.file(), texts=new Map<string,Found>(), first=new Map<string,number>(), here=new Map<string,string>()
    for(const file of this.chats()){
      const {found,spaces}=this.read(file)
      for(const f of found){
        const last=texts.get(f.key)
        if(!last||f.at>=last.at)texts.set(f.key,f)
        first.set(f.key,Math.min(first.get(f.key)??Infinity,f.at))
        if(file===now)here.set(f.key,f.entry)
      }
      if(file===now)for(const [id,entry] of spaces)here.set('space:'+id,entry)
    }
    const marks=this.marks(), him=this.o.name(), members=new Map(this.o.members().map(m=>[m.id,m.name])), threads=new Map(this.o.threads().map(t=>[t.id,t]))
    const finish=(t:Omit<MadeThing,'name'>,gone=false):MadeThing=>{
      const mark=marks[t.key]??{}, message=here.get(t.key)
      return {...t,name:mark.name??shortName(t.title),...(mark.pinned?{pinned:true as const}:{}),...((mark.archived??gone)?{archived:true as const}:{}),...(message?{message}:{})}
    }
    const things=this.spaces().map(s=>finish({key:'space:'+s.id,type:'space',title:s.title,by:him,made:Date.parse(s.created)||0,changed:Date.parse(s.updated)||0,rev:String(s.rev)},s.archived))
    for(const [key,f] of texts){
      const thread=f.type==='report'?threads.get(key.slice(7)):undefined
      const title=f.type==='report'?thread?.title||firstLine(f.text):f.title
      things.push(finish({key,type:f.type,title,by:(thread&&members.get(thread.who))||him,made:first.get(key)!,changed:f.at,rev:f.entry}))
    }
    return {things:things.sort((a,b)=>b.changed-a.changed),texts}
  }
  /** Everything, or with [q] what has all of its words in its name, its title or itself. */
  list(q=''):{items:MadeThing[]}{
    const {things,texts}=this.all(), words=q.toLowerCase().split(/\s+/).filter(Boolean)
    return {items:!words.length?things:things.filter(t=>{
      const inside=t.type==='space'?text(join(this.o.dir(),'spaces',t.key.slice(6),'data.json')):texts.get(t.key)?.text??''
      const hay=`${t.name} ${t.title} ${t.by} ${inside}`.toLowerCase()
      return words.every(w=>hay.includes(w))
    })}
  }
  /** A card with its fence, or a report as it was written. */
  text(key:string){
    const f=this.all().texts.get(key)
    if(!f)throw new RakazoError(404,'gone')
    return {text:f.text}
  }
  mark(key:string,change:Mark):{item:MadeThing}{
    if(!this.all().things.some(t=>t.key===key))throw new RakazoError(404,'gone')
    const marks=this.marks(), next:Mark={...marks[key],...change}
    // An empty name is the one it had by itself.
    if(change.name!==undefined&&!change.name.trim())delete next.name
    save(this.store,{...marks,[key]:next})
    return {item:this.all().things.find(t=>t.key===key)!}
  }
}
