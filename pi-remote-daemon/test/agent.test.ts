import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { mkdtempSync, mkdirSync, writeFileSync, readlinkSync, rmSync } from 'node:fs'
import { realpathSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

// pia-9ty: the LaunchAgent runs the release that "current" points to, never the checkout, and
// re-pointing "current" never changes a process that is already running.
const scripts=resolve(import.meta.dirname,'../scripts')

function fakeRelease(releases:string,name:string){
  const dir=join(releases,name)
  mkdirSync(join(dir,'pi-remote-daemon','src'),{recursive:true})
  writeFileSync(join(dir,'RELEASE.json'),JSON.stringify({commit:name}))
  writeFileSync(join(dir,'pi-remote-daemon','src','main.ts'),'')
  // Reports where it runs from, then waits, so a test can re-point the link under it.
  writeFileSync(join(dir,'pi-remote-daemon','where.mjs'),`console.log(import.meta.dirname); setTimeout(()=>console.log(import.meta.dirname),400)`)
  return realpathSync(dir)
}

test('activate.sh points current at a release, atomically, and refuses anything else',()=>{
  const root=mkdtempSync(join(tmpdir(),'pi-activate-'))
  try{
    const releases=join(root,'releases')
    const a=fakeRelease(releases,'aaaaaaaaaaaa'), b=fakeRelease(releases,'bbbbbbbbbbbb')
    const env={...process.env,PI_DAEMON_RELEASES:releases}
    execFileSync('bash',[join(scripts,'activate.sh'),a],{env})
    assert.equal(readlinkSync(join(root,'current')),a)
    execFileSync('bash',[join(scripts,'activate.sh'),b],{env})
    assert.equal(readlinkSync(join(root,'current')),b)
    const checkout=spawnSync('bash',[join(scripts,'activate.sh'),resolve(scripts,'..')],{env,encoding:'utf8'})
    assert.notEqual(checkout.status,0)
    assert.match(checkout.stderr,/not a release/)
    assert.equal(readlinkSync(join(root,'current')),b,'unchanged after a refusal')
  }finally{rmSync(root,{recursive:true,force:true})}
})

test('a process started through current keeps its release when current is re-pointed',async()=>{
  const root=mkdtempSync(join(tmpdir(),'pi-activate-run-'))
  try{
    const releases=join(root,'releases')
    const a=fakeRelease(releases,'aaaaaaaaaaaa'), b=fakeRelease(releases,'bbbbbbbbbbbb')
    const env={...process.env,PI_DAEMON_RELEASES:releases}
    execFileSync('bash',[join(scripts,'activate.sh'),a],{env})
    const child=spawn(process.execPath,[join(root,'current','pi-remote-daemon','where.mjs')])
    let out=''
    child.stdout.on('data',c=>{
      out+=c
      if(out.split('\n').length===2)execFileSync('bash',[join(scripts,'activate.sh'),b],{env})
    })
    await new Promise(done=>child.once('exit',done))
    const [first,second]=out.trim().split('\n')
    assert.equal(first,join(a,'pi-remote-daemon'),'resolved to the real release path')
    assert.equal(second,first,'unchanged after current moved')
    assert.equal(readlinkSync(join(root,'current')),b)
  }finally{rmSync(root,{recursive:true,force:true})}
})

test('install-agent.sh writes a LaunchAgent that runs current, never the checkout',()=>{
  const root=mkdtempSync(join(tmpdir(),'pi-agent-plist-'))
  try{
    const releases=join(root,'releases')
    const a=fakeRelease(releases,'aaaaaaaaaaaa')
    const env={...process.env,PI_DAEMON_RELEASES:releases,PI_DAEMON_CURRENT:join(root,'current')}
    const missing=spawnSync('bash',[join(scripts,'install-agent.sh'),'--print-plist'],{env,encoding:'utf8'})
    assert.notEqual(missing.status,0)
    assert.match(missing.stderr,/No active release/)
    execFileSync('bash',[join(scripts,'activate.sh'),a],{env})
    const xml=execFileSync('bash',[join(scripts,'install-agent.sh'),'--print-plist'],{env,encoding:'utf8'})
    const plist=JSON.parse(execFileSync('plutil',['-convert','json','-o','-','-'],{input:xml,encoding:'utf8'}))
    const main=join(root,'current','pi-remote-daemon','src','main.ts')
    assert.deepEqual(plist.ProgramArguments.slice(1),[main],'exactly one script: the current release')
    assert.equal(plist.WorkingDirectory,join(root,'current','pi-remote-daemon'))
    assert.ok(!xml.includes(resolve(scripts,'..')),'no path into the checkout')
  }finally{rmSync(root,{recursive:true,force:true})}
})
