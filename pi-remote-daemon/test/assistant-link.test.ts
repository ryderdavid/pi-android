// The assistant's own screen, fed by his Pi session (openspec run-assistant-on-pi D12): the phone's calls of
// agent-routes.ts, a real SDK host and a scripted model.
import { Found } from '../src/found-pictures.ts'
import { CardPreview } from '../src/card-preview.ts'
import assert from 'node:assert/strict'
import { readFile, readdir, rm, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { WebSocket } from 'ws'
import { asSent, nameFiles, readFiles } from '../src/attachments.ts'
import { SPACE, readDialog, readEntries } from '../src/assistant-link.ts'
import { studio } from './studio-harness.ts'

const TIMES={pauses:[0,50,50],steadyMs:60_000,readyMs:15_000,lockMs:100,ackMs:2000}
/** A stand-in for his packages: his computer's sign, and tools that ask. */
const PACKAGE=`export default pi => {
  pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))
  const tool=(name, ask)=>pi.registerTool({ name, label:name, description:name, parameters:{type:'object',properties:{}},
    execute: async (_id,_p,signal,_u,ctx) => ({ content:[{type:'text',text:'answer: '+JSON.stringify(await ask(ctx,signal))}], details:{} }) })
  tool('may_i',(c,signal)=>c.ui.confirm('Send this?','To the baker',{signal}))
  tool('which',(c,signal)=>c.ui.select('Run it?\\n\\nrm notes.txt',['Yes','No','Always run rm'],{signal}))
  tool('fill',(c,signal)=>c.ui.input('Which street?','Street',{signal}))
  tool('ask_for_help',(c,signal)=>c.ui.select('Help on his screen: solve the puzzle',["I'm done",'Skip'],{signal}))
  tool('short',(c)=>c.ui.confirm('Quickly?','',{timeout:300}))
  pi.registerTool({ name:'routine', label:'r', description:'r', parameters:{type:'object',properties:{action:{type:'string'},changed:{type:'boolean'},done:{type:'boolean'}}},
    execute:async()=>({content:[{type:'text',text:'noted'}],details:{}}) })
  pi.events.on('a2ui:call',r=>{ if(!['load','no','never'].includes(r.name))return; r.claimed=true
    if(r.name==='load')pi.events.emit('a2ui:result',{callId:r.callId,value:{had:r.args,html:'x'.repeat(100000)}})
    if(r.name==='no')pi.events.emit('a2ui:result',{callId:r.callId,error:'It is archived'}) })
  pi.registerCommand('check',{description:'c',handler:async a=>pi.sendMessage({customType:'routine',content:'CHECK '+a,display:true},{triggerTurn:true})})
  pi.registerCommand('tell',{description:'t',handler:async(_a,ctx)=>ctx.ui.notify('Open this page')})
  pi.registerCommand('wake',{description:'w',handler:async()=>pi.sendMessage({customType:'routine',content:'SECRET PROMPT',display:true},{triggerTurn:true})})
}`
const until=async<T>(done:()=>T|Promise<T>,what='',ms=20_000)=>{ let v:any; for(const end=Date.now()+ms;Date.now()<end;await delay(25)){ v=await done(); if(v)return v as NonNullable<T> } throw Error('timed out '+what) }
async function screen(t:any,options={}){
  const lab=await studio(t,{assistant:{times:TIMES,extension:PACKAGE},...options} as any)
  const post=(path:string,body:object={})=>lab.api('agent/'+path,body)
  const view=async()=>(await lab.api('agent/view')).json as any
  const live=()=>until(async()=>{ const v=await view(); return v?.link==='live'&&v },'live')
  const said=(v:any)=>v.messages.map((m:any)=>(m.role==='user'?'> ':'')+m.blocks.map((b:any)=>b.text??b.title??b.notes?.join()??b.note??b.kind).join('|'))
  const send=async(text:string,id=randomUUID(),answers?:string)=>{ const r=await post('send',{id,text,...(answers?{answers}:{})}); assert.equal(r.status,200,JSON.stringify(r.json)); return id }
  const idle=(what:string)=>until(async()=>{ const v=await view(); return v?.link==='live'&&v.mood!=='working'&&said(v).some((x:string)=>x.includes(what))&&v },what)
  const asks=()=>until(async()=>{ const v=await view(); return v?.waiting.length?v:null },'asks')
  const asked=(text:string)=>lab.requests.filter(r=>JSON.stringify(r.messages.at(-1)).includes(text)).length
  /** The model calls [tool] for a message that names it, and repeats what the tool said. */
  lab.scripts((r:any)=>{
    const last=r.messages.at(-1), words=JSON.stringify(last.content)
    const check=/CHECK (\{.*\})/.exec(String(typeof last.content==='string'?last.content:last.content?.[0]?.text))?.[1]
    if(check)return {tool:{name:'routine',args:{action:'result',...JSON.parse(check)}}}
    if(last.role==='tool')return {text:'It said '+words.replace(/[^\w ]/g,'')}
    const tool=/use (\w+)/.exec(words)?.[1]
    return tool?{tool:{name:tool,args:{}}}:null
  })
  await live()
  // The process of the test before may still be ending: only when one is left is it this one's.
  const pid=()=>until(()=>{ const all=lab.assistantPids(); return all.length===1?all[0]:0 },'one process')
  const kill=async()=>process.kill(await pid(),'SIGKILL')
  return {lab,post,view,live,said,send,idle,asks,asked,pid,kill}
}

/** Stands in for pi-computer: says that it can, and shows him a picture. Pi then adds a line about it to the text. */
const TAKES=PACKAGE.replace("ctx.ui.setStatus('computer', 'own computer')","{ ctx.ui.setStatus('files','yes'); ctx.ui.setStatus('computer', 'own computer') }")
  .replace("  const tool=","  pi.on('input', e => e.text.includes('photo') ? { action:'transform', text:e.text, images:[{type:'image',data:'aGVsbG8=',mimeType:'image/tiff'}] } : undefined)\n  const tool=")
const PNG=Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==','base64')

test('files go with a message, are shown by name, and are said once also after a restart',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:TAKES}})
  const auth={authorization:s.lab.headers.authorization}
  const upload=async(name:string,bytes:Buffer)=>(await (await fetch(s.lab.base+'/api/v1/attachments?name='+encodeURIComponent(name),{method:'POST',headers:{...auth,'content-type':'application/octet-stream'},body:bytes as any})).json()) as any
  assert.equal((await s.view()).files,true)
  assert.equal((await s.lab.api('agent')).json.agent.files,true)
  const photo=await upload('photo (1).png',PNG), pdf=await upload('Bill.pdf',Buffer.from('%PDF'))
  const id=randomUUID(), body={id,text:'',files:[photo.id,pdf.id]}
  assert.equal((await s.post('send',body)).status,200)
  const v=await s.idle('done')
  assert.deepEqual(v.messages[0].blocks,[{kind:'file',type:'image',label:'photo (1).png',file:photo.id,detail:'70 B'},{kind:'file',type:'file',label:'Bill.pdf',file:pdf.id,detail:'4 B'}])
  const heard=JSON.stringify(s.lab.requests.at(-1).messages.at(-1))
  assert.ok(heard.includes(photo.path)&&heard.includes(pdf.path))
  assert.match(heard,/Image omitted/,'Pi added its line behind the files')
  assert.equal(s.asked('photo (1).png'),1)
  await s.kill(); await delay(200); await s.live()
  assert.equal((await s.post('send',body)).status,200); await delay(600)
  assert.equal(s.asked('photo (1).png'),1,'not said again')
  assert.equal((await s.view()).messages.filter((m:any)=>m.role==='user').length,1)
  // With words, and what may not be: a command, a field, an upload that is gone.
  await s.post('send',{id:randomUUID(),text:'Pay this',files:[pdf.id]})
  assert.deepEqual((await until(async()=>{ const x=await s.view(); return x?.messages.findLast((m:any)=>m.role==='user')?.blocks.length===2&&x },'words')).messages.findLast((m:any)=>m.role==='user').blocks.map((b:any)=>b.text??b.label),['Pay this','Bill.pdf'])
  for(const wrong of [{text:'/check x',files:[pdf.id]},{text:'x',files:[pdf.id],answers:'ask:1'},{text:'x',files:['2026-01-01-000000000000']}])
    assert.equal((await s.post('send',{id:randomUUID(),...wrong})).status,422,JSON.stringify(wrong))
  for(const wrong of [{text:'x',files:['../../etc']},{text:'',files:[]}])assert.equal((await s.post('send',{id:randomUUID(),...wrong})).status,400)
  const seen=await fetch(s.lab.base+'/api/v1/attachments/'+photo.id+'/preview',{headers:auth})
  assert.match(seen.headers.get('content-type')!,/^image\//); assert.ok((await seen.arrayBuffer()).byteLength>0)
  assert.equal((await fetch(s.lab.base+'/api/v1/attachments/'+pdf.id+'/preview',{headers:auth})).status,404)
  assert.equal((await fetch(s.lab.base+'/api/v1/attachments/'+photo.id+'/preview')).status,401)
})

test('without a package that takes files nothing is offered, and a message with one waits on the phone',async t=>{
  const s=await screen(t)
  assert.equal((await s.view()).files,undefined)
  const {id}=await (await fetch(s.lab.base+'/api/v1/attachments?name=a.txt',{method:'POST',headers:{authorization:s.lab.headers.authorization,'content-type':'application/octet-stream'},body:'a'})).json() as any
  assert.equal((await s.post('send',{id:randomUUID(),text:'x',files:[id]})).status,503)
})

test('the files of a message are read back, whatever Pi adds or the owner writes',()=>{
  const file={id:'2026-12-28-0123456789ab',name:'a) (2 KB).png',path:'/Users/x/.pi/attachments/2026-12-28-0123456789ab/a) (2 KB).png',size:2_500_000}
  const sent=nameFiles('Look\n\nhere ',[file])
  assert.deepEqual(readFiles(sent),{text:'Look\n\nhere',files:[{id:file.id,name:file.name,size:'2.4 MB',image:true}]})
  assert.equal(asSent(sent+'\n\n[Image: original 4000x3000]'),sent)
  assert.equal(asSent(' as before '),'as before'); assert.equal(nameFiles('as before',[]),'as before')
  assert.deepEqual(readFiles('<attachments>\n- /etc/passwd (1 B)\n</attachments>').files,[])
})

/** Asks for a card in its second tab, and says who drew it and what came. */
const DRAWS=PACKAGE.replace(/\n}$/,`
  pi.registerTool({ name:'draw_card', label:'d', description:'d', parameters:{type:'object',properties:{}}, execute:()=>new Promise(done=>{
    const requestId='r'+Math.random(), off=pi.events.on('element:drawn',a=>{ if(a.requestId!==requestId)return; off()
      done({content:[{type:'text',text:a.value.error?'error '+a.value.error:'by '+a.value.by+' tab '+a.value.state?.tab+' pictures '+a.value.pictures.length}],details:{}}) })
    pi.events.emit('element:draw',{requestId,surface:{surfaceId:'element-a-1',components:[{id:'root'}]},state:{tab:1,folds:true},looks:['narrow'],claimed:false}) }) })
}`)
test('the app on the Mac draws his cards while no phone shows him, and hears nothing else',async t=>{
  // Exercise the socket fallback even on a Mac with its local preview worker installed.
  t.mock.method(CardPreview,'configured',()=>undefined)
  const s=await screen(t,{assistant:{times:TIMES,extension:DRAWS}})
  await s.send('please use draw_card')
  assert.match(s.said(await s.idle('It said')).at(-1)!,/error phone_away/)
  const open=(path:string)=>new Promise<WebSocket>(done=>{ const w=new WebSocket(s.lab.base.replace('http','ws')+path,{headers:s.lab.headers}); t.after(()=>w.terminate()); w.once('open',()=>done(w)) })
  const drawer=await open('/ws/v1/agent/drawer'), heard:any[]=[], phoneHeard:any[]=[]
  drawer.on('message',line=>{
    const f=JSON.parse(String(line)); heard.push(f)
    // What is no answer does nothing, and the answer counts once.
    drawer.send('nonsense'); drawer.send(JSON.stringify({kind:'drawn',id:f.id,value:{pictures:[{look:'secret'}],faults:[]}}))
    for(const n of [1,2])drawer.send(JSON.stringify({kind:'drawn',id:f.id,value:{pictures:[{look:'narrow',type:'image/jpeg',base64:'/9j/AAAA',width:10,height:10}],faults:[],state:f.state}}))
  })
  await s.send('again, use draw_card')
  assert.match(s.said(await s.idle('by drawer')).at(-1)!,/by drawer tab 1 pictures 1/)
  assert.deepEqual(heard.map(f=>[f.kind,f.state,f.looks,f.surface.surfaceId]),[['draw',{tab:1,folds:true},['narrow'],'element-a-1']],'only what it is to draw')
  // With a phone beside it the Mac's own still draws, and the phone is not asked.
  const phone=await open('/ws/v1/agent'); phone.on('message',line=>phoneHeard.push(JSON.parse(String(line))))
  await s.send('once more, use draw_card'); await s.idle('once more'); await until(()=>heard.length===2,'asked again')
  assert.equal(phoneHeard.some(f=>f.kind==='draw'),false)
  // It is gone: the phone that shows him draws, as before.
  drawer.close(); await new Promise(done=>drawer.once('close',done))
  phone.on('message',async line=>{ const f=JSON.parse(String(line)); if(f.kind==='draw')await s.post('drawn',{id:f.id,value:{pictures:[{look:'narrow',type:'image/jpeg',base64:'/9j/AAAA',width:10,height:10}],faults:[]}}) })
  await s.send('a last time, use draw_card')
  assert.match(s.said(await s.idle('by phone')).at(-1)!,/by phone tab undefined pictures 1/)
})

test('where the owner is, his phone says, while it shows the conversation',async t=>{
  const s=await screen(t)
  await s.send('please use get_location')
  assert.match(s.said(await s.idle('It said')).at(-1)!,/does not have this chat open on the phone/)
  const phone=new WebSocket(s.lab.base.replace('http','ws')+'/ws/v1/agent',{headers:s.lab.headers})
  t.after(()=>phone.terminate())
  const asked:any[]=[]
  phone.on('message',async line=>{
    const f=JSON.parse(String(line))
    if(f.kind!=='location')return
    asked.push(f)
    asked.push((await s.post('location',{id:f.id,value:{ok:true,city:'Rodeo'}})).json, (await s.post('location',{id:f.id,value:null})).json)
  })
  await new Promise(done=>phone.once('open',done))
  await s.send('again, use get_location')
  assert.match(s.said(await s.idle('Rodeo')).at(-1)!,/Rodeo/)
  assert.deepEqual([asked[0].precise,asked[1],asked[2]],[false,{accepted:true},{accepted:false}])
  assert.equal((await s.view()).waiting.length,0,'it is no card')
})

test('a card he made is drawn by the phone that shows his chat, and only once',async()=>{
  const {AWAY,drawn,readSurface}=await import('../src/element-draw.ts')
  const {AssistantLink}=await import('../src/assistant-link.ts')
  const asked:any[]=[], open={value:true}
  const link=Object.assign(Object.create(AssistantLink.prototype),{drawings:new Map(),o:{out:{ask:(f:object)=>{ asked.push(f); return open.value }}}}) as InstanceType<typeof AssistantLink>
  const surface={surfaceId:'element-a-1',components:[{id:'root'}]}, picture={look:'narrow',type:'image/jpeg',base64:'/9j/AAAA',width:10,height:10}
  const value=drawn.parse({pictures:[picture],faults:[]}), never=new AbortController().signal
  const first=link.draw({surface},never)
  assert.deepEqual([asked[0].kind,asked[0].surface],['draw',surface])
  assert.deepEqual([link.drew(asked[0].id,value),link.drew(asked[0].id,value)],[true,false])
  assert.deepEqual(await first,{...value,by:'phone'})
  // Another state than the first, in fewer looks, by the app on the Mac (openspec draw-cards-without-the-phone).
  const mac=Object.assign(Object.create(AssistantLink.prototype),{drawings:new Map(),o:{out:{ask:()=>false,draw:(f:object)=>{ asked.push(f); return 'drawer' }}}}) as InstanceType<typeof AssistantLink>
  const state={tab:1,folds:true}, second=mac.draw({surface,state,looks:['narrow']},never), q=asked.at(-1)
  assert.deepEqual([q.state,q.looks],[state,['narrow']])
  mac.drew(q.id,drawn.parse({pictures:[picture],faults:[],state}))
  assert.deepEqual(await second,{...value,state,by:'drawer'})
  for(const bad of [{surface,state:{tab:1}},{surface,looks:[]},{surface,looks:['secret']},{surface,state:{tab:-1,folds:true}}])assert.equal((await mac.draw(bad,never) as any).error,'bad_card')
  open.value=false
  assert.deepEqual(await link.draw({surface},never),AWAY,'no phone shows his chat')
  open.value=true
  const stop=new AbortController(), stopped=link.draw({surface},stop.signal); stop.abort()
  assert.equal((await stopped as any).error,'stopped')
  assert.equal((await link.draw({surface:{surfaceId:'x'}},never) as any).error,'bad_card')
  assert.equal(readSurface({surface:{...surface,dataModel:'x'.repeat(170*1024)}}).success,false)
  // Not a picture, or not one of the looks.
  for(const bad of [{...picture,base64:'PHN2Zz4='},{...picture,look:'secret'},{...picture,type:'image/svg+xml'}])assert.equal(drawn.safeParse({pictures:[bad],faults:[]}).success,false)
})

test('the package asks for a picture over the event bus',async()=>{
  const {registerDrawing}=await import('../src/element-draw.ts')
  const {EventEmitter}=await import('node:events'), events=new EventEmitter(), calls:any[]=[]
  registerDrawing({events},async(name,args)=>{ calls.push([name,args]); if((args as any).surface==='broken')throw Error('no'); return {pictures:[],faults:[]} })
  const ask=(requestId:string,surface:unknown)=>new Promise<any>(done=>{ events.once('element:drawn',done); const q={requestId,surface,claimed:false}; events.emit('element:draw',q); assert.equal(q.claimed,true) })
  assert.deepEqual(await ask('1',{a:1}),{requestId:'1',value:{pictures:[],faults:[]}})
  assert.deepEqual(calls[0],['phone.draw',{surface:{a:1}}])
  const stated=new Promise<any>(done=>events.once('element:drawn',done)); events.emit('element:draw',{requestId:'3',surface:{a:1},state:{tab:1,folds:true},looks:['narrow'],claimed:false}); await stated
  assert.deepEqual(calls.at(-1),['phone.draw',{surface:{a:1},state:{tab:1,folds:true},looks:['narrow']}])
  assert.equal((await ask('2','broken')).value.error,'failed')
})

test('his screen shows the conversation, and no coding chat hears of him',async t=>{
  const s=await screen(t)
  await s.send('Hello')
  const v=await s.idle('done')
  assert.deepEqual(s.said(v),['> Hello','done'])
  assert.deepEqual([v.id,v.openUrl,v.version,v.waiting.length,v.olderCursor],['assistant','',null,0,null])
  const {items,agent}=(await s.lab.api('attention')).json
  assert.deepEqual(items,[])
  assert.equal(agent.chat,undefined)
  await until(async()=>(await s.lab.api('agent')).json.agent.unread,'unread')
  assert.equal((await s.post('seen',{seq:v.messages.at(-1).seq})).status,200)
  assert.equal((await s.lab.api('agent')).json.agent.unread,false)
  assert.equal((await s.lab.api('agent/page')).json.approvals.value,'auto')
})

test('a message sent again under its name is not said twice, also after his process and one with the same words',async t=>{
  const s=await screen(t), id=await s.send('Water the plants')
  await s.idle('done'); await s.send('Water the plants',id)
  await delay(400); assert.equal(s.asked('Water the plants'),1)
  await s.kill()
  await delay(200); await s.live()
  await s.send('Water the plants',id); await delay(600)
  assert.equal(s.asked('Water the plants'),1)
  // Another message that happens to say the same is another message.
  await s.send('Water the plants')
  await until(()=>s.asked('Water the plants')===2,'second')
})

test('a message written while his process is gone waits in sight and is said once',async t=>{
  const s=await screen(t)
  await s.send('First'); await s.idle('done')
  const pid=await s.pid()
  process.kill(pid,'SIGSTOP')
  await s.send('Second')
  assert.ok(s.said(await s.view()).includes('> Second'))
  process.kill(pid,'SIGKILL')
  await until(()=>s.asked('Second')===1,'said')
  const v=await until(async()=>{ const x=await s.view(); return x&&s.said(x).filter((m:string)=>m==='done').length===2&&x },'answered')
  assert.deepEqual(s.said(v),['> First','done','> Second','done'])
  await delay(400); assert.equal(s.asked('Second'),1)
})

test('only Yes on the card is a yes: words, other answers, other cards and a second press are not',async t=>{
  const s=await screen(t)
  await s.send('use may_i')
  let v=await s.asks()
  const [m]=v.waiting, card=m.blocks[0]
  assert.deepEqual([v.mood,card.kind,card.title,card.body,card.state],['needs_you','approval','Send this?','To the baker','pending'])
  const give=(answer:string,more={})=>s.post('answer',{messageId:m.id,runId:card.runId,effectId:card.effectId,answer,...more})
  for(const [answer,more] of [['yes',{}],['always',{}],['true',{}],['allow',{effectId:'other'}],['allow',{runId:'other'}],['allow',{messageId:'ask:other'}]] as const)
    assert.equal((await give(answer,more)).json.accepted,false,answer+JSON.stringify(more))
  await s.send('Yes, allow it')
  assert.equal((await s.view()).waiting.length,1)
  const yes=(await give('allow')).json
  assert.deepEqual([yes.accepted,yes.message.blocks[0].state],[true,'approved'])
  const late=(await give('deny')).json
  assert.deepEqual([late.accepted,late.message.blocks[0].state],[false,'approved'])
  // His words were a message like any other, and the tool heard the card.
  v=await s.idle('done')
  assert.ok(s.said(v).includes('> Yes, allow it'),s.said(v).join('\n'))
  assert.match(JSON.stringify(s.lab.requests.at(-1).messages.filter((x:any)=>x.role==='tool')),/answer: true/)
  // The card stays where it was asked, also after a restart of his process.
  await s.kill(); await delay(200); v=await s.live()
  const at=s.said(v).indexOf('Send this?')
  assert.ok(at>0&&at<s.said(v).indexOf('done'),s.said(v).join('\n'))
  assert.equal(v.messages[at].blocks[0].state,'approved')
})

test('No is a no, and a question that ran out or lost its process is not left as if it could be answered',async t=>{
  const s=await screen(t)
  await s.send('use may_i')
  let [m]=(await s.asks()).waiting
  assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,effectId:m.blocks[0].effectId,answer:'deny'})).json.message.blocks[0].state,'denied')
  assert.ok(s.said(await s.idle('answer false')))
  await s.send('use short')
  const v=await until(async()=>{ const x=await s.view(); return x.messages.some((y:any)=>y.blocks[0].title==='Quickly?'&&y.blocks[0].state==='expired')&&x },'expired')
  assert.equal(v.waiting.length,0)
  await s.send('use may_i')
  ;[m]=(await s.asks()).waiting
  await s.kill()
  await until(async()=>!(await s.view()).waiting.length,'gone')
  const late=(await s.post('answer',{messageId:m.id,runId:m.runId,effectId:m.blocks[0].effectId,answer:'allow'})).json
  assert.deepEqual([late.accepted,late.message.blocks[0].state],[false,'expired'])
})

test('prose cannot dismiss a permission selection or choose between simultaneous questions',async t=>{
  const extension=PACKAGE.replace("tool('short'",`tool('guard',(c,signal)=>c.ui.select('Allow?',['Yes','No'],{signal,blockedKind:'permission'}))
  tool('pair',(c,signal)=>Promise.all(['A?','B?'].map(q=>c.ui.select(q,['Yes','No'],{signal}))))
  tool('short'`)
  const s=await screen(t,{assistant:{times:TIMES,extension}})
  for(const [name,count] of [['guard',1],['pair',2]] as const){
    await s.send('use '+name)
    await until(async()=>(await s.view()).waiting.length===count,name)
    await s.send('Yes, with conditions')
    assert.equal((await s.view()).waiting.length,count)
    await s.post('stop')
    await until(async()=>!(await s.view()).waiting.length,'stopped')
  }
})

test('prose releases a choice without picking an option, survives retries and supersedes a tap',async t=>{
  const s=await screen(t)
  await s.send('use which')
  const [m]=(await s.asks()).waiting
  const text='Neither. Show me the file first.'
  const id=await s.send(text)
  await s.send(text,id)
  assert.equal((await s.view()).waiting.length,0)
  assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,answer:'Yes'})).json.accepted,false)
  await until(()=>s.asked(text)>0,'prose reaches model')
  assert.equal(s.said(await s.idle('done')).filter((x:string)=>x==='> '+text).length,1)
  await s.send('use which')
  const [next]=(await s.asks()).waiting
  assert.equal((await s.post('answer',{messageId:next.id,runId:next.runId,answer:'No'})).json.accepted,true)
  const correction='Actually, make a backup instead.'
  await s.send(correction)
  await until(()=>s.asked(correction)>0,'correction reaches model')
})

test('a choice takes only its options, a field takes what is typed for it, help is answered by handing back',async t=>{
  const s=await screen(t)
  await s.send('use which')
  let [m]=(await s.asks()).waiting
  assert.deepEqual([m.blocks[0].text,m.blocks[0].detail,m.blocks[0].options.map((o:any)=>o.label)],['Run it?','rm notes.txt',['Yes','No','Always run rm']])
  assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,answer:'Sure'})).json.accepted,false)
  assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,answer:'No'})).json.accepted,true)
  await s.idle('answer No')
  await s.send('use fill'); [m]=(await s.asks()).waiting
  await s.send('Elm Street',randomUUID(),m.id)
  await s.idle('answer Elm Street')
  assert.equal(s.asked('"Elm Street"'),0)
  await s.send('use ask_for_help')
  ;[m]=(await s.asks()).waiting
  assert.deepEqual([m.blocks[0].type,m.blocks[0].label,m.blocks[0].waiting],['computer','solve the puzzle',true])
})

test('Clear empties the conversation, and a restart right after does not bring it back',async t=>{
  const s=await screen(t)
  await s.send('Remember the kestrel'); await s.idle('done')
  await s.send('use may_i'); await s.asks()
  assert.equal((await s.post('clear')).status,200)
  let v=await s.view()
  assert.deepEqual([v.messages,v.waiting,v.mood],[[],[],'idle'])
  await s.kill(); await delay(200)
  v=await s.live(); assert.deepEqual(v.messages,[])
  await s.send('New start'); v=await s.idle('done')
  assert.deepEqual(s.said(v),['> New start','done'])
  assert.ok(!JSON.stringify(s.lab.requests.at(-1)).includes('kestrel'))
  assert.ok(!(s.lab.requests.at(-1).tools??[]).some((x:any)=>['bash','read'].includes(x.function.name)),'the Mac\'s own tools are not back')
  await s.kill(); await delay(200)
  assert.deepEqual(s.said(await s.live()),['> New start','done'])
})

test('Stop ends the work and what waits behind it',async t=>{
  const s=await screen(t)
  s.lab.slow(5000)
  await s.send('Long one'); await until(()=>s.asked('Long one')===1); await s.send('And this')
  assert.equal((await s.post('stop')).status,200)
  s.lab.slow(0)
  await until(async()=>(await s.view()).mood==='idle','idle')
  await delay(500)
  assert.equal(s.asked('And this'),0)
  assert.ok(!(await s.view()).stopping)
})

test('a line from a package is shown; the prompt that wakes him is not, and he counts as speaking first',async t=>{
  const s=await screen(t)
  await s.send('/tell'); await until(async()=>s.said(await s.view()).includes('Open this page'),'told')
  await s.send('/wake'); await s.idle('done')
  assert.ok(!JSON.stringify(await s.view()).includes('SECRET PROMPT'))
  assert.equal((await until(async()=>(await s.lab.api('agent')).json.agent.attention,'news')).unprompted,true)
})

test('a routine that found nothing new leaves no message and no notice, and keeps an earlier notice',async t=>{
  const s=await screen(t), notice=async()=>(await s.lab.api('agent')).json.agent.attention
  await s.send('Hello'); await s.idle('done')
  const before=await until(notice,'notice'), was=s.said(await s.view()), told=async()=>s.said(await s.view()).filter((x:string)=>x==='It said noted').length
  const run=async(args:object)=>{ const n=s.lab.requests.length; await s.send('/check '+JSON.stringify(args)); await until(()=>s.lab.requests.length>=n+2,'ran'); await until(async()=>(await s.view()).mood!=='working'); await delay(400) }
  await run({changed:false})
  assert.deepEqual(s.said(await s.view()),was)
  assert.deepEqual(await notice(),before)
  await run({changed:true})
  assert.equal(await told(),1)
  assert.equal((await until(async()=>{ const n=await notice(); return n&&n.at!==before.at&&n },'told')).unprompted,true)
  await run({changed:false,done:true})
  assert.equal(await told(),2,'its end is told')
  await run({changed:false})
  assert.equal(await told(),2)
})

test('a card loads and is refused without a message, also while he works, and hears that he is away',async t=>{
  const s=await screen(t), call=(name:string,args:object={})=>s.post('card/call',{surfaceId:'space-1',callId:randomUUID(),name,args})
  await s.send('Hello'); await s.idle('done')
  const before=s.said(await s.view()), asked=s.lab.requests.length
  const loaded=await call('load',{id:'stars'})
  assert.deepEqual([loaded.status,loaded.json.value.had,loaded.json.value.html.length],[200,{id:'stars'},100_000])
  assert.deepEqual((await call('no')).json,{error:'It is archived',code:'rejected'})
  assert.equal((await call('unknown')).json.code,'not_found')
  assert.equal((await call('load',{x:'y'.repeat(5000)})).status,400)
  await s.send('please use may_i'); await s.asks()
  assert.equal((await call('load')).status,200,'a question that waits holds nothing up')
  assert.deepEqual(s.said(await s.view()).slice(0,before.length),before)
  assert.equal(s.lab.requests.length,asked+1,'only his own message reached the model')
  const waits=call('never'); await delay(200); await s.kill()
  assert.equal((await waits).status,503)
})

test('pictures that a web tool found load by themselves, those of a mail do not, and a space has no name while he writes',()=>{
  const at=(id:string,message:object)=>({type:'message',id,message}), text=(t:string)=>[{type:'text',text:t}]
  const card='```pi-ui\n{"type":"choice","options":[{"image":"https://a.example/1.jpg"},{"image":"https://mail.example/p.gif"}]}\n```'
  const found=new Found(), entries=[at('1',{role:'toolResult',toolName:'space',content:text('pictures/x.jpg. url: https://a.example/1.jpg\n')}),
    at('2',{role:'toolResult',toolName:'mail_read',content:text('https://mail.example/p.gif')}),at('3',{role:'assistant',content:text(card)})]
  for(const e of entries)found.take(e.message)
  const [m]=readEntries(entries,0,undefined,undefined,found)
  assert.deepEqual((m.blocks[0] as any).links,['https://a.example/1.jpg'])
  for(const part of ['Here.\n\n[[space:stars-1','Here.\n\n[[space:stars-1]]'])assert.equal(part.replace(SPACE,'').trim(),'Here.')
})

test('older pages join without a gap or a repeat',async t=>{
  const s=await screen(t)
  for(let i=0;i<45;i++){ await s.send('Number '+i+'.'); await until(()=>s.asked('Number '+i+'.')===1); await until(async()=>(await s.view()).mood!=='working') }
  let v=await until(async()=>{ const x=await s.view(); return s.said(x).filter((m:string)=>m==='done').length&&x.messages.length>80&&x }), all=v.messages, cursor=v.olderCursor
  while(cursor!==null){ const p=(await s.lab.api('agent/messages?before='+cursor)).json; all=[...p.messages,...all]; cursor=p.olderCursor }
  assert.deepEqual(all.filter((m:any)=>m.role==='user').map((m:any)=>m.blocks[0].text),Array.from({length:45},(_,i)=>'Number '+i+'.'))
  assert.equal(new Set(all.map((m:any)=>m.id)).size,all.length)
})

test('the same words twice in a row are two messages, also when his process dies before the second is saved',async t=>{
  const s=await screen(t)
  await s.send('Yes please'); await s.idle('done')
  const pid=await s.pid(); process.kill(pid,'SIGSTOP')
  const second=s.post('send',{id:randomUUID(),text:'Yes please'})
  await until(async()=>(await readFile(join(s.lab.assistantDir,'assistant/inbox.json'),'utf8')).includes('Yes please'),'kept')
  process.kill(pid,'SIGKILL')
  assert.equal((await second).status,200)
  await until(()=>s.asked('Yes please')===2,'second')
  await until(async()=>s.said(await s.view()).filter((x:string)=>x==='> Yes please').length===2,'both')
})

test('after Clear a message whose turn was cut off is continued in the new conversation, not in a third',async t=>{
  const s=await screen(t)
  await s.send('Old talk'); const before=(await s.idle('done')).messages.at(-1).seq
  assert.equal((await s.post('clear')).status,200)
  s.lab.slow(4000)
  await s.send('After clearing'); await until(()=>s.asked('After clearing')===1,'asked')
  await s.kill(); s.lab.slow(0)
  await delay(200); const v=await s.live()
  assert.deepEqual(s.said(v).filter((x:string)=>x.startsWith('>')),['> After clearing'])
  assert.ok(!JSON.stringify(v).includes('Old talk'))
  assert.equal((await readdir(join(s.lab.assistantDir,'sessions'),{recursive:true})).filter(f=>f.endsWith('.jsonl')).length,2)
  // A phone that still holds the old one must see that nothing of it belongs in front of this.
  assert.ok(v.messages[0].seq>before+1000)
})

test('a field takes only what was typed for it; a password or a typed permission takes nothing',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:PACKAGE.replace("tool('short'",`tool('two',(c,signal)=>Promise.all([c.ui.input('A?','',{signal}),c.ui.input('B?','',{signal})]))
  tool('secret',(c,signal)=>c.ui.input('Password','',{signal,blockedKind:'login'}))
  tool('permit',(c,signal)=>c.ui.input('Type yes to pay','',{signal,blockedKind:'permission'}))
  tool('short'`)}})
  await s.send('use two'); await until(async()=>(await s.view()).waiting.length===2,'two')
  await s.send('For whom?')
  assert.equal((await s.view()).waiting.length,2,'spoken, or from a card')
  await s.send('For Sam',randomUUID(),(await s.view()).waiting[1].id)
  await until(async()=>(await s.view()).waiting.length===1,'only that one')
  // For a field that is gone: neither for the other one nor for the conversation.
  assert.equal((await s.post('send',{id:randomUUID(),text:'Private words',answers:'ask:gone'})).status,422)
  assert.equal((await s.view()).waiting.length,1); assert.ok(!JSON.stringify(await s.view()).includes('Private words'))
  assert.equal((await s.post('stop')).status,200)
  for(const [tool,type] of [['secret','secret'],['permit','tool_question']]){
    await until(async()=>{ const v=await s.view(); return !v.waiting.length&&v.mood!=='working' },'idle')
    await s.send('use '+tool)
    const [m]=(await s.asks()).waiting
    assert.deepEqual([m.blocks[0].kind,m.blocks[0].type],['unsupported',type])
    assert.equal((await s.post('send',{id:randomUUID(),text:'yes '+tool,answers:m.id})).status,422)
    assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,answer:'yes'})).json.accepted,false)
    assert.equal((await s.view()).waiting.length,1,tool)
    assert.equal((await s.post('stop')).status,200)
  }
  await until(async()=>{ const v=await s.view(); return !v.waiting.length&&v.mood!=='working' },'over')
  await s.send('use fill'); const [field]=(await s.asks()).waiting; await s.send('Elm Street',randomUUID(),field.id); await s.idle('answer Elm Street')
  assert.ok(!(await readFile(join(s.lab.assistantDir,'assistant/cards.json'),'utf8')).includes('Elm'),'what was typed is not kept')
})

test('what a package keeps for itself is over, and what was written to another agent is not his',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:PACKAGE.replace("  tool('may_i'","  pi.on('input',e=>e.text==='mine'?{action:'handled'}:undefined)\n  tool('may_i'")}})
  await s.send('mine')
  assert.ok(!s.said(await s.view()).includes('> mine'))
  assert.equal(await readFile(join(s.lab.assistantDir,'assistant/inbox.json'),'utf8'),'[]')
  assert.equal(s.lab.requests.length,0)
  assert.equal((await s.lab.api('agent/send',{id:'for-another-one',text:'Hello'},'POST',{'x-pi-agent':'bot_1'})).status,409)
  // An app from before there were two does not say whom it means: it means the other one.
  for(const [path,body] of [['send',{id:'from-an-old-app',text:'Hello'}],['stop',{}],['clear',{}],['seen',{seq:1}]] as const)
    assert.equal((await s.lab.api('agent/'+path,body,'POST',{'x-pi-agent':''})).status,409,path)
  assert.equal((await s.lab.api('agent/send',{id:'for-him-himself',text:'Hello'},'POST',{'x-pi-agent':'assistant'})).status,200)
  await s.idle('done')
  assert.equal(s.asked('Hello'),1)
})

test('another model answers one message and then his own is back; a lasting choice lasts',async t=>{
  const s=await screen(t)
  await writeFile(join(s.lab.root,'files/agent-models.json'),JSON.stringify(['lab/s','lab/persona']),{mode:0o600})
  const withModel=(what:string)=>until(async()=>{ const x=await s.view(); return x?.link==='live'&&x.model&&x },what)
  await s.kill(); await delay(200); let v=await withModel('choices')
  assert.deepEqual([v.model.here,v.model.now.id,v.model.once,v.model.choices.map((c:any)=>c.id)],['','lab/s',false,['lab/s','lab/persona']])
  const send=(text:string,model?:string)=>s.post('send',{id:randomUUID(),text,...(model?{model}:{})})
  s.lab.slow(600)
  assert.equal((await send('Once','lab/persona')).status,200)
  v=await s.view(); assert.deepEqual([v.model.now.id,v.model.once,v.model.usual.id],['lab/persona',true,'lab/s'])
  await until(async()=>{ const x=await s.view(); return x.mood!=='working'&&!x.model.once&&x.model.now.id==='lab/s' },'back')
  assert.equal(s.lab.requests.find(r=>JSON.stringify(r.messages.at(-1)).includes('Once')).model,'persona')
  await send('Mine'); await until(()=>s.asked('Mine')===1)
  assert.equal(s.lab.requests.at(-1).model,'s')
  assert.equal((await send('Too late for it','lab/persona')).json.joined,true)
  await until(async()=>(await s.view()).mood!=='working')
  // A command is no message, and a model that he does not have is refused.
  assert.equal((await send('/tell','lab/persona')).status,200)
  assert.equal((await s.view()).model.now.id,'lab/s')
  assert.equal((await send('Bad','lab/none')).status,422)
  assert.equal((await s.post('model',{model:'lab/persona'})).status,200)
  assert.equal((await s.post('model',{model:null})).status,422)
  await s.kill(); await delay(200); v=await withModel('again')
  assert.deepEqual([v.model.now.id,v.model.once],['lab/persona',false])
})

test('during an update his question is answered where he still is, and then he moves',async t=>{
  const s=await screen(t)
  await s.send('use may_i'); const [m]=(await s.asks()).waiting
  const newer=await s.lab.secondDaemon(true)
  const socket=new WebSocket(newer.base.replace('http','ws')+'/ws/v1/agent',{headers:s.lab.headers}), frames:any[]=[]
  let closed=0
  socket.on('message',d=>frames.push(JSON.parse(String(d)))); socket.on('close',c=>{ closed=c }); socket.on('error',()=>{})
  await until(()=>frames.some(f=>f.kind==='agent'&&f.waiting.length===1),'seen through the newer one')
  assert.equal((await newer.api('agent')).json.agent.attention.kind,'question')
  await delay(500); assert.equal(newer.pids().length,0,'not while he waits')
  // The newer one has no question of its own. It must not call his expired in the file that both share.
  const onDisk=async()=>JSON.parse(await readFile(join(s.lab.assistantDir,'assistant/cards.json'),'utf8')).map((c:any)=>c.block.state)
  assert.deepEqual(await onDisk(),['pending'])
  const yes=await newer.api('agent/answer',{messageId:m.id,runId:m.runId,effectId:m.blocks[0].effectId,answer:'allow'})
  assert.deepEqual([yes.status,yes.json.accepted],[200,true])
  await until(()=>newer.pids().length===1,'moved'); await until(()=>closed!==0,'told to come back')
  const v=await until(async()=>{ const x=(await newer.api('agent/view')).json; return x?.link==='live'&&x },'here')
  assert.ok(s.said(v).some((x:string)=>x.includes('answer true')))
  assert.equal(v.messages.find((x:any)=>x.id===m.id).blocks[0].state,'approved')
  assert.deepEqual(await onDisk(),['approved'])
  assert.equal((await newer.api('agent/send',{id:'after-the-move',text:'Still there?'})).status,200)
  await until(()=>s.asked('Still there?')===1)
})

test('entries and dialogs become what the phone draws',()=>{
  const e=(id:string,role:string,content:any,more={})=>({type:'message',id,message:{role,content,timestamp:1,...more}})
  const m=readEntries([e('a','user','Hi'),{type:'model_change',id:'b'},e('c','assistant',[{type:'text',text:'Let me look'},{type:'toolCall',name:'x'}]),e('d','toolResult',[]),
    e('f','assistant',[],{stopReason:'error',errorMessage:'no credit'}),e('g','user','A2UI error: x')],10)
  assert.deepEqual(m.map(x=>[x.seq,x.role,x.blocks[0].kind]),[[10,'user','text'],[12,'agent','steps'],[14,'agent','note']])
  assert.equal(readDialog('1',{name:'ui.surface'})?.kind,'unsupported')
  assert.equal(readDialog('1',{method:'other'}),null)
})

/** Holds a message back before Pi takes it, as long as the file [wait] says. */
const slowHook=(then="{action:'continue'}")=>PACKAGE.replace("  tool('may_i'",`  pi.on('input', async e => {
    const fs=await import('node:fs'), wait=()=>{ try { return Number(fs.readFileSync(process.env.PI_CODING_AGENT_DIR+'/wait','utf8')) } catch { return 0 } }, ms=wait()
    if(!e.text.includes('hold'))return
    const began=Date.now(); fs.writeFileSync(process.env.PI_CODING_AGENT_DIR+'/held',e.text)
    while(Date.now()-began<ms)await new Promise(r=>setTimeout(r,20))
    return ${then}
  })
  tool('may_i'`)
const holding=(s:any)=>({
  hold:(ms:number)=>writeFile(join(s.lab.assistantDir,'wait'),String(ms)),
  held:()=>until(async()=>{ const f=join(s.lab.assistantDir,'held'); return await readFile(f,'utf8').then(async t=>{ await rm(f); return t },()=>'') },'held'),
  inbox:()=>readFile(join(s.lab.assistantDir,'assistant/inbox.json'),'utf8')})

test('Stop also ends a message that Pi is still looking at, long after the phone had its answer',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,ackMs:100},extension:slowHook()}}), h=holding(s)
  await h.hold(1500)
  await s.send('hold this'); await h.held()
  await delay(300)
  assert.equal((await s.post('stop')).status,200)
  await delay(2000)
  assert.equal(s.asked('hold this'),0); assert.equal((await s.view()).mood,'idle'); assert.equal(await h.inbox(),'[]')
  await s.send('And now this'); await until(()=>s.asked('And now this')===1,'goes on')
})

test('what a package takes for itself late is over as well, and is not handed over again',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,ackMs:100},extension:slowHook("{action:'handled'}")}}), h=holding(s)
  await h.hold(800)
  const id=await s.send('hold this'); await h.held()
  assert.ok((await h.inbox()).includes('hold this'))
  await until(async()=>await h.inbox()==='[]','over')
  await until(async()=>!(await s.view()).messages.length,'and gone from his screen')
  assert.deepEqual((await s.view()).over,[id],'a phone that never saw it there is told')
  // A model that was only for that message goes back with it.
  await writeFile(join(s.lab.root,'files/agent-models.json'),JSON.stringify(['lab/s','lab/persona']),{mode:0o600})
  await s.kill(); await delay(200); await until(async()=>(await s.view())?.link==='live'&&(await s.view()).model,'choices')
  assert.deepEqual((await s.view()).over,[id],'also after a restart')
  assert.equal((await s.post('send',{id:randomUUID(),text:'hold with it',model:'lab/persona'})).status,200); await h.held()
  assert.equal((await s.view()).model.now.id,'lab/persona')
  await until(async()=>{ const v=await s.view(); return v.model.now.id==='lab/s'&&!v.model.once&&!v.messages.length },'back')
  await h.hold(60_000); await s.send('hold that'); await h.held()
  await h.hold(0); await s.kill(); await delay(200); await s.live()
  await h.held(); await until(async()=>await h.inbox()==='[]','over after it was handed over again')
  assert.equal(s.lab.requests.length,0)
})

test('a message sent while he comes back is said once, and so is the one before it',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:slowHook()}}), h=holding(s)
  await h.hold(60_000); await s.send('hold the first'); await h.held()
  await h.hold(700); await s.kill()
  await s.send('The early one')
  await h.held()
  await s.send('The second one')
  await until(()=>s.asked('The second one')===1,'second')
  await until(async()=>(await s.view()).mood!=='working'&&await h.inbox()==='[]','settled'); await delay(500)
  assert.deepEqual(s.said(await s.view()).filter((x:string)=>x.startsWith('>')),['> hold the first','> The early one','> The second one'])
  assert.deepEqual([s.asked('hold the first'),s.asked('The early one'),s.asked('The second one')],[1,1,1])
})

test('two messages with the same words survive three crashes: the entry of one never counts for the other',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,pauses:[0,50,50,50,50,50]},extension:slowHook()}}), h=holding(s)
  const said=async()=>s.said(await s.view()).filter((x:string)=>x==='> hold it').length
  await h.hold(60_000)
  const both=[s.send('hold it')]; await h.held(); both.push(s.send('hold it')); await h.held()
  await until(async()=>JSON.parse(await h.inbox()).length===2,'both kept')
  // The first is saved, and he dies while the second is still being looked at. Twice.
  await h.hold(0); s.lab.slow(60_000); await s.kill(); await Promise.all(both)
  await until(()=>s.asked('hold it')>=1,'the first'); await until(async()=>await said()===1||await said()===2,'saved')
  for(let i=0;i<2;i++){
    await rm(join(s.lab.assistantDir,'held'),{force:true}); await h.hold(60_000); await s.kill(); await h.held(); await delay(200)
    const left=JSON.parse(await h.inbox())
    assert.ok(left.some((w:any)=>w.took===undefined),'the second still waits, crash '+(i+2))
  }
  s.lab.slow(0); await h.hold(0); await s.kill()
  await until(async()=>await h.inbox()==='[]','both over')
  assert.equal(await said(),2)
})

test('nothing for coding chats takes his session',async t=>{
  const s=await screen(t)
  const {id}=JSON.parse(await readFile(join(s.lab.assistantDir,'assistant/session.json'),'utf8'))
  assert.equal((await s.lab.api('sessions/'+id+'/move',{workspaceId:'repo:x'})).status,404)
  await s.send('Something private'); await s.idle('done')
  assert.equal((await s.lab.api('control/handoff/preview',{sourceSessionId:id,targetMode:'new_repo',targetRepo:'his-talk',branchOrWorktree:'his-talk',
    createOpenSpecSeed:true,initBeadsGraph:true,autoStartGoalLoop:false})).status,404)
})

test('what is sent while he is being stopped is not stopped with it',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:PACKAGE.replace("tool('short'","tool('stubborn',()=>new Promise(r=>setTimeout(r,1200)))\n  tool('short'")}})
  await s.send('use stubborn'); await until(()=>s.asked('use stubborn')===1); await delay(200)
  const stop=s.post('stop'); await delay(50)
  await s.send('Something else')
  assert.equal((await stop).status,200)
  await until(()=>s.asked('Something else')===1,'asked'); const v=await s.idle('done')
  assert.equal(s.said(v).filter((x:string)=>x==='> Something else').length,1)
})

test('Stop ends what waits for words that nobody will write, also when it asks again; and him, when nothing else helps',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,ackMs:100,haltMs:600},extension:slowHook().replace("pi.registerCommand('tell'",
    "pi.registerCommand('write',{description:'e',handler:async(_a,ctx)=>{ for(let i=0;i<3;i++)await ctx.ui.editor('Letter '+i,'') }})\n  pi.registerCommand('tell'")}}), h=holding(s)
  await s.send('/write'); await s.asks()
  assert.equal((await s.post('stop')).status,200)
  await until(async()=>!(await s.view()).waiting.length,'nothing waits')
  const pid=await s.pid()
  await s.send('After the letter'); await until(()=>s.asked('After the letter')===1,'goes on'); await s.idle('done')
  assert.equal(await s.pid(),pid,'the same process')
  await h.hold(600_000); await s.send('hold for ever'); await h.held()
  assert.equal((await s.post('stop')).status,200)
  await until(async()=>s.lab.assistantPids().length===1&&await s.pid()!==pid,'another process'); await s.live()
  await h.hold(0); await s.send('Still there?'); await until(()=>s.asked('Still there?')===1,'answers')
  await delay(300); assert.equal(s.asked('hold for ever'),0)
  assert.deepEqual(s.said(await s.view()).filter((x:string)=>x.startsWith('>')),['> After the letter','> Still there?'])
})

test('after a crash the order stays: what comes later waits behind what was held up',async t=>{
  const s=await screen(t)
  const pid=await s.pid(); process.kill(pid,'SIGSTOP')
  const early=[s.send('First of all')]; await delay(100); early.push(s.send('Second to that')); await delay(100)
  s.lab.slow(1500); process.kill(pid,'SIGKILL'); await Promise.all(early)
  await until(()=>s.asked('First of all')===1,'the first')
  await s.send('Third'); await s.send('Fourth')
  s.lab.slow(0)
  await until(async()=>s.asked('Fourth')===1&&(await s.view()).mood!=='working','all'); await delay(300)
  assert.deepEqual(s.said(await s.view()).filter((x:string)=>x.startsWith('>')),['> First of all','> Second to that','> Third','> Fourth'])
})

test('Stop also ends a message that comes through while the work before it is still ending',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,ackMs:100},extension:slowHook().replace("tool('short'","tool('stubborn',()=>new Promise(r=>setTimeout(r,1500)))\n  tool('short'")}}), h=holding(s)
  await h.hold(500)
  await s.send('use stubborn'); await until(()=>s.asked('use stubborn')===1); await delay(200)
  await s.send('hold behind it'); await h.held()
  assert.equal((await s.post('stop')).status,200)
  await until(async()=>(await s.view()).mood==='idle','idle'); await delay(500)
  await s.send('Quite another thing'); await until(()=>s.asked('Quite another thing')===1,'goes on'); await s.idle('done')
  assert.equal(s.asked('hold behind it'),0)
  // Pi had already taken it into the conversation: there it stands as stopped, once, and nobody acted on it.
  assert.deepEqual(s.said(await s.view()),['> use stubborn','> hold behind it','stopped','> Quite another thing','done'])
})

test('a command that asks for a long time is over when it ends, by its name, also when his process dies in it',async t=>{
  const s=await screen(t,{assistant:{times:{...TIMES,ackMs:100},extension:PACKAGE.replace("pi.registerCommand('tell'","pi.registerCommand('wallet',{description:'e',handler:async(_a,ctx)=>{ await ctx.ui.input('Which one?','') }})\n  pi.registerCommand('tell'")}})
  const id=await s.send('/wallet'); const [m]=(await s.asks()).waiting; await delay(200)
  assert.deepEqual((await s.view()).over,[])
  assert.equal((await s.post('answer',{messageId:m.id,runId:m.runId,answer:'The first'})).json.accepted,true)
  await until(async()=>(await s.view()).over.includes(id),'over')
  const next=await s.send('/wallet'); await s.asks(); await s.kill()
  await until(async()=>(await s.view())?.over?.includes(next),'over with him'); await s.live()
  assert.equal((await s.view()).waiting.length,0)
})

test('what earlier daemons told of coding sessions is read as it was: none of it is drawn any more, and what they say to each other is not either',()=>{
  const note=(id:string,details?:object)=>({type:'custom_message',customType:'coding.result',id,timestamp:'2026-12-20T10:00:00Z',content:`[session cs-1a2b3c] For him.\n"Pause" in demo has finished.`,...(details?{details}:{})})
  const opened={type:'message',id:'t',message:{role:'toolResult',toolName:'coding_session',timestamp:1,content:[{type:'text',text:'Opened [session cs-1a2b3c] in demo'}]}}
  const row={kind:'session' as const,id:'cs-1a2b3c',label:'Pause',workspaceId:'worktree:demo:x',sessionFile:'/x_00000001.jsonl'}
  const read=(known:boolean)=>readEntries([opened,note('a'),note('b',{card:true})] as any,0,()=>known?row:null)
  assert.deepEqual(read(true).map(m=>[m.id,...m.blocks.map(b=>b.kind)]),[['t','session']])
  assert.deepEqual(read(false).map(m=>[m.id,...m.blocks.map(b=>b.kind)]),[],'its record is gone')
  const say=(id:string,role:string,text:string)=>({type:'message',id,message:{role,timestamp:1,content:[{type:'text',text}]}}), talk={type:'custom_message',customType:'coding.message',id:'q',content:'asks you'}
  const seen=(all:any[])=>readEntries(all as any,0,()=>row).map(m=>m.id)
  assert.deepEqual(seen([say('u','user','Hi'),say('b','assistant','Hello'),talk,say('c','assistant','Answered.'),say('v','user','And?'),say('d','assistant','Yes')]),['u','b','v','d'])
  assert.deepEqual(seen([say('u','user','Hi'),opened,say('b','assistant','Handed over.'),talk,say('c','assistant','Answered.')]),['u','b'],'the line stands under his words')
})

/** Two calls in one message, asked about on one card by the first (openspec draw-readable-approvals). */
const ASKS=PACKAGE.replace("  tool('short'",`  const decided={}
  pi.registerTool({ name:'add', label:'a', description:'a', executionMode:'sequential', parameters:{type:'object',properties:{who:{type:'string'}}},
    execute: async (id,p,signal,_u,ctx) => {
      if(!(id in decided)){
        const calls=ctx.sessionManager.getBranch().findLast(e=>e.type==='message'&&e.message.role==='assistant').message.content.filter(c=>c.type==='toolCall'), left=new Set()
        const items=calls.map(c=>({call:c.id,title:'Add '+c.arguments.who+'?',item:c.arguments.who,done:'Added '+c.arguments.who,rows:[{label:'Name',value:c.arguments.who}],exact:'{}'}))
        const yes=await ctx.ui.confirm('Add '+items.length+'?','As text',{signal,card:{tone:'add',place:'Book',service:'Book',yes:'Add',items},left:ids=>ids.forEach(i=>left.add(i))})
        for(const c of calls)decided[c.id]=yes&&!left.has(c.id)
      }
      if(!decided[id])throw Error('left out')
      if(p.who==='Cy')throw Error('the service said no')
      return {content:[{type:'text',text:'added '+p.who}],details:{}}
    } })
  tool('short'`)
test('one card for several requests: what he leaves out is not done, and the card says how each ended',async t=>{
  const s=await screen(t,{assistant:{times:TIMES,extension:ASKS}})
  s.lab.scripts((r:any)=>r.messages.at(-1).role==='tool'?{text:'That was it'}:JSON.stringify(r.messages.at(-1).content).includes('three')?{tools:['Ana','Ben','Cy'].map(who=>({name:'add',args:{who}}))}:null)
  await s.send('all three'); const [card]=(await s.asks()).waiting, [b]=card.blocks
  assert.deepEqual([b.title,b.body,b.request.items.map((i:any)=>[i.item,i.state])],['Add 3?','As text',[['Ana',undefined],['Ben',undefined],['Cy',undefined]]])
  const [ana,ben,cy]=b.request.items.map((i:any)=>i.call), at={messageId:card.id,runId:b.runId,effectId:b.effectId}
  // What is not on the card, or leaves nothing, is no answer.
  for(const left of [['x'],[ana,ben,cy]])assert.equal((await s.post('answer',{...at,answer:'allow',left})).json.accepted,false)
  const r=await s.post('answer',{...at,answer:'allow',left:[ben]})
  assert.equal(r.json.accepted,true); assert.equal(r.json.message.blocks[0].state,'approved')
  const v=await s.idle('That was it'), done=v.messages.find((m:any)=>m.id===card.id).blocks[0]
  assert.deepEqual(done.request.items.map((i:any)=>i.state),['done','left','failed'])
})
test('a lasting yes counts only where the card offers it',async t=>{
  const extension=PACKAGE.replace("  tool('short'",`  const ask=(name,always)=>tool(name,async(c,signal)=>{ let good=false; const yes=await c.ui.confirm('Run it?','ls',{signal,card:{tone:'other',place:'',service:'',yes:'Run',fold:'Whole command',holds:'2',...(always?{always}:{}),items:[{call:'x',title:'Run it?',item:'Run it',done:'Ran it',rows:[],exact:'ls'}]},always:()=>{ good=true }}); return [yes,good] })
  ask('offers','Always this'); ask('plain')
  tool('short'`)
  const s=await screen(t,{assistant:{times:TIMES,extension}})
  const press=async(answer:string)=>{ const [card]=(await s.asks()).waiting, [b]=card.blocks; return (await s.post('answer',{messageId:card.id,runId:b.runId,effectId:b.effectId,answer})).json }
  await s.send('use plain'); assert.equal((await press('always')).accepted,false); assert.equal((await press('allow')).accepted,true); await s.idle('answer truefalse')
  await s.send('use offers'); const r=await press('always'); assert.equal(r.accepted,true); assert.equal(r.message.blocks[0].always,true); await s.idle('answer truetrue')
})
test('a card that is none asks with its words',()=>{
  const item={call:'1',title:'t',item:'i',done:'d',rows:[],exact:''}, card={tone:'add',place:'',service:'',yes:'Add',items:[item]}
  const of=(c:unknown)=>(readDialog('q',{method:'ui.confirm',params:{title:'T',message:'M',card:c}}) as any)
  assert.ok(of(card).request)
  for(const bad of [null,'x',{...card,items:[]},{...card,items:[item,item]},{...card,tone:'fine'},{...card,items:[{...item,rows:[{label:'a',value:1}]}]}]){ const b=of(bad); assert.equal(b.request,undefined); assert.deepEqual([b.title,b.body],['T','M']) }
})
