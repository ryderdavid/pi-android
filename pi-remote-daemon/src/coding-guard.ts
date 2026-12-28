// The rules of a session that the owner's assistant opened (openspec assistant-fixes-himself D5): what binds the owner
// waits for him. It stops ordinary commands. A program can do what a command may not, so this is no wall.
import { readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { isAbsolute, resolve } from 'node:path'
import { repeats } from './outside.ts'

export type Ward={branch:string,cwd:string,public:boolean,/** What must not get into a public project. */ text:string}
/** `ask`: the owner decides. `no`: there is a right way, and the session is told which. */
export type Ruling={ask:string}|{no:string}|null

const LIVE=/(?:~|\$HOME|\/Users\/[^/\s"']+)\/(?:\.pi\/|\.config\/pi-remote-daemon|\.local\/share\/pi-remote-daemon|Library\/LaunchAgents)/
const DEPLOYS:[RegExp,string][]=[
  [/\bgh\s+pr\s+merge\b/,'It merges.'],
  [/\bgh\s+(?:release|workflow\s+run)\b|\b(?:npm|pnpm|yarn)\s+publish\b/,'It publishes a release.'],
  [/\badb\b(?![^;&|\n]*\s-s\s+emulator-)[^;&|\n]*\b(?:install(?:-multiple)?|uninstall|reboot|pm\s+(?:install|uninstall|clear))\b/,'It changes what is installed on a phone.'],
  [/\bgradlew?\b[^;&|\n]*\b(?:un)?install[A-Z]\w*/,'It installs the app on a phone.'],
  [/\b(?:rollout|activate|install-agent|build-studio-release|release)\.sh\b|\brollout\.ts\b/,'It releases or deploys.'],
  [/\btools\/assistant\.ts\s+(?:install|use)\b/,'It changes the packages of the running assistant.'],
  [/\bpi\s+(?:install|remove|update)\b/,'It changes the installed packages.'],
  [/\blaunchctl\b(?!\s+(?:list|print)\b)|\btailscale\s+(?:serve|funnel|up|down|set)\b/,'It changes a running service.'],
  [/\b(?:docker|colima)\b[^;&|\n]*\b(?:restart|stop|start|rm|kill|delete|down|up)\b|\bcomputer\.sh\s+(?:up|down)\b/,'It starts or stops a running computer.'],
  [/\b(?:pkill|killall)\b[^;&|\n]*(?:daemon|sdk-host|rolling|node)/,'It ends a running service.'],
]
const WRITES=/(?:>|\btee\b|\bcp\b|\bmv\b|\brm\b|\bln\b|\brsync\b|\binstall\b|\bsed\s+-i|\bchmod\b)/

const bare=(token:string)=>token.replace(/^["'`(]+|["'`)]+$/g,'')
/** One `git …` as it stands in a command. [away]: it may run in another checkout. */
function gitRuling(args:string[],branch:string,away:boolean):Ruling{
  let i=0
  for(;i<args.length&&args[i].startsWith('-');i++)if(/^(?:-C|-c|--git-dir|--work-tree|--namespace)$/.test(args[i])){ if(args[i]!=='-c')away=true; i++ } else if(/^--(?:git-dir|work-tree)=/.test(args[i]))away=true
  const verb=args[i], rest=args.slice(i+1)
  if(verb==='push'){
    const flags=rest.filter(a=>a.startsWith('-')), [remote,...refs]=rest.filter(a=>!a.startsWith('-'))
    const own=new Set([branch,'HEAD:'+branch,`${branch}:${branch}`,'refs/heads/'+branch,'HEAD:refs/heads/'+branch])
    if(flags.some(f=>!/^(?:-u|--set-upstream|-q|--quiet|-v|--verbose|--porcelain|--progress|-n|--dry-run)$/.test(f))||away)return {ask:'It pushes in a way that can change more than this branch.'}
    if(!refs.length)return {no:`Name the branch: git push origin HEAD:${branch}`}
    return remote==='origin'&&refs.every(r=>own.has(r))?null:{ask:'It pushes to another branch than its own.'}
  }
  if(verb==='update-ref'||verb==='send-pack'||(verb==='branch'&&rest.some(a=>/^(?:-f|--force|-M|-D)$/.test(a)))||(verb==='fetch'&&rest.some(a=>/^\+?[^-:]+:[^:]+$/.test(a)&&!/^\w+:\/\//.test(a))))return {ask:'It moves another branch.'}
  if(away&&/^(?:merge|pull|rebase|cherry-pick|commit|reset|checkout|switch|restore|am|apply|revert|clean|stash)$/.test(verb??''))return {ask:'It changes another checkout, such as the main one.'}
  return null
}

/** Words to search for and commit messages run nothing, unless the shell puts something into them. */
const quiet=(text:string)=>text.replace(/\b(?:rg|grep|git\s+(?:commit|log|grep))\b(?:[^"'\n;&|]|"(?:[^"\\]|\\.)*"|'[^']*')*/g,part=>
  part.replace(/"((?:[^"\\]|\\.)*)"|'[^']*'/g,(whole,inside?:string)=>inside&&/\$\(|`/.test(inside)?whole:'""'))
export function judgeCommand(command:string,ward:Ward):Ruling{
  const text=quiet(command.replace(/\\\n/g,' '))
  const moved=[...text.matchAll(/(?:^|[;&|(\n"'])\s*(?:cd|pushd)\s+("[^"]*"|'[^']*'|[^\s;&|)]+)/g)].some(([,to])=>{
    const dir=resolve(ward.cwd,bare(to).replace(/^(?:~|\$HOME)(?=\/|$)/,homedir()))
    return dir!==ward.cwd&&!dir.startsWith(ward.cwd+'/')
  })
  let no:Ruling=null
  for(const [,args] of text.matchAll(/\bgit\s+(?=([^;&|\n]*))/g)){
    const ruling=gitRuling(args.trim().split(/\s+/).map(bare).filter(Boolean),ward.branch,moved)
    if(ruling&&'ask' in ruling)return ruling
    no??=ruling
  }
  for(const [is,why] of DEPLOYS)if(is.test(text))return {ask:why}
  if(LIVE.test(text)&&WRITES.test(text))return {ask:'It changes files that a running service uses.'}
  return no
}
const LEAK:Ruling={no:'This project is public. The text of the problem must not get into its files, commits or issues. Say it in your own words, without names or private details.'}
const strings=(v:unknown):string[]=>typeof v==='string'?[v]:v&&typeof v==='object'?Object.values(v).flatMap(strings):[]
export function judgeCall(tool:string,input:any,ward:Ward):Ruling{
  if(typeof input?.command==='string'){
    const ruling=judgeCommand(input.command,ward)
    if(ruling)return ruling
  }
  if(tool==='write'||tool==='edit'){
    const path=String(input?.path??''), at=isAbsolute(path)?path:path.startsWith('~')?path.replace('~',homedir()):resolve(ward.cwd,path)
    if(LIVE.test(at))return {ask:'It changes a file that a running service uses.'}
  }
  if(ward.public&&(tool==='write'||tool==='edit'||typeof input?.command==='string')&&repeats(strings(input).join('\n'),[ward.text]))return LEAK
  return null
}

/** Null when this session is not one of his. Damaged rules stop everything, so that nothing runs without them. */
export function readWard(file:string|undefined):Ward|null{
  if(!file)return null
  const {coding,cwd}=JSON.parse(readFileSync(file,'utf8'))
  if(typeof coding?.branch!=='string'||typeof cwd!=='string'||typeof coding.text!=='string')throw Error('The rules of this session cannot be read')
  return {branch:coding.branch,cwd,public:coding.public===true,text:coding.text}
}
export function registerGuard(pi:any,call:(name:string,args:object,signal?:AbortSignal)=>Promise<any>,file=process.env.PI_STUDIO_CODING){
  if(!file)return
  let ward:Ward|null=null
  try { ward=readWard(file) } catch { /* Refused below, call by call. */ }
  pi.on('tool_call',async(event:any,ctx:any)=>{
    if(!ward)return {block:true,reason:'The rules of this session cannot be read, so nothing runs. Tell the owner.'}
    const ruling=judgeCall(event.toolName,event.input,ward)
    if(!ruling)return
    if('no' in ruling)return {block:true,reason:ruling.no}
    const what=typeof event.input?.command==='string'?event.input.command:`${event.toolName} ${event.input?.path??''}`
    const yes=ctx?.hasUI&&await ctx.ui.confirm('Allow this step?',`${ruling.ask}\n\n${what}`,{signal:ctx.signal})
    if(yes!==true)return {block:true,reason:'The owner has not agreed to this, so it was not done. Do not try it another way. Go on without it, or say in report_back that it waits for him.'}
  })
  pi.registerTool({
    name:'report_back',label:'Report',
    description:"Tells the owner's assistant how this work stands. Call it once at the end of your work, or when you cannot go on without the owner. Then finish with a short message.",
    promptGuidelines:['Before you end your work, call report_back. Say in tests exactly which checks you ran and what came of them; if you ran none, say so.'],
    parameters:{type:'object',additionalProperties:false,required:['state','summary','tests'],properties:{
      state:{type:'string',enum:['finished','needs_owner','failed']},
      summary:{type:'string',maxLength:600,description:'What was wrong and what you did, or what you need, in two or three plain sentences'},
      tests:{type:'string',maxLength:300,description:'Which checks ran and their result, or that none ran'}}},
    async execute(_id:string,args:any,signal?:AbortSignal){
      const r=await call('report_back',args,signal)
      if(r?.error)throw Error(r.error)
      return {content:[{type:'text',text:'Passed on. It reaches the owner when this turn ends.'}],details:{}}
    },
  })
}
