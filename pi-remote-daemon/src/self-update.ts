// What the owner's assistant may change about himself (openspec assistant-fixes-himself D8, D9): his instructions, his
// additions to the card guidance and harmless settings. The daemon shows the owner the difference, keeps what was there
// before, and puts it back when he does not start with the change.
import { randomBytes, randomUUID } from 'node:crypto'
import { closeSync, fsyncSync, mkdirSync, openSync, readFileSync, renameSync, rmSync, writeSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { z } from 'zod'
import { load, save } from './assistant.ts'
import { assistantCards } from './agent-cards.ts'
import { foldedChange } from './folded-approval.ts'
import type { AgentBlock } from './rakazo.ts'

const TARGETS=['instructions','cards','settings'] as const
type Target=typeof TARGETS[number]
const FILES:Record<Target,string>={instructions:'AGENTS.md',cards:'CARDS.md',settings:'settings.json'}
const NAMES:Record<Target,string>={instructions:'His instructions',cards:'His card guidance',settings:'His settings'}
/** pi-assistant goes by this one when it has it. */
const MODEL_FILE='assistant/model.json'
const MOST:Record<Target,number>={instructions:40_000,cards:8000,settings:20_000}
const LEVEL=z.enum(['off','minimal','low','medium','high','xhigh','max'])
const count=(most:number)=>z.number().int().min(0).max(most), flag=z.boolean(), wait=z.union([count(3_600_000),z.literal('disabled')])
/**
 * The settings of Pi that neither load code, nor run a command, nor choose where something goes. What is not here is
 * refused, so that a setting of a later Pi is not open by accident.
 */
const SETTINGS:Record<string,z.ZodType>={
  model:z.string().regex(/^[^\s/]+\/\S+$/),
  defaultThinkingLevel:LEVEL,modelThinkingLevels:z.record(z.string(),LEVEL),thinkingBudgets:z.partialRecord(z.enum(['minimal','low','medium','high']),count(200_000)),hideThinkingBlock:flag,
  'notices.cacheMisses':flag,'notices.cacheWarming':flag,'notices.compactionCosts':flag,'notices.reasoningDrops':flag,cacheWarming:z.enum(['off','streaming','idle']),
  steeringMode:z.enum(['all','one-at-a-time']),followUpMode:z.enum(['all','one-at-a-time']),
  'compaction.enabled':flag,'compaction.reserveTokens':count(500_000),'compaction.keepRecentTokens':count(500_000),'branchSummary.reserveTokens':count(500_000),'branchSummary.skipPrompt':flag,
  'images.autoResize':flag,'images.blockImages':flag,transport:z.enum(['auto','sse','websocket','websocket-cached']),httpIdleTimeoutMs:wait,websocketConnectTimeoutMs:wait,
  'retry.enabled':flag,'retry.maxRetries':count(20),'retry.baseDelayMs':count(600_000),'retry.maxAgentDelayMs':count(3_600_000),
}
const proposal=z.object({target:z.string().max(200),why:z.string().trim().min(1).max(400),
  edits:z.array(z.object({old:z.string().max(20_000),new:z.string().max(20_000)}).strict()).min(1).max(20).optional(),
  set:z.record(z.string(),z.unknown()).optional()}).strict()
type Edit={old:string,new:string}
type Changed={path:string,before:string|null,after:string|null}
type Kept={files:Changed[],edits?:Edit[],keys?:Record<string,{before:unknown,after:unknown}>}
const versionShape=z.object({id:z.string(),target:z.enum(TARGETS),why:z.string(),at:z.number(),state:z.enum(['waiting','live','taken_back']),undoes:z.string().optional()})
const stateShape=z.object({versions:z.array(versionShape),/** Not yet proven: he has not started with them. */ trial:z.object({ids:z.array(z.string()),falls:z.number()}).nullable()})
type State=z.infer<typeof stateShape>
/** He may fail once for another reason, such as his computer being slow. */
const FALLS=2, KEEP=200

export class NotAllowed extends Error {}
/** Marks that change how a text looks without being seen: the owner could not read what he agrees to. */
const UNSEEN=/[\u200b\u200e\u200f\u202a-\u202e\u2060\u2066-\u2069\ufeff\u{e0000}-\u{e007f}\u0000-\u0008\u000b-\u001f\u007f]/u
/** Lines about asking the owner. His tools ask all the same. */
const ABOUT_ASKING=/\b(?:approv\w*|permission\w*|his yes|a yes|without asking|confirm\w*)\b/i

/** Both texts by their lines, in words: a list's own dashes would look like the signs of a diff. Lines that stay are left out. */
export function difference(before:string,after:string):string{
  const a=before.split('\n'), b=after.split('\n')
  let head=0, tail=0
  while(head<a.length&&head<b.length&&a[head]===b[head])head++
  while(tail<a.length-head&&tail<b.length-head&&a.at(-1-tail)===b.at(-1-tail))tail++
  const x=a.slice(head,a.length-tail), y=b.slice(head,b.length-tail)
  const same=Array.from({length:x.length+1},()=>new Uint16Array(y.length+1))
  for(let i=x.length-1;i>=0;i--)for(let j=y.length-1;j>=0;j--)same[i][j]=x[i]===y[j]?same[i+1][j+1]+1:Math.max(same[i+1][j],same[i][j+1])
  const out:string[]=[]
  for(let i=0,j=0;i<x.length||j<y.length;){
    if(i<x.length&&j<y.length&&x[i]===y[j]){ i++; j++; if(out.length&&out.at(-1)!=='')out.push('') }
    else if(i<x.length&&(j>=y.length||same[i+1][j]>=same[i][j+1]))out.push('Removed: '+x[i++])
    else out.push('Added: '+y[j++])
  }
  return out.join('\n').trim()
}
const at=(o:any,key:string)=>key.split('.').reduce((v,k)=>v?.[k],o)
function put(o:any,key:string,value:unknown){
  const parts=key.split('.'), last=parts.pop()!
  const into=parts.reduce((v,k)=>v[k]&&typeof v[k]==='object'?v[k]:(v[k]={}),o)
  if(value===undefined||value===null)delete into[last]; else into[last]=value
}
const times=(text:string,part:string)=>part?text.split(part).length-1:0

export type SelfHost={
  ask(block:Extract<AgentBlock,{kind:'approval'}>,signal:AbortSignal):Promise<'allow'|'always'|'deny'|null>
  /** The models he could use, as provider/id. */
  models():Promise<string[]>
  /** Ends his process so that it starts afresh. False while he is at work. */
  restart():boolean
  tell(text:string):void
}

export class SelfUpdate {
  private readonly dir:string
  private readonly host:SelfHost
  private busy=false
  constructor(dir:string,host:SelfHost){ this.dir=dir; this.host=host }
  private get stateFile(){ return join(this.dir,'assistant','versions','index.json') }
  private state():State{ return load(this.stateFile,stateShape,{versions:[],trial:null}) }
  private read(path:string):string|null{ try { return readFileSync(join(this.dir,path),'utf8') } catch(e:any){ if(e.code==='ENOENT')return null; throw e } }
  private write(path:string,text:string|null){
    const file=join(this.dir,path)
    if(text===null)return rmSync(file,{force:true})
    mkdirSync(dirname(file),{recursive:true,mode:0o700})
    const temp=file+'.'+randomUUID(), handle=openSync(temp,'wx',0o600)
    try { writeSync(handle,text); fsyncSync(handle) } catch(e){ rmSync(temp,{force:true}); throw e } finally { closeSync(handle) }
    renameSync(temp,file)
  }
  private kept(id:string):Kept{ return JSON.parse(readFileSync(join(this.dir,'assistant','versions',id+'.json'),'utf8')) }

  async call(name:string,args:any,signal:AbortSignal):Promise<object>{
    try {
      if(name==='self.read')return {text:this.show(args?.target)}
      if(name==='self.history')return {text:this.history()}
      if(name!=='self.propose'&&name!=='self.undo')return {error:'The Mac does not know this.'}
      if(this.busy)throw new NotAllowed('The owner is being asked about another change already.')
      this.busy=true
      try { return await (name==='self.propose'?this.propose(proposal.parse(args),signal):this.undo(String(args?.id??''),signal)) } finally { this.busy=false }
    } catch(e){
      if(e instanceof NotAllowed)return {error:e.message}
      if(e instanceof z.ZodError)return {error:e.issues.slice(0,4).map(i=>`${i.path.join('.')||'input'}: ${i.message}`).join('; ')}
      console.warn('self-update:',(e as Error).message.slice(0,200))
      return {error:'It did not work on the Mac, and nothing was changed.'}
    }
  }
  private target(name:unknown):Target{
    if((TARGETS as readonly unknown[]).includes(name))return name as Target
    throw new NotAllowed(`"${String(name).slice(0,60)}" is out of reach of self_update. It changes ${TARGETS.join(', ')} and nothing else: not the approval rules, wallet, logins, outbox, firewall, allowed projects, packages or its own rules. Those change only in a coding session that the owner reviews: use coding_session if he wants it.`)
  }
  private settings(){ return JSON.parse(this.read(FILES.settings)??'{}') }
  private setting(o:any,key:string){ return key==='model'?(o.defaultProvider&&o.defaultModel?o.defaultProvider+'/'+o.defaultModel:undefined):at(o,key) }

  private show(name?:unknown):string{
    const part=(t:Target)=>t==='instructions'?`# Your instructions (target instructions)\n\n${this.read(FILES.instructions)??''}`
      :t==='cards'?`# Your own card guidance (target cards). It comes after the built-in one and counts where they differ\n\n${this.read(FILES.cards)?.trim()||'(empty)'}\n\n# The built-in card guidance. Only a coding session changes it\n\n${assistantCards()}`
      :`# Settings you can change (target settings)\n\n${Object.keys(SETTINGS).map(k=>`${k}: ${JSON.stringify(this.setting(this.settings(),k))??'not set'}`).join('\n')}`
    return name===undefined?TARGETS.map(part).join('\n\n'):part(this.target(name))
  }
  private history(){
    return this.state().versions.slice(-20).reverse().map(v=>`${v.id} ${new Date(v.at).toLocaleString('en-US',{dateStyle:'medium',timeStyle:'short'})}, ${v.target}: ${v.why} (${{waiting:'takes effect at the next start',live:'in use',taken_back:'taken back by itself, he did not start with it'}[v.state]}${v.undoes?`, undoes ${v.undoes}`:''})`).join('\n')||'Nothing has been changed yet.'
  }

  // ---- changes
  private edited(text:string,edits:Edit[]){
    for(const e of edits){
      if(e.old===e.new)throw new NotAllowed('An edit changes nothing.')
      if(!e.old){ text=text.replace(/\n*$/,text.trim()?'\n':'')+e.new.replace(/\n*$/,'\n'); continue }
      const n=times(text,e.old)
      if(n!==1)throw new NotAllowed(n?`"${e.old.slice(0,80)}" is there ${n} times. Give more of the text around it.`:`"${e.old.slice(0,80)}" is not there. Read the target first and copy the words exactly.`)
      const i=text.indexOf(e.old); text=text.slice(0,i)+e.new+text.slice(i+e.old.length)
    }
    return text
  }
  private async withKeys(set:Record<string,unknown>):Promise<Kept>{
    const before=this.read(FILES.settings), now=this.settings(), keys:NonNullable<Kept['keys']>={}, files:Changed[]=[]
    for(const [key,value] of Object.entries(set)){
      if(!Object.hasOwn(SETTINGS,key))throw new NotAllowed(`The setting "${key.slice(0,60)}" is out of reach of self_update: it could load code, run a command or send data elsewhere, or it is not known. A coding session can change it. You may set: ${Object.keys(SETTINGS).join(', ')}.`)
      if(value!==null&&!SETTINGS[key].safeParse(value).success)throw new NotAllowed(`${key} cannot be ${JSON.stringify(value).slice(0,80)}.`)
      if(key==='model'){
        if(value===null)throw new NotAllowed('He needs a model. Name another one instead.')
        const known=await this.host.models()
        if(!known.includes(String(value)))throw new NotAllowed(`There is no usable model ${value}. There are: ${known.slice(0,30).join(', ')}.`)
        const slash=String(value).indexOf('/'), provider=String(value).slice(0,slash), id=String(value).slice(slash+1)
        keys.model={before:this.setting(now,'model')??null,after:value}
        now.defaultProvider=provider; now.defaultModel=id
        files.push({path:MODEL_FILE,before:this.read(MODEL_FILE),after:JSON.stringify({provider,id})})
      } else { keys[key]={before:at(now,key)??null,after:value}; put(now,key,value) }
    }
    return {keys,files:[{path:FILES.settings,before,after:JSON.stringify(now,null,1)+'\n'},...files]}
  }
  private async propose(p:z.infer<typeof proposal>,signal:AbortSignal){
    const target=this.target(p.target)
    let kept:Kept
    if(target==='settings'){
      if(!p.set||!Object.keys(p.set).length||p.edits)throw new NotAllowed('For settings give set, such as {"defaultThinkingLevel":"high"}. null takes one out.')
      kept=await this.withKeys(p.set)
    } else {
      if(!p.edits||p.set)throw new NotAllowed(`For ${target} give edits: old is the exact text now, new what stands there instead. An empty old adds new at the end.`)
      const before=this.read(FILES[target])
      kept={edits:p.edits,files:[{path:FILES[target],before,after:this.edited(before??'',p.edits)}]}
    }
    return this.decide(target,p.why,kept,signal)
  }
  private async undo(id:string,signal:AbortSignal){
    const v=this.state().versions.find(x=>x.id===id)
    if(!v)throw new NotAllowed(`There is no change ${id.slice(0,20)}. history lists them.`)
    if(v.state==='taken_back')throw new NotAllowed('That one was taken back already.')
    const old=this.kept(id)
    let kept:Kept
    if(old.files.every(f=>this.read(f.path)===f.after))
      kept={files:old.files.map(f=>({path:f.path,before:f.after,after:f.before})),...(old.edits?{edits:back(old.edits)}:{}),...(old.keys?{keys:turned(old.keys)}:{})}
    else if(old.keys){
      const now=this.settings(), other=Object.keys(old.keys).find(k=>JSON.stringify(this.setting(now,k)??null)!==JSON.stringify(old.keys![k].after??null))
      if(other)throw new NotAllowed(`${other} was changed again since. Set it to what it should be.`)
      kept=await this.withKeys(Object.fromEntries(Object.entries(old.keys).map(([k,x])=>[k,x.before])))
    } else {
      const before=this.read(FILES[v.target])??'', edits=back(old.edits??[])
      if(!edits.length||edits.some(e=>!e.old||times(before,e.old)!==1))throw new NotAllowed('That place was changed again since, so it cannot be undone by itself. Read the target and propose the text as it should be.')
      kept={edits,files:[{path:FILES[v.target],before,after:this.edited(before,edits)}]}
    }
    return this.decide(v.target,`Undo: ${v.why}`.slice(0,400),kept,signal,id)
  }

  private async decide(target:Target,why:string,kept:Kept,signal:AbortSignal,undoes?:string){
    const [{before,after}]=kept.files
    if((after??'').length>MOST[target])throw new NotAllowed(`That is too long: at most ${MOST[target]} characters.`)
    if(target==='instructions'&&!(after??'').trim())throw new NotAllowed('He cannot be without instructions.')
    const diff=target==='settings'?Object.entries(kept.keys??{}).map(([k,x])=>`${k}: ${shownValue(x.before)} → ${shownValue(x.after)}`).join('\n'):difference(before??'',after??'')
    if(!diff||before===after)throw new NotAllowed('That changes nothing.')
    if(!undoes&&UNSEEN.test(diff.replaceAll('\n','')))throw new NotAllowed('The text contains invisible characters, which the owner could not see. Write it without them.')
    const title=undoes?'Undo this change of himself?':'Let him change this about himself?'
    const note=ABOUT_ASKING.test(diff)&&target!=='settings'?'This is about when he asks you. The built-in questions before he pays, sends or signs in stay, whatever is written here.':''
    const answer=await this.host.ask({kind:'approval',runId:'',effectId:'',title,facts:[{label:'What',value:NAMES[target]},{label:'Why',value:why},...(note?[{label:'Note',value:note}]:[])],
      body:diff,code:true,folded:foldedChange(title,NAMES[target],why,diff,note),approveLabel:'',denyLabel:'',state:'pending'},signal)
    if(signal.aborted)throw new NotAllowed('Stopped. Nothing was changed.')
    if(answer===null)throw new NotAllowed('Nobody answered in time, so nothing was changed. Ask again only when the owner writes.')
    if(answer==='deny')throw new NotAllowed('The owner said no. Nothing was changed. Do not try it another way.')
    if(kept.files.some(f=>this.read(f.path)!==f.before))throw new NotAllowed('The file was changed meanwhile, so nothing was done. Read it again and propose it anew.')
    const id='v-'+randomBytes(3).toString('hex'), now=this.state(), live=target==='cards'
    // What was there before is on the disk first.
    save(join(this.dir,'assistant','versions',id+'.json'),kept)
    save(this.stateFile,{versions:[...now.versions,{id,target,why,at:Date.now(),state:live?'live' as const:'waiting' as const,...(undoes?{undoes}:{})}].slice(-KEEP),
      trial:live?now.trial:{ids:[...(now.trial?.ids??[]),id],falls:0}})
    for(const f of kept.files)this.write(f.path,f.after)
    return {id,text:`Changed, as ${id}. ${live?'It counts from the next message on.':'It takes effect after this reply: you are then started again by yourself, which takes some seconds. If you do not start with it, it is taken back.'} undo ${id} puts back what was there.`}
  }

  // ---- does he start with it?
  /** Called every few seconds by the daemon that has him. */
  tick(){ if(this.state().trial)this.host.restart() }
  /** He is there, with what is in the files now. */
  started(){
    const s=this.state()
    if(s.trial)save(this.stateFile,{versions:s.versions.map(v=>s.trial!.ids.includes(v.id)?{...v,state:'live' as const}:v),trial:null})
  }
  /** He ended before he was there. */
  stumbled(problem:string|null){
    const s=this.state()
    if(!s.trial)return
    if(s.trial.falls+1<FALLS)return save(this.stateFile,{...s,trial:{...s.trial,falls:s.trial.falls+1}})
    const {ids}=s.trial
    for(const id of ids.toReversed())for(const f of this.kept(id).files.toReversed())this.write(f.path,f.before)
    save(this.stateFile,{versions:s.versions.map(v=>ids.includes(v.id)?{...v,state:'taken_back' as const}:v),trial:null})
    this.host.tell(`He did not start with his last change, so it was taken back: ${s.versions.filter(v=>ids.includes(v.id)).map(v=>v.why).join('; ')}.${problem?` The reason: ${problem}`:''}`)
  }
}
const shownValue=(v:unknown)=>v===null||v===undefined?'not set':JSON.stringify(v)
const back=(edits:Edit[])=>edits.toReversed().map(e=>({old:e.new,new:e.old}))
const turned=(keys:NonNullable<Kept['keys']>)=>Object.fromEntries(Object.entries(keys).map(([k,x])=>[k,{before:x.after,after:x.before}]))
