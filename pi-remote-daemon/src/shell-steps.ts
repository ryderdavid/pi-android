// What a shell command runs, step by step (openspec assistant-fixes-himself D5). Not a shell: enough of its grammar to
// tell a program from a word in a note, and the file a step writes to from one it reads.

export type Step={
  /** The program and its arguments, without quotes, assignments and words such as `sudo`. */
  words:string[]
  /** Files that its output goes to. */
  writes:string[]
  /** What it is given with `<<`. */
  input:string
  /** The step as it is written, for the owner to read. */
  text:string
  /** Folders gone into before it, in this shell. */
  dirs:string[]
}
type Token={word:string,at:number,end:number}|{op:string,at:number,end:number}
class Unreadable extends Error {}

/** The end of `$(…)`, whose content begins at [from]. */
function closing(s:string,from:number){
  let depth=1
  for(let i=from;i<s.length;i++){
    const c=s[i]
    if(c==='\\')i++
    else if(c==="'"){ i=s.indexOf("'",i+1); if(i<0)throw new Unreadable() }
    else if(c==='"'){ for(i++;i<s.length&&s[i]!=='"';i++){ if(s[i]==='\\')i++; else if(s[i]==='$'&&s[i+1]==='(')i=closing(s,i+2) } if(i>=s.length)throw new Unreadable() }
    else if(c==='(')depth++
    else if(c===')'&&--depth===0)return i
  }
  throw new Unreadable()
}

/** [inner] gets every command that the shell runs to fill in a word. */
function tokens(s:string,vars:Map<string,string>,inner:(command:string)=>void){
  const out:(Token&{input?:string})[]=[]
  const waiting:{token:Token&{input?:string},end:string,tabs:boolean,plain:boolean}[]=[]
  let i=0
  /** What `$…` at [i] stands for; moves on behind it. An unknown one stays as it is. */
  const dollar=()=>{
    if(s[i+1]==='('&&s[i+2]==='('){ const end=s.indexOf('))',i); if(end<0)throw new Unreadable(); i=end+2; return '0' }
    if(s[i+1]==='('){ const end=closing(s,i+2); inner(s.slice(i+2,end)); i=end+1; return '$()' }
    const m=/^\$(?:\{(\w+)\}|(\w+))/.exec(s.slice(i,i+80))
    if(!m){ i++; return '$' }
    i+=m[0].length
    return vars.get(m[1]??m[2])??m[0]
  }
  const tick=()=>{ const end=s.indexOf('`',i+1); if(end<0)throw new Unreadable(); inner(s.slice(i+1,end)); i=end+1; return '$()' }
  while(i<s.length){
    const c=s[i], at=i
    if(c===' '||c==='\t'||c==='\r'){ i++; continue }
    if(c==='\\'&&s[i+1]==='\n'){ i+=2; continue }
    if(c==='#'){ while(i<s.length&&s[i]!=='\n')i++; continue }
    if(c==='\n'){
      i++; out.push({op:'\n',at,end:i})
      for(const w of waiting.splice(0)){
        const lines:string[]=[]
        for(;;){
          if(i>=s.length)break
          let end=s.indexOf('\n',i); if(end<0)end=s.length
          const line=s.slice(i,end); i=end+1
          if((w.tabs?line.replace(/^\t+/,''):line)===w.end)break
          lines.push(line)
        }
        w.token.input=lines.join('\n')
        // The shell fills in what stands in it, unless its mark is quoted.
        if(!w.plain)for(const m of w.token.input.matchAll(/\$\((?!\()/g))inner(w.token.input.slice(m.index+2,closing(w.token.input,m.index+2)))
      }
      continue
    }
    const op=/^(?:&&|\|\||;;|\|&|&>>?|\d*(?:<<<|<<-?|<>|>>|>\||[<>]&|[<>])|[;&|()])/.exec(s.slice(i,i+12))?.[0]
    // A digit before `>` belongs to it only at the beginning of a word, which this is.
    if(op){
      i+=op.length
      if((op==='<'||op==='>')&&s[i]==='('){ const end=closing(s,i+1); inner(s.slice(i+1,end)); i=end+1; out.push({word:'$()',at,end:i}); continue }
      out.push({op,at,end:i}); continue
    }
    let word='', quoted=false
    while(i<s.length&&!/[\s;&|()<>]/.test(s[i])){
      const d=s[i]
      if(d==='\\'){ if(s[i+1]!=='\n')word+=s[i+1]??''; i+=2; quoted=true }
      else if(d==="'"){ const end=s.indexOf("'",i+1); if(end<0)throw new Unreadable(); word+=s.slice(i+1,end); i=end+1; quoted=true }
      else if(d==='"'){
        quoted=true
        for(i++;s[i]!=='"';){
          if(i>=s.length)throw new Unreadable()
          if(s[i]==='\\'){ if(s[i+1]!=='\n')word+=/["\\$`]/.test(s[i+1]??'')?s[i+1]:'\\'+(s[i+1]??''); i+=2 }
          else if(s[i]==='$')word+=dollar(); else if(s[i]==='`')word+=tick(); else word+=s[i++]
        }
        i++
      } else if(d==='$'&&s[i+1]==="'"){ const end=s.indexOf("'",i+2); if(end<0)throw new Unreadable(); word+=s.slice(i+2,end); i=end+1; quoted=true }
      else if(d==='$')word+=dollar()
      else if(d==='`')word+=tick()
      else word+=s[i++]
    }
    const token:Token&{input?:string}={word,at,end:i}, before=out.at(-1)
    out.push(token)
    if(before&&'op' in before&&/^\d*<<-?$/.test(before.op))waiting.push({token,end:word,tabs:before.op.endsWith('-'),plain:quoted})
    const set=/^(\w+)=([\s\S]*)$/.exec(word)
    if(set&&(!before||('op' in before&&!/[<>]/.test(before.op))||('word' in before&&/^(?:export|local|\w+=[\s\S]*)$/.test(before.word))))vars.set(set[1],set[2])
  }
  return out
}

const KEYWORD=new Set(['if','then','else','elif','while','until','do','done','fi','!','{','}','time','esac'])
const BEFORE=new Set(['sudo','env','nohup','nice','command','exec','caffeinate','timeout','xargs','builtin','stdbuf'])
/** Without assignments and words that only introduce the program. */
function program(words:string[]){
  let i=0
  for(;i<words.length;i++){
    if(KEYWORD.has(words[i])||/^\w+=/.test(words[i])||words[i]==='export')continue
    if(!BEFORE.has(words[i]))break
    // Their own options, and the time that `timeout` takes.
    while(/^(?:-|\d+[smh]?$)/.test(words[i+1]??''))i++
  }
  return words.slice(i)
}

/** Every step, also those inside `$(…)` and `sh -c`. Null when the command cannot be read. */
export function steps(command:string,vars=new Map<string,string>(),dirs:string[]=[],depth=0):Step[]|null{
  if(depth>4)return null
  const out:Step[]=[]
  let unreadable=false, here=dirs
  const add=(text:string)=>{ const more=steps(text,new Map(vars),here,depth+1); if(more)out.push(...more); else unreadable=true }
  let all
  try { all=tokens(command,vars,add) } catch(e){ if(e instanceof Unreadable)return null; throw e }
  let words:string[]=[], writes:string[]=[], input='', from=-1, to=0
  const shells:string[][]=[]
  const flush=()=>{
    const run=program(words)
    if(run.length||writes.length){
      const text=command.slice(from,to)
      out.push({words:run,writes,input,text,dirs:here})
      const name=(run[0]??'').split('/').at(-1)!, args=run.slice(1)
      if(name==='cd'||name==='pushd'){ const dir=args.find(a=>!a.startsWith('-')); here=[...here,dir??'~'] }
      if(/^(?:ba|z|da|k)?sh$/.test(name)){
        const c=args.findIndex(a=>/^-\w*c\w*$/.test(a))
        if(c>=0)add(args[c+1]??''); else if(input&&!args.some(a=>!a.startsWith('-')))add(input)
      }
      if(name==='eval')add(args.join(' '))
      if(name==='ssh'){ const host=args.findIndex((a,i)=>!a.startsWith('-')&&!/^-[a-zA-Z]$/.test(args[i-1]??'')); if(host>=0)add(args.slice(host+1).join(' ')+(input?'\n'+input:'')) }
    }
    words=[]; writes=[]; input=''; from=-1
  }
  for(let i=0;i<all.length;i++){
    const t=all[i]
    if('word' in t){ if(from<0)from=t.at; to=t.end; words.push(t.word); continue }
    if(/[<>]/.test(t.op)){
      const file=all[i+1]
      if(from<0)from=t.at
      to=t.end
      if(file&&'word' in file){
        i++; to=file.end
        if(/<</.test(t.op))input+=file.input??(t.op.endsWith('<<<')?file.word:'')
        else if(/>/.test(t.op)&&!/^\d*>&$/.test(t.op))writes.push(file.word)
        else if(/^\d*>&$/.test(t.op)&&!/^(?:\d+|-)$/.test(file.word))writes.push(file.word)
      }
      continue
    }
    flush()
    if(t.op==='('){ shells.push(here) } else if(t.op===')')here=shells.pop()??here
  }
  flush()
  return unreadable?null:out
}
