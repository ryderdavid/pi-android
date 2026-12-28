#!/usr/bin/env node
// Read-only verification after an authorized installation. Never record a test device.
import {execFileSync} from 'node:child_process'
import {agentDirOf, whereabouts} from '../pi-remote-daemon/src/build-line.ts'
import {history,recordRelease} from '../pi-remote-daemon/src/release-history.ts'
const dir=agentDirOf(), {project}=whereabouts(process.cwd())
const shell=(...args)=>execFileSync('adb',['-s','100.70.101.118:5555','shell',...args],{encoding:'utf8',timeout:30000}).trim()
const path=shell('pm','path','pi.mac').match(/^package:(\/data\/app\/[A-Za-z0-9_./~=+-]+\/base\.apk)$/m)?.[1]
if(!path)throw Error('No installed Studio APK')
const digest=shell('sha256sum',path).split(/\s/)[0]
const builds=history(dir).filter(e=>e.project===project&&e.target==='build'&&!e.failed&&e.digest===digest)
const build=builds.at(-1)
if(!build||builds.some(e=>e.commit!==build.commit))throw Error('Cannot identify the exact signed build on this phone')
const prior=history(dir).findLast(e=>e.project===project&&e.target==='phone')
if(prior?.digest!==digest)recordRelease(dir,{...build,id:build.id+':'+Date.now(),at:Date.now(),target:'phone',chat:process.env.PI_SESSION_FILE??build.chat})
console.log('Verified installed Studio build '+build.label)
