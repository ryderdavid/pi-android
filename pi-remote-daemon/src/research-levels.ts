// How hard Research thinks: a service and one of four levels (openspec add-research-tab D7). The daemon has the list, so that
// a new model needs no new app. A family is found by its name, and its newest version is taken.

export type Effort='low'|'medium'|'high'|'xhigh'|'max'
type Step={family:RegExp,called:string,effort:Effort}
type Model={provider:string,id:string,name?:string,supportedThinkingLevels?:string[]}

export const LEVELS=[
  {id:'quick',name:'Quick',about:'Straight answer',depth:'Quick: answer from what you know when that is safe, in a few sentences. Look something up only if it may have changed, or if a mistake would matter, and then one search is enough.'},
  {id:'standard',name:'Standard',about:'Looks it up',depth:'Standard: look up what the answer rests on. Read the one or two best sources, not only the search results, and answer.'},
  {id:'deep',name:'Deep',about:'Compares several sources',depth:'Deep: read several independent sources, prefer the original to those that repeat it, and compare them. Say where they differ and which you believe, and why.'},
  {id:'deepest',name:'Deepest',about:'Keeps digging, tells you when done',depth:'Deepest: take the time it needs. Split the question into parts, look for the original source of each important claim, search for what speaks against your first conclusion, and check numbers by calculating. Go on until more reading no longer changes the answer, then give the short answer first and the reasoning after it.'},
] as const
export type LevelId=typeof LEVELS[number]['id']

const of=(family:RegExp,called:string,effort:Effort):Step=>({family,called,effort})
const SOL=/^gpt-([\d.]+)-sol$/, ASTRA=/^gpt-([\d.]+)-astra$/, SONNET=/^claude-sonnet-(\d+(?:-\d{1,2})?)$/, OPUS=/^claude-opus-(\d+(?:-\d{1,2})?)$/
const gemini=(name:string)=>new RegExp(`^gemini-([\\d.]+)-${name}$`)
/** Gemini by the API key, which bills each use, and never by the owner's Ultra sign-in: he chose it. */
export const SERVICES:{id:string,name:string,provider:string,steps:Step[]}[]=[
  {id:'chatgpt',name:'ChatGPT',provider:'openai-codex',steps:[of(SOL,'Sol','low'),of(SOL,'Sol','medium'),of(ASTRA,'Astra','medium'),of(ASTRA,'Astra','high')]},
  {id:'claude',name:'Claude',provider:'anthropic',steps:[of(SONNET,'Sonnet','low'),of(SONNET,'Sonnet','medium'),of(OPUS,'Opus','medium'),of(OPUS,'Opus','high')]},
  {id:'gemini',name:'Gemini',provider:'google',steps:[of(gemini('hydrogen'),'Hydrogen','low'),of(gemini('neon'),'Neon','medium'),of(gemini('carbon'),'Carbon','medium'),of(gemini('carbon'),'Carbon','high')]},
]

const version=(text:string)=>text.split(/[.-]/).map(Number)
const newer=(a:number[],b:number[])=>{ for(let i=0;i<Math.max(a.length,b.length);i++){ const d=(a[i]??0)-(b[i]??0); if(d)return d>0 } return false }
/** The newest model of a family that can do the effort. Null: there is none, which is said and not replaced. */
export function newest(models:readonly Model[],provider:string,step:Step):Model|null{
  let best:Model|null=null, at:number[]=[]
  for(const model of models){
    const found=model.provider===provider?step.family.exec(model.id):null
    if(!found||model.supportedThinkingLevels&&!model.supportedThinkingLevels.includes(step.effort))continue
    const v=version(found[1]); if(!best||newer(v,at)){ best=model; at=v }
  }
  return best
}

/** What the app shows and sets. [models]: those the session can really use. */
export const levelsFor=(models:readonly Model[])=>SERVICES.map(s=>({id:s.id,name:s.name,levels:s.steps.map((step,i)=>{
  const {id,name,about}=LEVELS[i], model=newest(models,s.provider,step)
  return {id,name,about,effort:step.effort,called:step.called,model:model&&{provider:model.provider,id:model.id,name:model.name??model.id}}
})}))

/** The level a session is at, from its model and effort. Another model goes by its effort alone. */
export function levelOf(provider:string|undefined,id:string|undefined,effort:string|undefined){
  const service=SERVICES.find(s=>s.provider===provider)
  const at=service?.steps.findIndex(s=>s.effort===effort&&s.family.test(id??''))??-1
  if(at>=0)return LEVELS[at]
  return LEVELS[effort==='high'||effort==='xhigh'||effort==='max'?3:effort==='medium'?1:0]
}
