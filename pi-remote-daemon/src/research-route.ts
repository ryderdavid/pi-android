// What would let the owner see an answer of Research (openspec research-pages D5). A small decision model says it before the
// run, and only as advice: it has seen the question and nothing else. Every failure means that nothing is said.
export const KINDS=['words','values','drawn','painted','photo'] as const
export type Kind=typeof KINDS[number]
export const ROUTER='openrouter/liquid/d1.3-ultra'
export const ROUTE_MS=1500

export const QUESTION={
  type:'choice' as const,
  instructions:'A research assistant answers this question on a phone. Which kind of picture, if any, would let the person SEE the answer? Judge what the answer is about, not how the question is worded. Choose words whenever a picture would only decorate.',
  criteria:{
    words:'No picture. A plain fact, a definition, advice, wording, etiquette, law, opinion, feelings, a short list, a rule or steps that are clear in words.',
    values:'The answer is made of numbers, dates, times or categories to compare: a chart, a calendar, a timeline, a table or a small calculator with sliders shows it.',
    drawn:'The answer is about something with clear geometry that can be drawn exactly with lines and shapes and made to move: machines, devices, tools, buildings, vehicles, instruments, physics, chemistry with molecules or crystals, light, sound, forces, orbits, weather processes, sports pitches, maps of a layout, software screens, how a process or system flows.',
    painted:'The answer needs a living or organic form whose shape matters and which nobody can build from simple shapes: the inside of a human or animal body, organs, tissue, a posture or movement of a body, how a plant, animal or fungus is built inside or works, a cut through living things.',
    photo:'The person wants to know what a real existing thing looks like or how to recognise it or tell it from another: a species, a symptom on the skin, a place, a building, an artwork or its technique, a style, a dish, a garment, a product, a material or stain.',
  } satisfies Record<Kind,string>,
}
/** Nothing for words: whether they are enough shows only after reading (openspec graphics-library D10). */
const SAY:Partial<Record<Kind,string>>={
  values:'This one is made of values. He wants to see them, not to read them: compose the chart that this field uses, with the tool chart.',
  drawn:'This one can be drawn exactly. Check the facts, then have it drawn with the tool page.',
  painted:'This one needs a living form that nobody can build from simple shapes. Order it with the tool paint right away, in your first step, and read while it is painted.',
  photo:'He wants to see what a real thing looks like. Find real pictures with space action picture, look at them, and show the ones that answer it. Do not draw or paint it.',
}
/** The line that goes along with the question. The app does not show it. */
export const advice=(kind:Kind)=>!SAY[kind]?null:`[For you, from the router and not from him. ${SAY[kind]} It has only seen the question. If your reading shows that another way is clearly better, take that.]`

type Registry={findOfType(type:'classifier',provider:string,id:string):any,classify(model:any,context:object,options:{signal:AbortSignal}):Promise<any>}
export async function routeOf(question:string,registry:Registry,router=ROUTER,ms=ROUTE_MS):Promise<Kind|null>{
  const slash=router.indexOf('/'), text=question.trim()
  if(slash<1||!text||text.startsWith('A2UI '))return null
  const abort=new AbortController()
  let timer:NodeJS.Timeout|undefined
  try {
    const model=registry.findOfType('classifier',router.slice(0,slash),router.slice(slash+1))
    if(!model)return null
    // Raced as well: a stuck socket may not honour the signal.
    const late=new Promise<null>(done=>{ timer=setTimeout(()=>{ done(null); abort.abort() },ms) })
    const r=await Promise.race([registry.classify(model,{state:{question:text.slice(0,2000)},questions:{kind:QUESTION}},{signal:abort.signal}),late])
    const kind=r?.stopReason==='stop'?r.answers?.kind?.choice:null
    return KINDS.includes(kind)?kind:null
  } catch { return null } finally { clearTimeout(timer) }
}
