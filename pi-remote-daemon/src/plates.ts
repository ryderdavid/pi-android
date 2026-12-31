// Painted plates for Research (openspec research-pages D6 to D12): paint several versions at once, let a strict judge look at
// them, send them back with corrections or refuse them. Nothing here knows Pi; plate-tools.ts gives it painter, judge and disk.
import { forbidden, heavy, judgeText, orderText, passes, type Order, type Seen, type Verdict } from './plate-guide.ts'

export type Image={type:'image',data:string,mimeType:string}
export type Block=Image|{type:'text',text:string}
export type State={name:string,change:string}
export type PlateOrder=Order&{shape?:string,states?:State[]}
export type Step='painting'|'checking'|'again'|'states'
export type Plate={image:Image,anchors:Record<string,[number,number]>,sure:number,asides:string[],states:{name:string,image?:Image,refused?:string}[]}
export type Outcome={ok:true,plate:Plate}|{ok:false,reason:'refused'|'limit'|'failed',why:string}

export type Studio={
  /** One picture, or null when none came. */
  paint(text:string,images:Image[],shape:string,signal:AbortSignal):Promise<Image|null>
  judge(content:Block[],ids:string[],signal:AbortSignal):Promise<Verdict>
  /** Whether [count] more pictures may be painted now. */
  allows(count:number):boolean
  say(step:Step):void
}
export type Settings={versions:number,rounds:number}
export const SETTINGS:Settings={versions:3,rounds:3}
/** Less sure than this is not sure enough for a picture that he will believe. */
const LEAST_SURE=.55
const LETTERS='ABCDEFGH'

type Version={id:string,image:Image,seen?:Seen}
const whys=(s:Seen|undefined)=>heavy(s).map(f=>`- ${f.what}${f.fix?' '+f.fix:''}`).join('\n')
const shown=(versions:Version[]):Block[]=>versions.flatMap(v=>[{type:'text' as const,text:`Version ${v.id}:`},v.image])

const correct=(order:string,fixes:string)=>`Correct this textbook plate. Keep its style, view, framing and everything that is not named below exactly as it is.\nCorrections:\n${fixes}\n\nIt has to follow the same rules as before:\n${order}`
const anew=(order:string,faults:string)=>`${order}\n\nAn earlier version was sent back. Avoid these mistakes:\n${faults}`
const simpler=(order:string)=>`${order}\n\nMake it simpler than you would: only the parts that are named, each of them large in the picture.`

export async function makePlate(order:PlateOrder,studio:Studio,signal:AbortSignal,{versions,rounds}:Settings=SETTINGS):Promise<Outcome>{
  const text=orderText(order), shape=order.shape??'4:3', brief=judgeText(order)
  const batch=async(jobs:[string,string,Image[]][])=>(await Promise.all(jobs.map(async([id,ask,images])=>{ const image=await studio.paint(ask,images,shape,signal); return image?{id,image}:null }))).filter(v=>v!==null) as Version[]
  const look=async(set:Version[],more='',before:Block[]=[])=>{
    const v=await studio.judge([{type:'text',text:brief+more},...before,...shown(set)],set.map(s=>s.id),signal)
    for(const s of set)s.seen=v.versions[s.id]
    return {best:set.find(s=>s.id===v.best)!,anchors:v.anchors,sure:v.sure}
  }
  if(!studio.allows(versions))return {ok:false,reason:'limit',why:'The limit for painting is reached.'}
  studio.say('painting')
  // The last of several is asked for a plainer picture: where the others try too much, it is the one that holds.
  let set=await batch(Array.from({length:versions},(_,i)=>[LETTERS[i],i&&i===versions-1?simpler(text):text,[]]))
  if(!set.length)return {ok:false,reason:'failed',why:'Nothing could be painted.'}
  studio.say('checking')
  let found=await look(set)
  for(let round=1;!passes(found.best.seen)&&round<rounds;round++){
    const {best}=found, faults=whys(best.seen), jobs:[string,string,Image[]][]=best.seen?.verdict==='no'
      ?Array.from({length:versions},(_,i)=>[LETTERS[i+1],anew(text,faults),[]])
      :Array.from({length:versions},(_,i)=>i&&i===versions-1?[LETTERS[i+1],anew(text,faults),[]]:[LETTERS[i+1],correct(text,faults),[best.image]])
    if(!studio.allows(jobs.length))break
    studio.say('again')
    set=await batch(jobs)
    if(!set.length)break
    // The one from before stays in the race: a correction can spoil what was right.
    studio.say('checking')
    found=await look([{id:'A',image:best.image},...set])
  }
  const {best,anchors,sure}=found
  if(!passes(best.seen)||sure<LEAST_SURE)return {ok:false,reason:'refused',why:heavy(best.seen).map(f=>f.what).join(' ')||'It is not sure enough that the picture is right.'}

  const states:Plate['states']=[]
  if(order.states?.length){
    studio.say('states')
    states.push(...await Promise.all(order.states.map(async({name,change})=>{
      const rule=`Edit this textbook plate. Keep everything exactly as it is and in exactly the same place: framing, outlines, colours, ground, every part that is not named. No text, no new objects.\nChange only this: ${change}\nMake the change large enough to be seen at once on a phone. It stays calm and dry to look at, in the same painted style.`
      let seen:Seen|undefined
      // One first, since it mostly holds; two at once when it does not.
      for(const ids of ['A','BC']){
        if(!studio.allows(ids.length))break
        const tries=await batch([...ids].map(id=>[id,seen?`${rule}\n\nAn earlier try was sent back. Avoid this:\n${whys(seen)}`:rule,[best.image]]))
        if(!tries.length)break
        const v=await look(tries,`\n\nThese versions show another state of a plate that has passed. The only wanted difference: ${change}\nWhat was right in the passed plate need not be checked again. It is wrong if something else changed or moved, and unclear if the difference cannot be seen at first glance.`,[{type:'text',text:'The plate that has passed:'},best.image])
        if(passes(v.best.seen))return {name,image:v.best.image}
        seen=v.best.seen
      }
      return {name,refused:forbidden(seen).concat(heavy(seen)).map(f=>f.what)[0]??'It could not be painted.'}
    })))
  }
  return {ok:true,plate:{image:best.image,anchors,sure,asides:(best.seen?.faults??[]).map(f=>f.what),states}}
}
