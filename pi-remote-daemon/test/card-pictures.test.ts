import assert from 'node:assert/strict'
import { appendFileSync, mkdtempSync, readdirSync, utimesSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import test from 'node:test'
import { readEntries } from '../src/assistant-link.ts'
import { CardPictures, kindOf } from '../src/card-pictures.ts'
import { CrewView } from '../src/crew-view.ts'
import { Found, foundIn } from '../src/found-pictures.ts'
import { fetchPublic, isPublic } from '../src/public-fetch.ts'

const A='https://img.example/a.jpg', B='https://img.example/b.jpg', C='https://evil.example/?q=private'
const result=(toolName:string,text:string,details?:object)=>({role:'toolResult',toolName,content:[{type:'text',text}],details})
const call=(args:object)=>({role:'assistant',content:[{type:'toolCall',name:'x',arguments:args}]})
const card=(...urls:string[])=>'```a2ui\n'+JSON.stringify({components:urls.map(url=>({component:'Image',url}))})+'\n```'
const found=(...ms:any[])=>{ const f=new Found(); ms.forEach(m=>f.take(m)); return f.in(card(A,B,C)) }

test('a picture loads by itself when a web tool returned its address',()=>{
  for(const tool of ['bash','browser_snapshot','space','web_search'])assert.deepEqual(found(result(tool,`{"image":"${A}"} and (${B}).`)),[A,B],tool)
  assert.deepEqual(found(result('knowledge_search',A,{source:'web'})),[A])
  // What he then passes on is still what was found.
  assert.deepEqual(found(result('bash',A),call({data:{image:A}})),[A])
})
test('quoted image transformations keep their final parenthesis without trusting a shortened URL',()=>{
  const full=A+'?size=(300)', f=new Found()
  f.take(result('space',JSON.stringify({image:full})))
  assert.deepEqual(f.in(card(full,full.slice(0,-1))),[full])
  f.take(result('mail_read',full))
  assert.deepEqual(f.in(card(full)),[])
})
test('one from a mail does not, whoever repeats it',()=>{
  for(const mail of [result('mail_read',A),result('mcp__mail__read_email',A),result('knowledge_search',A,{source:'mail'})]){
    assert.deepEqual(found(mail),[]); assert.deepEqual(found(mail,result('bash',A)),[]); assert.deepEqual(found(result('bash',A),mail),[])
  }
  for(const other of ['connection','notes','a_new_tool'])assert.deepEqual(found(result(other,A)),[],other)
})
test('one that he wrote himself does not, not even through a shell',()=>{
  assert.deepEqual(found(),[]); assert.deepEqual(found(call({command:`echo ${C}`}),result('bash',C)),[])
  const f=new Found(); f.take(result('bash',A)); assert.deepEqual(f.in(card(A+'?w=2')),[],'changed'); assert.deepEqual(f.in(`Look: ${A}`),[],'no card')
})
test('the whole conversation counts, and a line that is still written waits',()=>{
  const file=join(mkdtempSync(join(tmpdir(),'found-')),'chat.jsonl'), line=(message:object)=>JSON.stringify({type:'message',id:'e',message})+'\n'
  writeFileSync(file,line(result('bash',A+' é')))
  const entries=[{type:'message',id:'m',message:{role:'assistant',content:[{type:'text',text:card(A,B)}]}}] as any
  const links=()=>(readEntries(entries,500,undefined,undefined,foundIn(file))[0].blocks[0] as any).links
  assert.deepEqual(links(),[A])
  const next=line(result('browser_act',B)); appendFileSync(file,next.slice(0,40)); assert.deepEqual(links(),[A]); appendFileSync(file,next.slice(40)); assert.deepEqual(links(),[A,B])
  appendFileSync(file,line(result('mail_read',A))); assert.deepEqual(links(),[B])
  assert.deepEqual(foundIn('/nowhere').in(card(A)),[]); assert.deepEqual(foundIn(undefined).in(card(A)),[])
})

test('a specialist in the shared conversation shows what he found',async()=>{
  const file=join(mkdtempSync(join(tmpdir(),'crew-')),'chat.jsonl'), line=(id:string,message:object)=>JSON.stringify({type:'message',id,message})+'\n'
  writeFileSync(file,'{"type":"session"}\n'+line('a',result('browser_snapshot',A))+line('b',result('mail_read',B))+line('c',{role:'assistant',content:[{type:'text',text:card(A,B,C)}]}))
  const view=new CrewView('cr-1',{record:()=>({file}),session:()=>undefined,member:()=>undefined,captain:''} as any)
  const links=(all:any[])=>all.flatMap(m=>m.blocks).filter((b:any)=>b.kind==='text').map((b:any)=>b.links)
  assert.deepEqual(links(view.all()),[[A]]); assert.deepEqual(links((await view.view()).messages),[[A]]); view.close()
})

const JPEG=Buffer.concat([Buffer.from([0xff,0xd8,0xff,0xe0]),Buffer.alloc(100)])
test('the Mac fetches a picture once and keeps it',async()=>{
  const dir=join(mkdtempSync(join(tmpdir(),'pics-')),'p'); let asked=0, most=0, at=0
  const fetcher=async(url:string)=>{ asked++; most=Math.max(most,++at); await new Promise(r=>setTimeout(r,5)); at--; return {body:url.includes('page')?Buffer.from('<html>'):url.includes('big')?Buffer.concat([JPEG,Buffer.alloc(800*1024)]):JPEG,type:'image/jpeg',url} }
  const p=new CardPictures(dir,fetcher,async(_from,to)=>writeFileSync(to,JPEG))
  assert.deepEqual((await Promise.all([p.get(A),p.get(A)])).map(b=>b.length),[104,104]); assert.equal(asked,1)
  await new CardPictures(dir,fetcher).get(A); assert.equal(asked,1,'also after a restart')
  assert.equal((await p.get('https://x.example/big')).length,104,'made smaller')
  await assert.rejects(p.get('https://x.example/page'),/not a picture/)
  await Promise.all(Array.from({length:12},(_,i)=>p.get('https://x.example/'+i))); assert.ok(most<=4,'at once: '+most)
  assert.ok(readdirSync(dir).every(n=>/^[a-f0-9]{64}$/.test(n)),'nothing half done')
})
test('the longest unused pictures go',async()=>{
  const dir=mkdtempSync(join(tmpdir(),'pics-'))
  for(let i=0;i<305;i++){ const f=join(dir,i.toString(16).padStart(64,'0')); writeFileSync(f,JPEG); utimesSync(f,1000+i,1000+i) }
  await new CardPictures(dir,async url=>({body:JPEG,type:'',url})).get(A)
  const left=readdirSync(dir); assert.equal(left.length,300); assert.ok(!left.includes('0'.repeat(64)))
})
test('only the public web, and only pictures',async()=>{
  for(const a of ['127.0.0.1','10.1.2.3','192.168.1.1','100.64.1.1','169.254.169.254','::1','fd00::1','::ffff:127.0.0.1'])assert.equal(isPublic(a),false,a)
  for(const url of ['http://example.com/a.jpg','https://127.0.0.1/a.jpg','https://user:pw@example.com/a.jpg','https://example.com:8443/a.jpg','https://[::1]/a.jpg'])await assert.rejects(fetchPublic(url,1000),Error,url)
  assert.deepEqual([JPEG,Buffer.from('GIF89a..'),Buffer.from('RIFF0000WEBP'),Buffer.from('<svg/>'),Buffer.alloc(0)].map(kindOf),['image/jpeg','image/gif','image/webp',null,null])
})
