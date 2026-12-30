import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdirSync, mkdtempSync, readFileSync, renameSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { registerSharedScreen, SCREEN_TOOLS } from '../src/shared-screen.ts'
import { prepareMember, TOOLS, LENT } from '../src/crew-roster.ts'

test('a screen turn spans tools but releases at completion and shutdown',t=>{
  const root=mkdtempSync(join(tmpdir(),'screen-lock-'))
  t.after(()=>rmSync(root,{recursive:true,force:true}))
  function host(){
    const on:Record<string,Function>={}
    registerSharedScreen({on:(name:string,f:Function)=>{on[name]=f}},root)
    return {call:(toolName:string)=>on.tool_call({toolName}),end:on.agent_end,stop:on.session_shutdown}
  }
  const a=host(),b=host()
  assert.equal(a.call('browser_snapshot'),undefined)
  for(const name of SCREEN_TOOLS)assert.equal(b.call(name).block,true)
  assert.equal(b.call('read'),undefined)
  assert.equal(a.call('browser_act'),undefined)
  a.end()
  assert.equal(b.call('computer_observe'),undefined)
  assert.equal(a.call('ask_for_help').block,true)
  b.stop()
  assert.equal(a.call('browser_navigate'),undefined)
  a.end()
})

test('specialists follow owner control through atomic replacements and only gain screen tools',t=>{
  const agentDir=mkdtempSync(join(tmpdir(),'screen-crew-'))
  t.after(()=>rmSync(agentDir,{recursive:true,force:true}))
  const own={agentDir,name:'Captain'} as any
  const members=['a','b'].map(id=>({id,name:id,role:'plants',when:'gardening'}))
  const dirs=members.map(m=>prepareMember(own,m,members).agentDir)
  assert.equal(LENT(own).PI_SCREEN_ROOT,agentDir)
  mkdirSync(join(agentDir,'assistant'),{recursive:true})
  for(const until of [Date.now()+30000,0]){
    const file=join(agentDir,'assistant','control.json')
    writeFileSync(file+'.tmp',JSON.stringify({until}))
    renameSync(file+'.tmp',file)
    for(const dir of dirs)assert.equal(JSON.parse(readFileSync(join(dir,'assistant','control.json'),'utf8')).until,until)
  }
  for(const name of SCREEN_TOOLS)assert.ok(TOOLS.includes(name))
  for(const name of ['wallet_pay','mail_send','login','routine','ask_for_help'])assert.ok(!TOOLS.includes(name))
})
