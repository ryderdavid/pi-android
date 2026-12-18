import test from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync, spawnSync } from 'node:child_process'
import { mkdtempSync, rmSync, statSync, readdirSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

// pia-anz.1: a release built from HEAD keeps node-pty's spawn-helper executable and can start a PTY
// from the release folder alone. Builds into a temporary releases directory; nothing else is touched.
const repo=resolve(import.meta.dirname,'../..')
test('a release copy starts a PTY',{timeout:600000},()=>{
  const releases=mkdtempSync(join(tmpdir(),'pi-release-test-'))
  try{
    const out=spawnSync('bash',[join(repo,'pi-remote-daemon/scripts/release.sh'),'HEAD',releases],{encoding:'utf8',env:{...process.env,PI_DAEMON_NODE:process.execPath}})
    assert.equal(out.status,0,out.stderr)
    const dest=out.stdout.trim().split('\n').at(-1)!
    const daemon=join(dest,'pi-remote-daemon')
    const prebuilds=join(daemon,'node_modules/node-pty/prebuilds')
    for(const platform of readdirSync(prebuilds)){
      const helper=join(prebuilds,platform,'spawn-helper')
      try{assert.ok(statSync(helper).mode&0o100,`${helper} is executable`)}catch(e:any){if(e.code!=='ENOENT')throw e}
    }
    const script='import * as p from "node-pty"; const s=p.spawn("/bin/sh",["-c","echo release-pty"],{}); let o=""; s.onData(d=>o+=d); s.onExit(({exitCode})=>{console.log(exitCode, o.trim()); process.exit(0)})'
    const run=execFileSync(process.execPath,['--input-type=module','-e',script],{cwd:daemon,encoding:'utf8'})
    assert.match(run,/^0 release-pty/)
  }finally{
    execFileSync('chmod',['-R','u+w',releases])
    rmSync(releases,{recursive:true,force:true})
  }
})
