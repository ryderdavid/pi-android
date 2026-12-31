// Set PI_CARD_PREVIEW_ARGS to test the Mac JVM with no emulator or adb. Otherwise, with the emulator of tools/card-drawer.sh running (openspec draw-cards-without-the-phone, task 3.2):
//   PI_ELEMENTS=<pi-studio-extensions>/packages/pi-elements PI_DRAWER_OUT=<folder> node --test test/e2e/card-drawer.e2e.ts
// A throwaway daemon, the real pi-elements, and the app in the emulator as the only one that can draw. The assistant
// makes one card and checks the one that the package brings; every state of each has to come back as a picture. Not part of `npm test`: it needs the emulator.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { cpSync, existsSync, mkdirSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { studio } from '../studio-harness.ts'

const ELEMENTS=process.env.PI_ELEMENTS, SERIAL=process.env.PI_DRAWER_SERIAL??'emulator-5596', OUT=process.env.PI_DRAWER_OUT
const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
const adb=(...args:string[])=>execFileSync(process.env.ADB??'adb',['-s',SERIAL,...args],{encoding:'utf8'})
const until=async<T>(done:()=>T|Promise<T>,what:string,ms=60_000)=>{ for(const end=Date.now()+ms;Date.now()<end;await delay(100)){ const v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out: '+what) }
const words=(text:string)=>({component:'Words',text})
/** Two tabs, and a Fold in the second: what is drawn as it opens shows neither. */
const DOUBT={name:'Doubt',purpose:'Who somebody is, and what is not sure',title:'{{name}}',inputs:{name:'*text',verdict:'*text',fact:'*text',doubt:'*text'},
  parts:{component:'Column',children:[{component:'Words',role:'title',text:'{{name}}'},{component:'Box',tone:'accent',child:words('{{verdict}}')},
    {component:'Tabs',tabs:[{title:'Facts',child:words('{{fact}}')},{title:'Open doubts',child:{component:'Fold',label:'Why',head:words('Why it is not sure'),body:words('{{doubt}}')}}]}]},
  sample:{name:'Ada Example',verdict:'Probably her',fact:'Wrote two books on tides.',doubt:'Two people of this name work in the same field, and the second has no photo anywhere. '.repeat(6)}}

test('every state of a card is drawn by the app on the Mac, with nobody looking',{skip:!ELEMENTS&&'PI_ELEMENTS is not set'},async t=>{
  const extension=`import elements from ${JSON.stringify(join(ELEMENTS!,'extensions','index.ts'))}
export default pi => { pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer')); return elements(pi) }`
  const lab=await studio(t,{assistant:{times:TIMES,extension}} as any)
  const {Elements}=await import(join(ELEMENTS!,'src','elements.ts')), {CONTRACT}=await import(join(ELEMENTS!,'src','contract.ts'))
  new Elements(join(lab.assistantDir,'elements')).setClient(Object.fromEntries(Object.keys(CONTRACT.blocks).map(b=>[b,1])))
  const plan:any[]=[{tool:{name:'element',args:{action:'guide'}}},{tool:{name:'element',args:{action:'propose',definition:DOUBT,apart:true}}},{tool:{name:'element',args:{action:'check',name:'PersonProfile'}}},{text:'Both are made.'}]
  lab.scripts(()=>plan.shift()??{text:'done'})
  // The drawer is told where this daemon is. Nothing else is connected: no phone shows him.
  if(!process.env.PI_CARD_PREVIEW_ARGS){
    const port=new URL(lab.base).port, token=lab.headers.authorization.replace('Bearer ','')
    adb('shell','am','start','-n','pi.mac/app.pi.drawer.CardDrawerActivity','--es','endpoint',`http://10.0.2.2:${port}`,'--es','token',token)
    t.after(()=>{ try { adb('shell','am','force-stop','pi.mac') } catch {} })
    const screen=()=>{ try { adb('shell','uiautomator','dump','/data/local/tmp/drawer.xml'); return adb('shell','cat','/data/local/tmp/drawer.xml') } catch { return '' } }
    try { await until(()=>/Connected to|已连接/.test(screen()),'the drawer is connected',30_000) } catch(e){ console.log(screen().slice(0,900)); throw e }
  }
  await until(async()=>(await lab.api('agent/view')).json?.link==='live','the assistant')
  const began=Date.now()
  assert.equal((await lab.api('agent/send',{id:randomUUID(),text:'Make the two cards.'})).status,200)
  await until(async()=>{ const v:any=(await lab.api('agent/view')).json; return v?.mood!=='working'&&JSON.stringify(v.messages).includes('Both are made.') },'both cards',120_000)
  const took=Date.now()-began
  const results=lab.requests.flatMap((r:any)=>r.messages).filter((m:any)=>m.role==='tool').map((m:any)=>typeof m.content==='string'?m.content:m.content.map((c:any)=>c.text??'').join(''))
  const made=[...new Set(results.filter((x:string)=>x.includes('measured with its sample')))] as string[]
  console.log(made.map(x=>x.slice(0,700)).join('\n---\n')); console.log(`took ${took} ms`)
  assert.equal(made.length,2,results.map((x:string)=>x.slice(-500)).join('\n=====\n'))
  const folder=(name:string)=>{ const at=join(lab.assistantDir,'elements',name,'pictures'); return join(at,readdirSync(at)[0]!) }
  const pictures=(name:string)=>readdirSync(folder(name)).filter(f=>f.endsWith('.jpg')).sort()
  assert.deepEqual(pictures('Doubt'),['front-large.jpg','front-narrow.jpg','front-other.jpg','front-wide.jpg','open-narrow.jpg','tab-2-open-doubts-narrow.jpg'])
  assert.ok(pictures('PersonProfile').length>=5,pictures('PersonProfile').join())
  assert.doesNotMatch(made.join(),/cannot open tabs and Folds yet/)
  if(OUT){ mkdirSync(OUT,{recursive:true}); for(const name of ['Doubt','PersonProfile'])cpSync(folder(name),join(OUT,name),{recursive:true}) }
  assert.ok(took<60_000,`${took} ms`)
  assert.ok(existsSync(join(lab.assistantDir,'elements','Doubt','pictures','v1','drawn.json')))
})
