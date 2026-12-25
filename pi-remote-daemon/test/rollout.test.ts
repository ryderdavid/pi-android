import {test} from 'node:test'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {mkdtempSync, writeFileSync} from 'node:fs'
import {tmpdir} from 'node:os'
import {join} from 'node:path'
import {LAB_PORT, LOGIN_AGENT, daemonPid, listeningPorts, nextRoll, retirable, rollingPlist, type Daemon} from '../src/rollout.ts'

const d = (port: number, o: Partial<Daemon> = {}): Daemon =>
  ({label: `${LOGIN_AGENT}.roll${port - 4150}`, pid: port, port, sessions: 0, handover: true, connections: 0, ...o})

test('only a run of empty daemons at the old end retires', () => {
  const chain = [d(4173, {label: LOGIN_AGENT}), d(4174), d(4175, {sessions: 1}), d(4176), d(4177)]
  assert.deepEqual(retirable(chain, 4177, false).map(x => x.port), [4174], 'stops at the first daemon still holding a session')
  assert.deepEqual(retirable(chain, 4177, false).find(x => x.label === LOGIN_AGENT), undefined, 'never the login agent')
  assert.deepEqual(retirable([d(4174, {connections: 2}), d(4175)], 4175, false).map(x => x.port), [4174], 'a newer daemon polling it does not keep a handover daemon')
  assert.deepEqual(retirable([d(4174, {sessions: -1}), d(4175)], 4175, false), [], 'unknown health keeps it')
  assert.deepEqual(retirable([d(4174), d(4175)], 4175, false).map(x => x.port), [4174], 'never the current daemon')
})

test('daemons without handover retire only with approval', () => {
  const chain = [d(4174, {handover: false, sessions: 3}), d(4175, {handover: false}), d(4176, {handover: false, connections: 1}), d(4177)]
  assert.deepEqual(retirable(chain, 4177, false), [])
  assert.deepEqual(retirable(chain, 4177, true).map(x => x.port), [4174, 4175], 'idle legacy sessions end; an attached one stops the run')
})

test('next job and port skip what is in use', () => {
  assert.deepEqual(nextRoll([`${LOGIN_AGENT}.roll30`, `${LOGIN_AGENT}.roll31`, LOGIN_AGENT], 4181, [4181, 4182]),
    {label: `${LOGIN_AGENT}.roll32`, n: 32, port: 4183})
})

test('a port someone else holds is skipped, and the lab port always', () => {
  assert.deepEqual(listeningPorts('p12\nf3\nn127.0.0.1:4200\nn*:5000\nn[::1]:4200\n'), [4200, 5000])
  assert.equal(nextRoll([], LAB_PORT - 1, [LAB_PORT - 1, 4200]).port, 4201)
  assert.equal(nextRoll([], LAB_PORT - 1, []).port, 4200, 'the lab comes and goes, so a free moment proves nothing')
})

test('the job runs the release rolling script linked to the previous daemon', () => {
  const xml = rollingPlist({label: `${LOGIN_AGENT}.roll32`, node: '/n/node', release: '/r/abc', previousPid: 73211,
    previousPort: 4181, logDir: '/c', n: 32, env: {HOME: '/h', PATH: '/a&b'}})
  const file = join(mkdtempSync(join(tmpdir(), 'plist-')), 'roll32.plist')
  writeFileSync(file, xml)
  const json = JSON.parse(execFileSync('/usr/bin/plutil', ['-convert', 'json', '-o', '-', file], {encoding: 'utf8'}))
  assert.deepEqual(json.ProgramArguments, ['/n/node', '/r/abc/pi-remote-daemon/scripts/rolling.ts', '73211', '4181'])
  assert.equal(json.WorkingDirectory, '/r/abc/pi-remote-daemon')
  assert.equal(json.EnvironmentVariables.PATH, '/a&b')
  assert.equal(json.KeepAlive, true)
  assert.equal(json.StandardErrorPath, '/c/roll32.err.log')
})

test('behind the launcher the job names itself and keeps the same command', () => {
  const xml = rollingPlist({label: `${LOGIN_AGENT}.roll33`, node: '/n/node', release: '/r/abc', previousPid: 7, previousPort: 4181,
    logDir: '/c', n: 33, env: {}, launcher: '/A/Studio Launcher.app/Contents/MacOS/studio-launcher'})
  const json = JSON.parse(execFileSync('/usr/bin/plutil', ['-convert', 'json', '-o', '-', '-'], {encoding: 'utf8', input: xml}))
  assert.deepEqual(json.ProgramArguments, ['/A/Studio Launcher.app/Contents/MacOS/studio-launcher', `${LOGIN_AGENT}.roll33`, '--',
    '/n/node', '/r/abc/pi-remote-daemon/scripts/rolling.ts', '7', '4181'])
})

test('the daemon is the child of the launcher, or the job itself', () => {
  const ps = ['  100     1 /A/Studio Launcher.app/Contents/MacOS/studio-launcher com.pi.remote-daemon.roll33 -- /n/node x', '  101   100 /n/node x', '  102   101 pi-sdk-host', '  200     1 /n/node y', '  201   200 pi-sdk-host'].join('\n')
  assert.equal(daemonPid(100, ps), 101)
  assert.equal(daemonPid(200, ps), 200, 'a daemon started directly has children of its own')
  assert.equal(daemonPid(300, ps), 300)
})
