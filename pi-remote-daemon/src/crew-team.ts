// The owner's changes to the assistant's team (openspec assistant-team D1, D2): the words of each member with a history,
// who gets work, and how it is handed out. The roster itself is read by crew-roster.ts.
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, readdirSync, renameSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { z } from 'zod'
import { artworkDir, artworkName, readArtwork, readPrivateText, writePrivateText } from './agent-config.ts'
import { load, save, type AssistantSettings } from './assistant.ts'
import { crewDir, member, pronounsOf, readRoster, readTeam, teamFile, type Member, type Pronouns } from './crew-roster.ts'
import { locked } from './library-state.ts'

export class TeamRefused extends Error {}
/** The words were changed since the phone read them. */
export class TeamMoved extends TeamRefused {}
const refuse=(why:string)=>new TeamRefused(why)

export const TEXT_MOST=8000
/** Marks that change how a text looks without being seen: the owner could not read what he agrees to. */
const UNSEEN=/[\u200b\u200e\u200f\u202a-\u202e\u2060\u2066-\u2069\ufeff\u{e0000}-\u{e007f}\u0000-\u0008\u000b-\u001f\u007f]/u
export const wordsShape=z.object({name:member.shape.name,role:member.shape.role,when:member.shape.when,text:z.string().trim().min(40).max(TEXT_MOST)}).strict()
  .refine(w=>!UNSEEN.test(Object.values(w).join('')),'invisible characters')
export type Words=z.infer<typeof wordsShape>
const version=z.object({at:z.number(),name:z.string(),role:z.string(),when:z.string(),text:z.string()})
const KEPT=20

/** Edits are exact passages, each once in the text. An empty `old` adds at the end. Null when one does not fit. */
export function applied(text:string,edits:{old:string,new:string}[]):string|null{
  for(const e of edits){
    if(!e.old){ text=text.replace(/\n*$/,'\n')+e.new.replace(/\n*$/,'\n'); continue }
    const i=text.indexOf(e.old)
    if(i<0||text.indexOf(e.old,i+1)>=0)return null
    text=text.slice(0,i)+e.new+text.slice(i+e.old.length)
  }
  return text
}
export const baseOf=(w:Words)=>createHash('sha256').update(JSON.stringify([w.name,w.role,w.when,w.text.trim()])).digest('hex').slice(0,16)

export type TeamMember={id:string,name:string,role:string,when:string,text:string,base:string,on:boolean,model:string|null,artwork:string|null,pronouns:Pronouns,undo:boolean,notes:{at:string,fact:string}[]}

export class Team {
  private readonly own:AssistantSettings
  /** Where the artwork is. */
  private readonly files:string
  private readonly changed:()=>void
  constructor(own:AssistantSettings,files:string,changed:()=>void){ this.own=own; this.files=files; this.changed=changed }
  private path(...p:string[]){ return join(crewDir(this.own),...p) }
  private get roster(){ return this.path('crew.json') }
  private find(id:string){ const m=readRoster(this.own).find(m=>m.id===id); if(!m)throw refuse('There is no such specialist any more.'); return m }
  words(m:Member):Words{ return {name:m.name,role:m.role,when:m.when,text:(readPrivateText(this.path(m.id+'.md'))??'').trim()} }
  private versions(id:string){ return load(this.path('versions',id+'.json'),z.array(version),[]) }
  private notebook(id:string){ return this.path(id,'notebook.jsonl') }
  private notes(id:string){
    try { return readFileSync(this.notebook(id),'utf8').split('\n').flatMap(l=>{ try { const {at,fact}=JSON.parse(l); return typeof fact==='string'?[{at:String(at??''),fact}]:[] } catch { return [] } }).reverse() } catch { return [] }
  }
  view(){
    const team=readTeam(this.own), members=readRoster(this.own)
    return {members:members.map((m):TeamMember=>{ const w=this.words(m); return {id:m.id,...w,base:baseOf(w),on:!team.off.includes(m.id),model:m.model??null,
      artwork:readArtwork(this.files,artworkDir(this.files,m.id))?.version??null,pronouns:pronounsOf(this.own,m.id),undo:this.versions(m.id).length>0,notes:this.notes(m.id)} }),
    suggest:team.suggest,atOnce:team.atOnce,looks:this.looks(members)}
  }
  /** Characters that nobody has. */
  private looks(members:Member[]){
    try { return readdirSync(artworkDir(this.files)).filter(n=>artworkName.safeParse(n).success&&n!=='before-crew'&&!members.some(m=>m.id===n)).sort()
      .flatMap(id=>{ const version=readArtwork(this.files,artworkDir(this.files,id))?.version; return version?[{id,artwork:version}]:[] }) } catch { return [] }
  }
  private change<T>(work:()=>T):T{ const out=locked(this.roster,work); this.changed(); return out }
  private write(members:Member[]){ save(this.roster,{members}) }

  settings(to:{suggest?:boolean,atOnce?:number}){ this.change(()=>save(teamFile(this.own),{...readTeam(this.own),...to})) }
  /** What needs no history: he sees at once what it was. */
  set(id:string,to:{on?:boolean,model?:string|null,pronouns?:Pronouns}){
    this.change(()=>{
      const m=this.find(id), team=readTeam(this.own)
      if(to.on!==undefined||to.pronouns)save(teamFile(this.own),{...team,...(to.on===undefined?{}:{off:[...team.off.filter(x=>x!==id),...(to.on?[]:[id])]}),...(to.pronouns?{pronouns:{...team.pronouns,[id]:to.pronouns}}:{})})
      if(to.model!==undefined){ const {model:_m,thinking:_t,...rest}=m; this.write(readRoster(this.own).map(x=>x.id===id?{...rest,...(to.model?{model:to.model}:{})}:x)) }
    })
  }
  /** New words, made from those with this [base]. */
  reword(id:string,base:string,to:Partial<Words>){
    this.change(()=>{
      const m=this.find(id), now=this.words(m)
      if(baseOf(now)!==base)throw new TeamMoved('It was changed meanwhile.')
      const next=this.checked({...now,...to})
      if(baseOf(next)===base)return
      save(this.path('versions',id+'.json'),[...this.versions(id),{at:Date.now(),...now}].slice(-KEPT))
      this.put(m,next)
    })
  }
  /** What the assistant changed after the owner's yes (openspec amend-crew-instructions D2). [back]: it is taken back. */
  amend(id:string,from:string|null,to:string|null,back=false){
    this.change(()=>{
      const m=this.find(id), file=this.path(id+'.md')
      if(to===null||readPrivateText(file)!==from)throw new TeamMoved('It was changed meanwhile.')
      const all=this.versions(id)
      if(!back)save(this.path('versions',id+'.json'),[...all,{at:Date.now(),...this.words(m)}].slice(-KEPT))
      else if(all.at(-1)?.text===to.trim())save(this.path('versions',id+'.json'),all.slice(0,-1))
      writePrivateText(file,to)
    })
  }
  /** Why [text] cannot be the words of [id], or null. */
  unfit(id:string,text:string){ try { this.checked({...this.words(this.find(id)),text}); return null } catch(e){ return (e as Error).message } }
  undo(id:string){
    this.change(()=>{
      const m=this.find(id), all=this.versions(id), last=all.at(-1)
      if(!last)throw refuse('There is nothing to undo.')
      const {at:_at,...words}=last
      this.put(m,words); save(this.path('versions',id+'.json'),all.slice(0,-1))
    })
  }
  /** What [next] takes away and adds, by lines, as the owner reads it. */
  compare(id:string,next:Words):{where:'role'|'when'|'text',removed:string[],added:string[]}[]{
    const now=this.words(this.find(id))
    return (['role','when','text'] as const).flatMap(where=>{
      const lines=(s:string)=>s.split('\n').map(l=>l.trim()).filter(Boolean), a=lines(now[where]), b=lines(next[where])
      const removed=a.filter(l=>!b.includes(l)), added=b.filter(l=>!a.includes(l))
      return removed.length||added.length?[{where,removed,added}]:[]
    })
  }
  checked(w:Words):Words{
    const r=wordsShape.safeParse(w)
    if(!r.success)throw refuse('This cannot be used: '+r.error.issues.slice(0,3).map(i=>`${i.path.join('.')||'text'}: ${i.message}`).join('; '))
    return r.data
  }
  private put(m:Member,w:Words){
    // The instructions first: a member without them does not exist.
    writePrivateText(this.path(m.id+'.md'),w.text.trim()+'\n')
    const members=readRoster(this.own), next={...m,name:w.name,role:w.role,when:w.when}
    this.write(members.some(x=>x.id===m.id)?members.map(x=>x.id===m.id?next:x):[...members,next])
  }
  add(look:string|null,w:Words,pronouns:Pronouns='he'){
    return this.change(()=>{
      const members=readRoster(this.own), words=this.checked(w)
      if(members.length>=12)throw refuse('There is room for twelve.')
      if(look&&!this.looks(members).some(l=>l.id===look))throw refuse('Somebody has this character already.')
      const slug=words.name.normalize('NFKD').replace(/\p{M}/gu,'').toLowerCase().replace(/[^a-z0-9]+/g,'-').replace(/^[^a-z]+|-+$/g,'').slice(0,24)||'specialist'
      let id=look??slug
      // An earlier one's notes and conversations are not the new one's.
      for(let n=2;!look&&(members.some(m=>m.id===id)||this.left(id).length);n++)id=`${slug}-${n}`
      if(look&&this.left(id).length)this.aside(id)
      this.put({id,name:words.name,role:words.role,when:words.when},words)
      const team=readTeam(this.own); if(team.off.includes(id)||pronouns!==(team.pronouns?.[id]??'he'))save(teamFile(this.own),{...team,off:team.off.filter(x=>x!==id),pronouns:{...team.pronouns,[id]:pronouns}})
      return id
    })
  }
  /** What an earlier one with this id has left. */
  private left(id:string){ return [id+'.md',id+'.cards.md',id,join('versions',id+'.json')].filter(f=>existsSync(this.path(f))) }
  private aside(id:string){
    const to=this.path('removed',`${id}-${Date.now()}`); mkdirSync(to,{recursive:true,mode:0o700})
    for(const f of this.left(id))renameSync(this.path(f),join(to,f.split('/').at(-1)!))
  }
  /** Nothing is deleted. Its conversations stay readable, so its folder is only moved when somebody new takes its character. */
  remove(id:string){
    this.change(()=>{
      const m=this.find(id), members=readRoster(this.own)
      if(members.length<2)throw refuse('One has to stay. Switch it off instead.')
      save(this.path('versions',id+'.json'),[...this.versions(id),{at:Date.now(),...this.words(m)}].slice(-KEPT))
      this.write(members.filter(x=>x.id!==id))
    })
  }
  forget(id:string,note:{at:string,fact:string}){
    this.find(id)
    locked(this.notebook(id),()=>{
      const lines=readFileSync(this.notebook(id),'utf8').split('\n').filter(l=>{ try { const n=JSON.parse(l); return !(n.fact===note.fact&&String(n.at??'')===note.at) } catch { return !!l.trim() } })
      writePrivateText(this.notebook(id),lines.length?lines.join('\n')+'\n':'')
    })
  }
}
/** Changes with everything that the assistant is told about the team when his process starts. */
export const told=(own:AssistantSettings,router:string)=>{
  const team=readTeam(own), members=readRoster(own).filter(m=>!team.off.includes(m.id)).map(({id,name,role,when})=>({id,name,role,when,pronouns:team.pronouns?.[id]??'he'}))
  return members.length?{PI_STUDIO_CREW_ROSTER:JSON.stringify(members),PI_STUDIO_CREW_ROUTER:team.suggest?router:'off'}:{} as Record<string,string>
}
/** When the roster or the settings were written last. */
export const touched=(own:AssistantSettings)=>Math.max(...[join(crewDir(own),'crew.json'),teamFile(own)].map(f=>{ try { return statSync(f).mtimeMs } catch { return 0 } }))
