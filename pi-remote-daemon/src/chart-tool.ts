// Charts are composed from ready parts, not drawn (openspec graphics-library D12, D13). Research says what a chart shows; the
// parts are in the app, app/src/main/assets/page/chart.js.
import { Type } from 'typebox'
import type { Library } from './graphics-library.ts'
import { seeAsHe } from './page-look.ts'
import type { Pages } from './page-place.ts'

export const CHARTS=`# Charts

Values, times, costs, chances and conditions become a chart, and a chart is composed from ready parts with the tool chart. You never draw one yourself, and you never use a table, QuickView, Chart or Draw for it. The tool page is for the other matter: a thing and how it works, a place, a process.

People who live with a question have long had their chart for it: hours across and one row for each condition, coloured by how good it is, for a weather or work window; a curve with the limit that matters; bars from one line for sums. Ask yourself which chart the best app or book of this field would show, and compose that one. Do not invent another, no scene, no game. It is rich because every row tells something that matters, and quiet because nothing else is there.

spec is JSON: {"x":..., "span":..., "rows":[...], "key":[...]}. All rows share the one axis x.
- x, one of: {"hours":true,"from":18,"count":13} columns of an hour, 24 is midnight, 30 is 6 am. {"names":["Mon","Tue"],"from":0,"count":2} columns with names of at most 5 letters. {"from":0,"to":50,"ticks":[[0,"0"],[25,"25 h"],[50,"50 h"]]} a scale of numbers, with the unit in the names; add "name" for what it is when nothing else says so. At most 15 columns.
- span: {"from":19,"to":24,"text":"best"} a bracket over the stretch that is the answer. Only with columns.
- Rows with columns: {"name":"Cloud","unit":"%","limits":[10,30,60],"cells":[0,5,40]} one value for each column. limits are the last good, fair and poor value, rising when less is better, falling when more is better; what lies beyond is bad. They come from your sources or from the rule of thumb of the field. Without limits the row is plain information, such as a temperature. "unsure":[0,0,1] hatches where sources disagree. {"name":"Light","strip":[{"to":19,"tone":"day","text":"dusk"},{"to":30,"tone":"dark","text":["no moon","dark"]}]} stretches instead of values; several texts are tried from long to short. {"group":"Sky","first":true} is a small heading over the rows that follow.
- Rows with a scale: {"name":"Buy","above":1,"note":"$52,421 paid","bar":[{"to":36421,"tone":"soft","text":"$36,421 gone"},{"from":36421,"to":52421,"tone":"accent","text":"$16,000 car"}]} parts behind each other. above puts the name over the bar, for up to four bars with long names; without it the name stands beside and the note behind the bar, which keeps many bars small. When the same pair repeats in groups, name the case in the group and the thing in the row. {"name":"Home charger","above":1,"note":"4 to 10 hours","range":[4,10]} from the least to the most; give range rows a note with the numbers. {"height":210,"y":{"from":0,"to":60,"ticks":[0,[30,"30 min"],[60,"60 min"]]},"marks":[...]} a curve. Its marks: {"tone":"accent","area":[[x,y],...]}, {"tone":"b","line":[[x,y],...]}, both bent softly through four values and more unless they have "straight":1, for what jumps or runs in steps, {"band":[x1,x2],"tone":"accent"}, {"limit":y,"tone":"poor"}, {"point":[x,y],"text":["+19 min","mid-January"],"drop":1}, {"at":[x,y],"text":"name of a line","tone":"b"}. At most four points with text. With two or more lines give each its name with "at"; a single one is named by the title.
- tone: good fair poor bad for a judgement, accent for the answer, soft and quiet for the rest, a b c for lines that are compared, day dark moon for the sky.
- key: [["good","good"],["fair","fair"],["poor","poor"],["bad","bad"],["hatch","sources disagree"]], only the tones that stand in the chart, and only when it has colours that judge.
He watches the chart while you write it, in the order in which you write: x first, the rows from the top, and in each row tone, limits and y before the values.
The title says the answer, not the subject. Every number is one you checked. English is written as in the United States.`

const MARKS=['cells','strip','bar','range','marks','group']
/** What is wrong with a spec before anything is drawn, in words that help to put it right. */
export function specFault(spec:any):string|null{
  if(!spec||typeof spec!=='object'||!spec.x||!Array.isArray(spec.rows)||!spec.rows.length)return 'spec needs x and rows'
  const n=spec.x.count
  if(n!==undefined&&!(Number.isInteger(n)&&n>=1&&n<=15))return 'x.count goes from 1 to 15'
  if(n===undefined&&!(Number.isFinite(spec.x.from)&&Number.isFinite(spec.x.to)&&spec.x.to>spec.x.from))return 'x needs count, or from and to'
  if(spec.x.names&&spec.x.names.length!==n)return `x has ${spec.x.names.length} names for ${n} columns`
  if(spec.rows.length>18)return 'At most 18 rows: keep those that decide the answer'
  for(const r of spec.rows){
    const name=r?.name??r?.group??'without a name'
    if(!r||!MARKS.some(m=>r[m]!==undefined))return `The row ${name} has none of ${MARKS.join(', ')}`
    if(typeof r.unit==='string'&&r.unit.length>5)return `The row ${name}: unit has at most 5 letters, such as % mph °F k. Say the rest in under`
    if((r.cells||r.strip)&&!n)return `The row ${name} needs columns: give x a count`
    if(r.cells&&r.cells.length!==n)return `The row ${name} has ${r.cells.length} cells for ${n} columns`
    if(r.cells?.some((v:unknown)=>v!==null&&!Number.isFinite(v)))return `The row ${name}: a cell is a number or null. Words belong in a strip`
    if(r.limits&&!(Array.isArray(r.limits)&&r.limits.length===3&&r.limits.every(Number.isFinite)))return `The row ${name}: limits are three numbers, the last good, fair and poor value`
    if(r.range&&!(Array.isArray(r.range)&&r.range.length===2&&r.range[0]<=r.range[1]))return `The row ${name}: range is [least, most]`
    if(r.marks&&!(Number.isFinite(r.y?.from)&&Number.isFinite(r.y?.to)))return `The row ${name}: marks need y with from and to`
  }
  if(spec.rows.filter((r:any)=>r.above).length>4)return 'More than four bars with their names above make a chart too tall: leave out above, so that names stand beside and each note behind its bar'
  return null
}
const text=(s:string)=>s.replace(/&/g,'&amp;').replace(/</g,'&lt;')
export const chartPage=(a:{title:string,under:string,from:string},spec:object)=>`<div class="top"><h3>${text(a.title)}</h3><p class="soft">${text(a.under)}</p></div>\n<div id="c"></div>\n<p class="from">${text(a.from)}</p>\n<script>pi.chart(document.getElementById('c'),${JSON.stringify({...spec,alt:a.title}).replace(/</g,'\\u003c')})</script>`

export function registerChart(pi:any,pages:Pages,library:Library){
  const looks=new Map<string,number>()
  pi.registerTool({name:'chart',label:'Chart',
    description:'Composes a chart from ready parts and shows it to you as his phone will show it. Nothing reaches him before you put [[page:name]] into your last message.',
    promptSnippet:'Show values, times, costs or conditions as a chart',
    parameters:Type.Object({
      name:Type.String({maxLength:40}),
      answer:Type.String({minLength:20,maxLength:900,description:'The answer to his question in one to three sentences, in his language, with the numbers of your sources as [1]. He reads it at once, above the chart, so do not say it again in your last message'}),
      title:Type.String({maxLength:110,description:'The answer in a few words, at most 60 letters'}), under:Type.String({maxLength:160,description:'What, where and when, or what is measured, at most 80 letters'}),
      spec:Type.String({maxLength:12000,description:'The JSON'}),
      from:Type.String({maxLength:700,description:'In at most 300 letters, what he has to know to read it right: a rule of thumb you used, what is uncertain, the sources and when they were read'}),
    }),
    async execute(_id:string,a:any,_signal?:unknown,update?:any){
      update?.({content:[{type:'text',text:'drawing'}],details:{chart:a.name,step:'drawing'}})
      let spec:any; try { spec=JSON.parse(a.spec) } catch(e:any) { throw Error('spec is not valid JSON: '+e.message) }
      const fault=specFault(spec); if(fault)throw Error(fault)
      const at=Date.now(), html=chartPage(a,spec)
      // He has watched it being written, and sees it from now on as the page that will stand in the answer.
      update?.({content:[{type:'text',text:'checking'}],details:{chart:a.name,step:'checking',html}})
      const seen=await seeAsHe(html,library,async()=>null,false), broken=seen?.faults.find(f=>f.startsWith('script error'))
      if(broken)throw Error(`The chart could not be drawn: ${broken}`)
      const n=(looks.get(a.name)??0)+1; looks.set(a.name,n); pages.keep(a.name,html)
      const end=`Then begin your last message with a line with only [[page:${a.name}]].`
      return {content:[{type:'text',text:seen?`${seen.faults.length?'Measured: '+seen.faults.join('; ')+'.':'Nothing measured wrong.'} Look at it as he would: does the eye find the answer, does every row matter, is a limit or a number wrong? ${n<2?'If something is weak, call chart again with the same name.':'This was the last look.'} ${end}`:`It is made. It could not be shown to you here, so hold its numbers against your facts once more. ${end}`},...(seen?[{type:'image',data:seen.images[0],mimeType:'image/jpeg'}]:[])],
        details:{chart:a.name,html,look:n,faults:seen?.faults??[],ms:Date.now()-at}}
    }})
}
