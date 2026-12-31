// "Save to notes" in Research (openspec add-research-tab, tasks 5.2): the last question and its answer as a page of the owner's vault.
import { copyFile, mkdir, readFile, readdir, realpath, rename, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { PAGE, answerOf } from './research.ts'

type Message={role?:string,content?:unknown}
const text=(m:Message)=>typeof m.content==='string'?m.content:(Array.isArray(m.content)?m.content:[]).filter((c:any)=>c?.type==='text').map((c:any)=>c.text).join('\n')
/** Asks that lean on what stands before them are no title and no question of their own. */
const LEANS=/^(go deeper|give me a second opinion|再深入|对上面的回答)/i

/** Cards are drawn by the app only, so what they hold is written out: sources as a list, tables as tables, the rest as its title. */
export function readable(answer:string):string{
  // A page works in the app only. What it says in pictures stays: its painted plates and photos.
  return answer.replace(PAGE,page=>[...new Set([...page.matchAll(/src=["']pictures\/([a-z0-9][a-z0-9-]{0,70}\.jpg)["']/g)].map(m=>`![[${m[1]}]]`))].join('\n\n')).replace(/^(`{3,})(pi-ui|a2ui)[^\n]*\n([\s\S]*?)^\1\s*$/gm,(_all,_fence,kind,body)=>{
    if(kind==='a2ui')return ''
    let card:any
    try { card=JSON.parse(body) } catch { return '' }
    const cell=(v:unknown)=>String(v??'').replace(/\|/g,'\\|').replace(/\n/g,' ')
    if(card.type==='sources'&&Array.isArray(card.items))return '## Sources\n\n'+card.items.map((s:any)=>`${s.n}. ${/^https?:/.test(s.ref??'')?`[${s.title}](${s.ref})`:/\.md$/.test(s.ref??'')?`[[${s.ref.replace(/\.md$/,'')}|${s.title}]]`:s.title}${s.excerpt?` – ${String(s.excerpt).replace(/\n/g,' ')}`:''}`).join('\n')+'\n'
    if(card.type==='comparison'&&Array.isArray(card.columns)&&Array.isArray(card.rows))return `${card.title?`**${card.title}**\n\n`:''}| | ${card.columns.map(cell).join(' | ')} |\n|${' --- |'.repeat(card.columns.length+1)}\n${card.rows.map((r:any)=>`| ${(Array.isArray(r)?r.flat():[r]).map(cell).join(' | ')} |`).join('\n')}\n`
    if(card.type==='chart'&&Array.isArray(card.points))return `${card.title?`**${card.title}**\n\n`:''}${card.points.map((p:any)=>`- ${p.label}: ${p.value}${card.unit?' '+card.unit:''}`).join('\n')}\n`
    return ''
  }).replace(/<!--\/?more-->/g,'').replace(/\n{3,}/g,'\n\n').trim()
}

/** The last answer that is there, with the question it belongs to. Null: nothing has been answered yet. */
export function lastAnswer(messages:Message[]):{question:string,answer:string}|null{
  const last=answerOf(messages)
  if(!last)return null
  const asked=messages.slice(0,last.at).filter(m=>m.role==='user').map(m=>text(m).trim()).filter(Boolean)
  return {question:asked.findLast(q=>!LEANS.test(q))??asked.at(-1)??'',answer:last.text}
}

const fileName=(title:string)=>title.replace(/[\\/:*?"<>|#^[\]\u0000-\u001f]+/g,' ').replace(/\s+/g,' ').trim().slice(0,80).trim().replace(/^\.+/,'')||'Question'

/** Writes the page. One chat has one page: saving it again brings that up to date, and a page of anything else is never touched. */
export async function saveNote(vault:string,chat:{id:string,title:string,question:string,answer:string},now=new Date(),pictures?:string):Promise<string>{
  const root=await realpath(vault), folder=join('Resources','Research'), dir=join(root,folder)
  await mkdir(dir,{recursive:true})
  if(!(await realpath(dir)).startsWith(root+'/'))throw Error('The folder for research is outside the vault')
  const mark=`pi_chat: ${chat.id}`
  let name:string|null=null
  for(const file of await readdir(dir))if(file.endsWith('.md')&&(await readFile(join(dir,file),'utf8').catch(()=>'')).slice(0,600).split('\n').includes(mark)){ name=file; break }
  const p=(n:number)=>String(n).padStart(2,'0'), day=`${now.getFullYear()}-${p(now.getMonth()+1)}-${p(now.getDate())}`
  const page=`---\ncreated: ${day}\nsource: Pi Research\n${mark}\n---\n# ${chat.title.replace(/\s+/g,' ').trim()}\n\n> ${chat.question.split('\n').join('\n> ')}\n\n${readable(chat.answer)}\n`
  if(!name){
    const taken=new Set((await readdir(dir)).map(f=>f.toLowerCase())), base=`${day} - ${fileName(chat.title)}`
    for(let n=1;;n++){ name=n===1?base+'.md':`${base} ${n}.md`; if(!taken.has(name.toLowerCase()))break }
  }
  if(pictures)for(const [,file] of page.matchAll(/!\[\[([a-z0-9][a-z0-9-]{0,70}\.jpg)\]\]/g)){ const to=join(dir,'pictures'); await mkdir(to,{recursive:true}); await copyFile(join(pictures,file),join(to,file)).catch(()=>{}) }
  const temp=join(dir,'.'+name+'.tmp')
  await writeFile(temp,page); await rename(temp,join(dir,name))
  return join(folder,name)
}
