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
const MEMBERS:any=[{id:'shellington',name:'Shellington',role:'Astronomy and science',when:'Astrophotography, observing, sky events, telescopes, how nature works.'},{id:'peso',name:'Peso',role:'Family and outings',when:'School, camps, childcare, days out, trips, restaurants.'},
  {id:'tweak',name:'Tweak',role:'House and workshop',when:'Repairs, contractors, smart home, 3D printing, which product to buy, prices, warranty.'},{id:'inkling',name:'Professor Inkling',role:'Research and briefings',when:'Reading up, news, business, health care, politics, history, books.'},{id:'finances',name:'Dashi',role:'Finances',when:'Budget, bills, what renews, loans, insurance, taxes.'}]
const dry='Owner: Find me a quiet dehumidifier.\n\nTweak: Two fit under the stairs. I would take the 22-pint one: 42 dB, $189. The other is $30 cheaper.', lake='Owner: What could we do on Saturday?\n\nPeso: The lake. Leave at 9, picnic on the east side, home before 3.', moon='Owner: Is Saturday night good?\n\nShellington: Clear from 9 PM. The Moon sets at 10:40, so start with the Pleiades.'
/** With whom, what was said, what he writes now, and who may get it. */
const CASES:[string,string,string,string[]][]=[
  ['tweak',dry,'Does it drain by itself?',['stay']],['tweak',dry,'the small one',['stay']],['tweak',dry,'OK, order the 22-pint one',['stay']],['tweak',dry,'Hm, that is a lot of money. Anything cheaper?',['stay']],['tweak',dry,'and how loud is that compared to a fridge',['stay']],['tweak',dry,'yes',['stay']],['tweak',dry,'What about the warranty?',['stay']],['tweak',dry,'no, too big',['stay']],
  ['tweak',dry,'Good. So what is the plan for Saturday with the kids?',['peso']],['tweak',dry,'Different thing: when is the Orion nebula highest this week?',['shellington']],['tweak',dry,'What did we pay for car insurance last year?',['finances']],['tweak',dry,'Can you read up on the new solar tariffs for me?',['inkling']],
  ['tweak',dry,'Thanks, that is all.',['assistant']],['tweak',dry,'great, thank you!',['assistant','stay']],['tweak',dry,'Remind me tomorrow at 9 to call mom',['assistant']],
  ['peso',lake,'Is there parking?',['stay']],['peso',lake,'What if it rains?',['stay','shellington']],['peso',lake,'Too far. Something closer?',['stay']],['peso',lake,'and what should we pack',['stay']],['peso',lake,'The garage door is making a noise again',['tweak']],['peso',lake,'Which subscriptions renew in January?',['finances']],['peso',lake,'perfect, let us do that',['stay','assistant']],
  ['shellington',moon,'Which filter should I use?',['stay']],['shellington',moon,'How long should the exposures be?',['stay']],['shellington',moon,'My son asks why the Moon is sometimes orange',['stay']],['shellington',moon,'Where can we have dinner before that?',['peso']],['shellington',moon,'I need a new power supply for the mount, what should I buy?',['stay','tweak']],['shellington',moon,'What is in the news about the election?',['inkling']],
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
