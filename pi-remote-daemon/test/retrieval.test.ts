import assert from 'node:assert/strict'
import { test } from 'node:test'
import { chmod, mkdtemp, rm, writeFile } from 'node:fs/promises'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { insteadOf, patiently, perplexity, SearchLimit } from '../src/retrieval.ts'

test('a search that met the limit is tried again, and says so when it stays',async()=>{
  let calls=0
  assert.equal(await patiently(async()=>{ if(++calls<3)throw new SearchLimit(); return 'found' },undefined,[1,1]),'found')
  calls=0
  await assert.rejects(patiently(async()=>{ calls++; throw new SearchLimit() },undefined,[1,1]),/web search has reached its limit/)
  assert.equal(calls,3)
  calls=0
  await assert.rejects(patiently(async()=>{ calls++; throw Error('Source request failed') },undefined,[1,1]),/request failed/)
  assert.equal(calls,1,'other failures are not repeated')
})

test('Perplexity is asked with the key from 1Password, and says what is wrong',async t=>{
  let status=200, key='first-key-1234', refusal:unknown={error:'x'}
  const seen:any[]=[]
  const server=createServer(async(req,res)=>{
    let body=''; for await(const c of req)body+=c
    const send=(code:number,json:unknown)=>res.writeHead(code,{'content-type':'application/json'}).end(JSON.stringify(json))
    seen.push([req.url,req.headers.authorization,body&&JSON.parse(body)])
    if(req.url==='/v1/vaults')return send(200,[{id:'v1',name:'Shared'}])
    if(req.url==='/v1/vaults/v1/items')return send(200,[{id:'i1',title:'Search'}])
    if(req.url==='/v1/vaults/v1/items/i1')return send(200,{fields:[{id:'credential',value:key}]})
    send(status,status===200?{results:[{title:'Rodeo',url:'https://example.com/a',snippet:' Dark skies '},{title:'Bad',url:'http://user:pw@example.com',snippet:'x'},{url:'https://example.org/',snippet:null}]}:refusal)
  })
  await new Promise<void>(done=>server.listen(0,'127.0.0.1',done))
  const dir=await mkdtemp(join(tmpdir(),'search-')), file=join(dir,'web-search-key.json'), token=join(dir,'token')
  t.after(async()=>{ server.close(); server.closeAllConnections(); await rm(dir,{recursive:true}) })
  const at='http://127.0.0.1:'+(server.address() as any).port
  await writeFile(token,'connect-token\n',{mode:0o600})
  await writeFile(file,JSON.stringify({connect:at,tokenFile:token,vault:'Shared',item:'Search',field:'credential',baseUrl:at}),{mode:0o600})
  assert.deepEqual(await perplexity('dark skies',undefined,file),{source:'perplexity',items:[
    {title:'Rodeo',citation:'https://example.com/a',text:'Dark skies'},{title:'example.org',citation:'https://example.org/',text:''}]})
  assert.deepEqual(seen.at(-1),['/search','Bearer first-key-1234',{query:'dark skies',max_results:5,max_tokens_per_page:400}])
  await perplexity('again',undefined,file)
  assert.equal(seen.filter(s=>s[0]==='/v1/vaults').length,1,'the key is read once')
  status=429
  await assert.rejects(perplexity('x',undefined,file),SearchLimit)
  status=401
  await assert.rejects(perplexity('x',undefined,file),(e:any)=>e.aloud&&/does not accept the key/.test(e.message)&&!e.message.includes(key))
  refusal={error:{type:'insufficient_quota'}}
  await assert.rejects(perplexity('x',undefined,file),/no credit left/)
  status=200; key='second-key-1234'
  await perplexity('x',undefined,file)
  assert.equal(seen.at(-1)[1],'Bearer second-key-1234','a changed key is read again')
  await chmod(file,0o644)
  await assert.rejects(perplexity('x',undefined,file),/Private owner configuration/)
})

test('Exa stands in only while Perplexity refuses',async()=>{
  const no=async()=>{ throw new SearchLimit() }
  assert.equal(await insteadOf(async()=>'first',async()=>'second'),'first')
  assert.equal(await insteadOf(no,async()=>'second'),'second')
  await assert.rejects(insteadOf(no,async()=>{ throw Error('Source request failed') }),SearchLimit)
  await assert.rejects(insteadOf(async()=>{ throw Error('stopped') },async()=>'second'),/stopped/)
})
