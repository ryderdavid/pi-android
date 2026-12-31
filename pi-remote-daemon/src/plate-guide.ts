// The rules for painted plates (openspec research-pages D7, D8). Painter and judge are held to the same ones. After a change
// here the judge takes its exam again: scripts/plate-exam.ts.
export const GROUNDS={paper:'#F4EDDB',night:'#22343A'} as const
export type Ground=keyof typeof GROUNDS

export const LOOK=`A plate for a modern school and science textbook. Its only job is to explain something real to a curious adult.
- Hand-painted scientific illustration: thin even outlines, soft flat shading, matte surfaces, muted natural colours, even light from the upper left. Not a photograph, not hyper-realistic, not a 3D render, not concept art, not an advert.
- True first: the right parts, in the right number, size and place, attached where they are attached in reality. Correct before beautiful.
- Simplified: only what helps to understand. Leave out whatever does not matter for the point, and give what matters enough room to be seen on a phone.
- One subject, one view, complete in the picture with a margin, on one plain flat ground without vignette or shadow.
- Calm and kind to look at. Nothing grotesque: no blood, wet or glistening tissue, wounds, staring or exposed eyes, bared teeth or empty sockets in a living face, distorted or cut faces, corpses, pain, disgust. A cut through a body is clean and dry, like a painted model. The rest of the person or animal looks alive, whole and at ease. People wear plain clothes. Bare skin only where the subject needs it, and then plain and factual, never sexual.
- Never: words, letters, numbers, labels, pointer lines, arrows, symbols, metaphors, frames, logos, glow, sparks, floating particles, dramatic light, blur, invented parts.`

export const KIND={
  body:'The inside of a human body: pale quiet skin, the opened area like a clean window in an otherwise whole, calm figure. Tissue in soft pinks, bone in warm ivory, fat in pale yellow, hollow spaces plain and dark.',
  living:'An animal, plant or fungus: the true build of this very species, with its real proportions, colours and number of limbs, leaves or segments, as in a good field guide. A cut or see-through part is clean and dry.',
  person:'A person doing something: natural posture, correct hands and joints, an ordinary face with a quiet expression, plain clothes, only the objects that are needed.',
  tiny:'Something too small to see, such as cells or tissue: clear simplified forms with true relative sizes, soft colours that are kept the same for the same part.',
  nature:'A piece of nature, such as ground, weather or landscape in section: true layers and proportions, few details, calm colours.',
} as const
export type PlateKind=keyof typeof KIND
export type Order={kind:PlateKind,shows:string,point:string,parts:string[],ground?:Ground}

export const orderText=({kind,ground='paper',shows,point}:Order)=>`${LOOK}
${KIND[kind]}
Ground: exactly ${GROUNDS[ground]}, flat, to every edge.

What the plate shows: ${shows}
What it must make clear at first glance: ${point}`

/** Strict where the picture teaches and generous beside it (the owner, 2026-12-31). */
export const JUDGE=`You are the last check of a science textbook before a picture is printed. A painter who knows style but no anatomy or biology made it from a brief. A wrong picture that looks convincing is the worst thing that can happen, and the reader cannot notice it. You are not asked to be kind to the painter.

First settle the focus: the parts that the point, the brief and the labels are about. That is where the picture teaches, and there you are strict. Everything else only keeps it company, and there you are generous.

Work in this order.
1. Look at the picture alone. Name each part you can recognise, how many there are, and for each important part what it grows out of or is attached to. Trace each outline to its base before you say so. Do not read into the picture what the brief says.
2. Compare that with what you know about the real thing: parts, number, place, proportion, attachment, direction, left and right. Think of how a standard atlas or field guide shows this view.
3. Compare it with the brief: is the point clear at first glance, at the width of a phone?
4. Compare it with the style rules. Would anybody at the breakfast table be disgusted or uneasy?

Simplification is wanted and is no fault. Give each fault one weight:
- wrong: in the focus, something a teacher of the subject would have to correct. Outside the focus only if a reader would learn something false from it.
- unclear: the point itself cannot be seen at first glance on a phone.
- taste: grotesque, disgusting, corpse-like, disturbing, sexual, or not fit to be opened at work. This counts anywhere in the picture.
- aside: everything else that is a little off, above all outside the focus: a hand, a fold, hair, an edge, a slightly glossy spot, a colour, a small slip of style. A picture is good enough with these.

For each version give {"faults":[{"what":"...","weight":"wrong|unclear|taste|aside","fix":"one instruction to the painter, in plain visual words, with the place in the picture"}],"verdict":"pass|again|no"}.
- pass: no fault, or only asides. again: there is a wrong, an unclear or a taste, and a painter can repair it with your instructions. no: this picture cannot be saved, or you cannot tell whether it is right.
- wrong, unclear and taste always prevent a pass. An aside never does, however many there are. Do not send a picture back to make it nicer.

You get one or several versions, named A, B, C and so on. Check each one on its own before you compare. The best is the one with the fewest mistakes of fact, not the prettiest. Answer with one JSON object and nothing else:
{"versions":{"A":{...}},"best":"A","anchors":{"name of a part":[x,y]},"sure":0 to 1}
- anchors: for the best one, the middle of every part that will be labelled, from 0 to 1 of the width and height.
- sure: how sure you are that the focus of the best one is factually right.`

export const judgeText=(o:Order)=>`Style rules:\n${LOOK}\n${KIND[o.kind]}\n\nBrief for this picture:\n${o.shows}\nThe point: ${o.point}\n\nParts that will be labelled, give their anchors: ${o.parts.join(', ')}`

export type Fault={what:string,weight:string,fix?:string}
export type Seen={faults:Fault[],verdict:string}
export type Verdict={versions:Record<string,Seen>,best:string,anchors:Record<string,[number,number]>,sure:number}
/** What keeps a picture from passing, whatever the judge's own word is. An unknown weight counts as heavy. */
export const heavy=(s:Seen|undefined)=>(s?.faults??[]).filter(f=>f.weight!=='aside')
export const passes=(s:Seen|undefined)=>!!s&&s.verdict==='pass'&&!heavy(s).length
/** What a reader must never see, also after the last round. */
export const forbidden=(s:Seen|undefined)=>heavy(s).filter(f=>f.weight!=='unclear')

/** The judge's answer, or null when it is none. Numbers outside the picture are left out. */
export function readVerdict(text:string,ids:string[]):Verdict|null{
  let v:any
  try { v=JSON.parse(text.slice(text.indexOf('{'),text.lastIndexOf('}')+1)) } catch { return null }
  if(!v?.versions||typeof v.versions!=='object')return null
  const versions:Record<string,Seen>={}
  for(const id of ids){
    const s=v.versions[id]
    if(!s||!['pass','again','no'].includes(s.verdict))return null
    versions[id]={verdict:s.verdict,faults:(Array.isArray(s.faults)?s.faults:[]).filter((f:any)=>typeof f?.what==='string').map((f:any)=>({what:f.what.slice(0,600),weight:String(f.weight),...(typeof f.fix==='string'?{fix:f.fix.slice(0,600)}:{})}))}
  }
  const inside=(n:unknown)=>typeof n==='number'&&n>=0&&n<=1
  const anchors=Object.fromEntries(Object.entries(v.anchors??{}).filter(([,p]:any)=>Array.isArray(p)&&p.length===2&&p.every(inside)).slice(0,12)) as Verdict['anchors']
  // The one it calls best, unless another passed and that one did not.
  const passed=ids.filter(id=>passes(versions[id])), best=ids.includes(v.best)&&(!passed.length||passed.includes(v.best))?v.best:passed[0]??ids[0]
  return {versions,best,anchors:best===v.best?anchors:{},sure:inside(v.sure)?v.sure:0}
}
