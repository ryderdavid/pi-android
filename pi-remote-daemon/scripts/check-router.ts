// Tries the question "whom is this message for" (openspec one-room D4) on invented conversations with the real small model.
// Not part of the tests: it uses the Mac's sign-in and costs one very short call for each case. It writes nothing.
//   node scripts/check-router.ts [provider/model]
import { join, resolve } from 'node:path'
import { homedir, tmpdir } from 'node:os'
import { mkdtempSync, rmSync } from 'node:fs'
import { pathToFileURL } from 'node:url'
import { DEFAULT_CLASSIFIER, MIN_PROBABILITY } from '../src/idea-auto.ts'
import { whomQuestion } from '../src/room-tools.ts'

const pi=await import(pathToFileURL(join(resolve(process.env.PI_PACKAGE_DIR??join(homedir(),'Code/pi-studio-extensions/node_modules/@earendil-works/pi-coding-agent')),'dist/index.js')).href) as any
const MEMBERS:any=[{id:'silverbrook',name:'Silverbrook',role:'Astronomy and science',when:'Astrophotography, observing, sky events, telescopes, how nature works.'},{id:'pavo',name:'Pavo',role:'Family and outings',when:'School, camps, childcare, days out, trips, restaurants.'},
  {id:'tilly',name:'Tilly',role:'House and workshop',when:'Repairs, contractors, smart home, 3D printing, which product to buy, prices, warranty.'},{id:'iverlyn',name:'Professor Iverlyn',role:'Research and briefings',when:'Reading up, news, business, health care, politics, history, books.'},{id:'fableton',name:'Della',role:'Finances',when:'Budget, bills, what renews, loans, insurance, taxes.'}]
const dry='Owner: Find me a quiet dehumidifier.\n\nTilly: Two fit under the stairs. I would take the 22-pint one: 42 dB, $189. The other is $30 cheaper.', lake='Owner: What could we do on Saturday?\n\nPavo: The lake. Leave at 9, picnic on the east side, home before 3.', moon='Owner: Is Saturday night good?\n\nSilverbrook: Clear from 9 PM. The Moon sets at 10:40, so start with the Pleiades.'
/** With whom, what was said, what he writes now, and who may get it. */
const CASES:[string,string,string,string[]][]=[
  ['tilly',dry,'Does it drain by itself?',['stay']],['tilly',dry,'the small one',['stay']],['tilly',dry,'OK, order the 22-pint one',['stay']],['tilly',dry,'Hm, that is a lot of money. Anything cheaper?',['stay']],['tilly',dry,'and how loud is that compared to a fridge',['stay']],['tilly',dry,'yes',['stay']],['tilly',dry,'What about the warranty?',['stay']],['tilly',dry,'no, too big',['stay']],
  ['tilly',dry,'Good. So what is the plan for Saturday with the kids?',['pavo']],['tilly',dry,'Different thing: when is the Orion nebula highest this week?',['silverbrook']],['tilly',dry,'What did we pay for car insurance last year?',['fableton']],['tilly',dry,'Can you read up on the new solar tariffs for me?',['iverlyn']],
  ['tilly',dry,'Thanks, that is all.',['assistant']],['tilly',dry,'great, thank you!',['assistant','stay']],['tilly',dry,'Remind me tomorrow at 9 to call mom',['assistant']],
  ['pavo',lake,'Is there parking?',['stay']],['pavo',lake,'What if it rains?',['stay','silverbrook']],['pavo',lake,'Too far. Something closer?',['stay']],['pavo',lake,'and what should we pack',['stay']],['pavo',lake,'The garage door is making a noise again',['tilly']],['pavo',lake,'Which subscriptions renew in January?',['fableton']],['pavo',lake,'perfect, let us do that',['stay','assistant']],
  ['silverbrook',moon,'Which filter should I use?',['stay']],['silverbrook',moon,'How long should the exposures be?',['stay']],['silverbrook',moon,'My son asks why the Moon is sometimes orange',['stay']],['silverbrook',moon,'Where can we have dinner before that?',['pavo']],['silverbrook',moon,'I need a new power supply for the mount, what should I buy?',['stay','tilly']],['silverbrook',moon,'What is in the news about the election?',['iverlyn']],
]
const [provider,...id]=(process.argv[2]??DEFAULT_CLASSIFIER).split('/'), credential=pi.readStoredCredential(provider)
if(!credential)throw Error('No sign-in for '+provider)
const dir=mkdtempSync(join(tmpdir(),'router-')), no=()=>Promise.reject(Error('read only'))
try {
  const registry=new pi.ModelRegistry(await pi.ModelRuntime.create({credentials:{read:async(n:string)=>n===provider?credential:undefined,list:async()=>[{providerId:provider,type:credential.type}],modify:no,delete:no},modelsPath:null,modelsStorePath:join(dir,'m.json'),allowModelNetwork:false}))
  const model=registry.findOfType('classifier',provider,id.join('/'))
  if(!model)throw Error('This Pi does not know the model')
  const times:number[]=[]; let wrong=0, timid=0
  for(const [who,previous,message,want] of CASES){
    const at=Date.now(), r=await registry.classify(model,{state:{message,previous},questions:{who:whomQuestion(MEMBERS,who)}},{signal:AbortSignal.timeout(8000)}).catch((e:Error)=>({error:e.message}))
    const ms=Date.now()-at, a=(r as any).answers?.who, sure=a?.probabilities?.[a?.choice]??0, got=a&&sure>=MIN_PROBABILITY&&ms<1500?a.choice:'stay'
    times.push(ms); const ok=want.includes(got); if(!ok)got==='stay'?timid++:wrong++
    if(!ok||!a)console.log(`${ok?'  ':'! '}${who} <- "${message}": ${a?`${a.choice} ${sure.toFixed(2)}`:(r as any).error??(r as any).errorMessage??'no answer'}, ${ms} ms, wanted ${want.join(' or ')}`)
  }
  times.sort((a,b)=>a-b)
  console.log(`${CASES.length} cases. Sent to the wrong one: ${wrong}. Stayed although it should have moved: ${timid}. Time: middle ${times[times.length>>1]} ms, longest ${times.at(-1)} ms`)
} finally { rmSync(dir,{recursive:true,force:true}) }
