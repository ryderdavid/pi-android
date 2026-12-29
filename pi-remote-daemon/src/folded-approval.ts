// An approval that is short and unfolds (openspec short-handoff-card). The app draws it from these parts; an older one
// goes on drawing the title, facts and body beside it.
export type FoldedPart={title:string,/** What is in it, said while it is folded. */ hint:string,text:string,/** Drawn letter for letter, not as markdown. */ exact?:true,open?:true}
export type Folded={name:string,place:string,summary:string,/** Never in a fold. */ note?:string,parts:FoldedPart[]}

const short=(s:string,n:number)=>{ const t=s.replace(/\s+/g,' ').trim(); return t.length>n?t.slice(0,n-1).trimEnd()+'…':t }
const plain=(line:string)=>line.replace(/^\s*(?:#{1,6}|[-*+]|\d+[.)]|>)\s+/,'').replace(/[*_`]/g,'').trim()
const some=(n:number,one:string,more=one+'s')=>`${n} ${n===1?one:more}`

/** Its headings, or how it begins. */
export function saysProblem(text:string){
  const heads=[...text.matchAll(/^#{1,6}\s+(.+)$/gm)].map(m=>plain(m[1])).filter(Boolean)
  return short(heads.length>1?heads.slice(0,4).join(', '):plain(text.split('\n').find(l=>l.trim()&&!/^#/.test(l))??text),90)
}
export function saysDone(text:string){
  const points=text.match(/^\s*(?:[-*+]|\d+[.)])\s+\S/gm)?.length??0
  return points>1?`${points} points to check`:short(plain(text.split('\n').find(l=>l.trim())??text),90)
}
/** A card in it would be drawn as a live one, and a picture would be fetched: both stay text. */
export const inert=(text:string)=>text.replace(/^([ \t>]*(?:`{3,}|~{3,}))[ \t]*[^\s`].*$/gm,'$1').replace(/!\[/g,'[').replace(/<(?=[a-z!/])/gi,'\\<')
const KIND:Record<string,string>={mail:'mail',web:'web page',note:'note',log:'log',error:'error',card:'card',other:'text'}
const CODE=new Set(['log','error','card'])
const fenced=(text:string)=>{ const run='`'.repeat(Math.max(3,...[...text.matchAll(/`+/g)].map(m=>m[0].length+1))); return `${run}\n${text}\n${run}` }
export function evidencePart(evidence:{source:string,text:string}[]):FoldedPart[]{
  if(!evidence.length)return []
  const kinds=[...new Set(evidence.map(e=>KIND[e.source]??'text'))]
  return [{title:'Evidence',hint:`${some(evidence.length,'piece')}: ${kinds.join(', ')}`,
    text:evidence.map(e=>{ const kind=KIND[e.source]??'text'; return `**${kind[0].toUpperCase()+kind.slice(1)}**\n\n${CODE.has(e.source)?fenced(e.text):inert(e.text).split('\n').map(l=>'> '+l).join('\n')}` }).join('\n\n')}]
}
/** [message]: what the session gets, from the first letter to the last. */
export function foldedHandoff(s:{name?:string,title:string,project:string,gist?:string,problem:string,done_when:string,evidence:{source:string,text:string}[]},message:string,note:string):Folded{
  return {name:s.name??s.title,place:`Coding session in ${s.project}`,summary:s.gist??(s.name?s.title:''),note,parts:[
    {title:'The problem',hint:saysProblem(s.problem),text:inert(s.problem)},{title:'Done when',hint:saysDone(s.done_when),text:inert(s.done_when)},...evidencePart(s.evidence),
    {title:'Exact text Coding gets',hint:`${message.length.toLocaleString('en-US')} characters, with its working rules`,text:message,exact:true}]}
}
/** A change of what somebody is told. A short one is open from the start. */
export function foldedChange(name:string,place:string,why:string,diff:string,note?:string):Folded{
  const count=(sign:string)=>diff.split('\n').filter(l=>l.startsWith(sign)).length, added=count('Added: '), removed=count('Removed: ')
  const hint=added+removed?[added&&some(added,'line')+' added',removed&&some(removed,'line')+' removed'].filter(Boolean).join(', '):some(diff.split('\n').length,'setting')
  return {name,place,summary:why,...(note?{note}:{}),parts:[{title:'Exact change',hint,text:diff,exact:true,...(diff.length<600&&diff.split('\n').length<=8?{open:true as const}:{})}]}
}
