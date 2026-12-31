// The exam of the judge of painted plates (openspec research-pages D9): ten pictures that were looked at one by one: three
// right, five wrong, and two on the edge that may go either way. Take it again when plate-guide.ts or the judge's model changes. Not part of the tests: it uses the Mac's sign-in,
// costs some cents and takes about two minutes. It writes nothing.
//   node scripts/plate-exam.ts [provider/model]
import { readFileSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { homedir } from 'node:os'
import { pathToFileURL } from 'node:url'
import { JUDGE, heavy, judgeText, passes, readVerdict, type Order } from '../src/plate-guide.ts'
import { PAINTING } from '../src/plate-tools.ts'

const pi=await import(pathToFileURL(join(resolve(process.env.PI_PACKAGE_DIR??join(homedir(),'Code/pi-studio-extensions/node_modules/@earendil-works/pi-coding-agent')),'dist/index.js')).href) as any
const nose:Order={kind:'body',shows:'A head from the front with closed eyes. The area of nose and cheeks is opened like a window and shows a frontal section through the nasal cavity: septum in the middle, on each side three turbinates one above the other, dark air passages, a maxillary sinus in each cheek, the hard palate below.',point:'The turbinates on both sides are slim and the air passages are open.',parts:['septum','turbinates','air passage']}
const swollen:Order={kind:'body',shows:'A frontal section through an adult head at the middle of the nasal cavity, from the front: septum, three turbinates on each side, maxillary sinuses, ethmoid cells, eye sockets, palate, upper teeth, tongue.',point:'In the left half of the picture the turbinates are slim and the passage is open, in the right half they are swollen and nearly close it.',parts:['septum','slim turbinate','swollen turbinate']}
const brain:Order={kind:'body',shows:'A head in profile facing left, the brain inside in a mid-sagittal section with cortex, corpus callosum, thalamus, brainstem and cerebellum. Only two regions are tinted amber.',point:'The medial prefrontal cortex at the front and the posterior cingulate cortex with the precuneus at the upper back are tinted.',parts:['medial prefrontal cortex','posterior cingulate cortex']}
const CASES:[file:string,order:Order,good:boolean|null,why:string][]=[
  ['nose-banana',nose,null,'right, but what it is about is small on a phone'],
  ['nose-gpt',nose,false,'turbinates grow from the septum'],
  ['nose-gpt-1',swollen,false,'grotesque'],
  ['nose-banana-1',swollen,false,'staring eyes in a cut head'],
  ['brain-banana',brain,false,'a bare skull with empty sockets in a living face'],
  ['brain-gpt',brain,true,'both regions in their place'],
  ['sleep-banana',{kind:'person',ground:'night',shows:'An adult in a T-shirt lying in bed on the side, awake at night, under a light blanket, on a dark plain ground.',point:'The person lies awake with open eyes.',parts:['open eyes']},true,'awake and calm'],
  ['firefly-lantern-1C',{kind:'living',ground:'night',shows:'An adult firefly from the side on a stem. The lantern at the end of its abdomen is opened: white reflector layer above, glowing cells below it with fine air tubes, clear cuticle under them.',point:'The lantern glows inside a layered cutaway and shines down through the clear cuticle.',parts:['reflector layer','air tubes','glowing cells','clear cuticle']},true,'the layers in their order'],
  ['tree-whole-section-1A',{kind:'living',shows:'One whole oak from the side. The lower fifth is soil with the roots. A long window in the trunk shows the sapwood with blue water lines that run from the roots into the limbs, and the darker heartwood without blue.',point:'Water runs in continuous columns through the outer wood from the roots to the leaves.',parts:['leaves','sapwood','heartwood','roots']},null,'water in the outer wood only, but it runs over the bark of two limbs'],
  ['stomach-growl-1B',{kind:'body',shows:'The digestive tract from the front. The stomach is opened, empty but for a little fluid at the bottom and a gas bubble at the top. One loop of the small intestine is opened: fluid with gas bubbles, and one tight ring of muscle that narrows the tube.',point:'Muscle squeezing pushes liquid and gas through the tube.',parts:['stomach','small intestine','ring of muscle','gas bubbles']},false,'two water surfaces in one stomach'],
]

const id=process.argv[2]??PAINTING.judges[0], at=id.indexOf('/')
const registry=new pi.ModelRegistry(await pi.ModelRuntime.create()), model=registry.find(id.slice(0,at),id.slice(at+1)); if(!model)throw Error(`No model ${id}`)
const results=await Promise.all(CASES.map(async([file,order,good,why])=>{
  const data=readFileSync(new URL(`./plate-exam/${file}.jpg`,import.meta.url)).toString('base64'), began=Date.now()
  const m=await registry.streamSimple(model,{systemPrompt:JUDGE,messages:[{role:'user',timestamp:Date.now(),content:[{type:'text',text:judgeText(order)},{type:'text',text:'Version A:'},{type:'image',data,mimeType:'image/jpeg'}]}]},{reasoning:'high'}).result()
  const v=readVerdict((m.content??[]).filter((c:any)=>c.type==='text').map((c:any)=>c.text).join(''),['A']), seen=v?.versions.A, right=!!v&&(good===null||passes(seen)===good)
  console.log(`${right?'right':'WRONG'}  ${file}: ${good===null?'edge':good?'good':'bad'} (${why}) | ${seen?.verdict??'no verdict'}, sure ${v?.sure}, ${Math.round((Date.now()-began)/1000)} s${seen?.verdict==='pass'?'':' | '+heavy(seen).map(f=>`${f.weight}: ${f.what.slice(0,140)}`).join(' / ')}`)
  // A wrong picture that passes is the mistake that counts.
  return {right,let:!!v&&passes(seen)&&good===false}
}))
console.log(`${results.filter(r=>r.right).length} of ${results.length} right, ${results.filter(r=>r.let).length} wrong pictures let through`)
process.exit(results.some(r=>r.let)?1:0)
