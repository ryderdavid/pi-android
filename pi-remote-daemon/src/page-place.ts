// Pages that tools made for an answer, and how they get into it: the tool keeps the page, Research writes [[page:name]], and the
// page takes its place when the message ends. So a page is written once, and the short answer stands before it is made.
type Said={role:string,content:any}
const MARK=/^[ \t]*\[\[page:([^\]\n]+)\]\][ \t]*$/gm, LEAST_ANSWER=60, TOOLS=['chart','page']

export class Pages {
  private readonly made=new Map<string,string>()
  private told=false
  keep(name:string,html:string){ this.made.set(name.trim(),html.trim()) }
  /** A new question. */
  begin(){ this.told=false }
  /** The message as he gets it, or null when nothing changes. */
  place(message:Said):Said|null{
    if(message?.role!=='assistant'||!Array.isArray(message.content))return null
    let changed=false
    const content=message.content.map((c:any)=>{
      if(c.type!=='text'||!c.text.includes('[[page:'))return c
      const text=c.text.replace(MARK,(_:string,name:string)=>{ const html=this.made.get(name.trim()); return html?'```page\n'+html+'\n```':'' }).replace(/^\n+/,'')
      if(text!==c.text)changed=true
      return {...c,text}
    })
    // The answer that came with the call stands before it, once for a question, unless he has read one already.
    const at=content.findIndex((c:any)=>c.type==='toolCall'), answer=content.find((c:any)=>c.type==='toolCall'&&TOOLS.includes(c.name)&&typeof c.arguments?.answer==='string')?.arguments.answer.trim()
    if(content.some((c:any)=>c.type==='text'&&c.text.trim().length>=LEAST_ANSWER))this.told=true
    else if(answer&&!this.told){ content.splice(at,0,{type:'text',text:answer}); this.told=changed=true }
    return changed?{...message,content}:null
  }
}
export function registerPages(pi:any,pages:Pages){
  pi.on('before_agent_start',(e:any)=>{ if(e?.messageType!=='custom')pages.begin() })
  pi.on('message_end',({message}:any)=>{ const m=pages.place(message); if(m)return {message:m} })
}
