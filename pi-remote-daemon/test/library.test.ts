import { EventEmitter } from 'node:events'
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { existsSync, mkdtempSync, readFileSync, rmSync, utimesSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import test from 'node:test'
import { ARCHIVE_STATUS, registerArchiveChat } from '../src/archive-chat.ts'
import { changeLibrary, LibraryDamaged, libraryFile, readLibrary, UNDO_MS } from '../src/library-state.ts'
import { studio } from './studio-harness.ts'

const dir = (t: any) => { const d = mkdtempSync(join(tmpdir(), 'pi-lib-')); t.after(() => rmSync(d, { recursive: true, force: true })); return d }

test('changes apply once, in order, and undo removes a pending archive', t => {
  const d = dir(t)
  changeLibrary(d, [{ op: '1', kind: 'archive', id: 'a', delayMs: UNDO_MS }, { op: '2', kind: 'pin', id: 'p' }, { op: '3', kind: 'pin', id: 'q' }], 1000)
  assert.equal(readLibrary(d).sessions.a.at, 1000 + UNDO_MS)
  assert.deepEqual(readLibrary(d).pins, ['q', 'p'])
  changeLibrary(d, [{ op: '4', kind: 'unarchive', id: 'a' }])
  // A retry of the first change after its undo must not archive again.
  changeLibrary(d, [{ op: '1', kind: 'archive', id: 'a' }])
  assert.deepEqual(readLibrary(d).sessions, {})
  changeLibrary(d, [{ op: '5', kind: 'policy', days: 30, keepNamed: true }, { op: '6', kind: 'policy', days: 7, keepNamed: false, onlyIfUnset: true }])
  assert.deepEqual(readLibrary(d).policy, { days: 30, keepNamed: true })
})

test('separate processes never lose each other\'s changes', async t => {
  const d = dir(t), mod = resolve(import.meta.dirname, '../src/library-state.ts')
  await Promise.all([0, 1, 2, 3].map(n => new Promise<void>((done, bad) => {
    const child = spawn(process.execPath, ['--input-type=module', '-e',
      `import {changeLibrary} from ${JSON.stringify(mod)};for(let i=0;i<40;i++)changeLibrary(${JSON.stringify(d)},[{op:'${n}-'+i,kind:'archive',id:'s${n}-'+i}])`], { stdio: 'inherit' })
    child.on('exit', code => code ? bad(Error('exit ' + code)) : done())
  })))
  assert.equal(Object.keys(readLibrary(d).sessions).length, 160)
  assert.equal(existsSync(libraryFile(d) + '.lock'), false)
})

test('a damaged record is reported and kept; a dead process\'s lock is cleared', t => {
  const d = dir(t)
  writeFileSync(libraryFile(d), '{"v":1,')
  assert.throws(() => readLibrary(d), LibraryDamaged)
  assert.throws(() => changeLibrary(d, [{ op: '1', kind: 'pin', id: 'a' }]), LibraryDamaged)
  assert.equal(readFileSync(libraryFile(d), 'utf8'), '{"v":1,')
  rmSync(libraryFile(d))
  writeFileSync(libraryFile(d) + '.lock', ''); utimesSync(libraryFile(d) + '.lock', 1, 1)
  assert.deepEqual(changeLibrary(d, [{ op: '1', kind: 'pin', id: 'a' }]).pins, ['a'])
})

test('the daemon serves and changes the record', async t => {
  const s: any = await studio(t)
  const health = await s.api('health')
  assert.equal(health.json.capabilities.library, 1)
  const made = await s.api('library', { ops: [{ op: 'x', kind: 'archive', id: 'abc' }] })
  assert.equal(made.status, 200)
  assert.ok(made.json.sessions.abc.at <= made.json.now)
  assert.equal(made.json.applied, undefined)
  assert.deepEqual((await s.api('library')).json.sessions, made.json.sessions)
  assert.equal((await s.api('library', { ops: [{ op: 'y', kind: 'archive', id: '../x' }] })).status, 400)
})

function fake(d: string) {
  const on: Record<string, Function> = {}, status: Record<string, any> = {}
  let tool: any
  const events = new EventEmitter()
  registerArchiveChat({ events, registerTool: (x: any) => { tool = x }, on: (e: string, f: Function) => { on[e] = f } }, d)
  const ctx = (answer: boolean, hasUI = true) => ({ hasUI, sessionManager: { getSessionId: () => 'me' },
    ui: { confirm: async () => answer, setStatus: (k: string, v: any) => { status[k] = v }, notify() {} } })
  return { on, events, status, ctx, run: (c: any) => tool.execute('1', {}, undefined, undefined, c) }
}

test('archive_chat waits for approval and for the reply to end', async t => {
  const d = dir(t), f = fake(d), yes = f.ctx(true)
  await f.run(yes)
  assert.deepEqual(readLibrary(d).sessions, {})
  const before = Date.now()
  f.on.agent_settled({}, yes)
  assert.ok(readLibrary(d).sessions.me.at >= before + UNDO_MS)
  assert.equal(JSON.parse(f.status[ARCHIVE_STATUS]).id, 'me')
  f.on.agent_start({}, yes)
  assert.equal(f.status[ARCHIVE_STATUS], undefined)
  // Stop after approving means no.
  changeLibrary(d, [{ op: 'u', kind: 'unarchive', id: 'me' }])
  await f.run(yes)
  f.on.agent_settled({ aborted: true }, yes)
  f.on.agent_settled({}, yes)
  assert.deepEqual(readLibrary(d).sessions, {})
})

test('archive_chat does nothing when declined or with no app attached', async t => {
  const d = dir(t), f = fake(d), no = f.ctx(false)
  await f.run(no)
  f.on.agent_settled({}, no)
  await assert.rejects(f.run(f.ctx(true, false)), /No app/)
  assert.deepEqual(readLibrary(d).sessions, {})
})

/** A run in which the release is signed off, up to the end of the reply. */
function signedOff(f: ReturnType<typeof fake>, text = 'Closed, archived and pushed.', stopReason = 'stop') {
  const c = f.ctx(true)
  let said: any
  f.on.agent_start({}, c)
  f.events.emit('signoff:finished', { chat: 'me', title: 'App 2', reply: (r: any) => { said = r } })
  f.on.message_end({ message: { role: 'assistant', stopReason, content: [{ type: 'text', text }] } })
  return { c, said }
}

test('a signed-off chat archives itself when the reply has ended', t => {
  const d = dir(t), f = fake(d), { c, said } = signedOff(f)
  assert.deepEqual(said, { closes: true })
  assert.deepEqual(readLibrary(d).sessions, {})
  f.on.agent_settled({}, c)
  assert.ok(readLibrary(d).sessions.me)
  assert.equal(JSON.parse(f.status[ARCHIVE_STATUS]).id, 'me')
  // A turn within the countdown takes it back, and its own end archives nothing.
  f.on.agent_start({}, c)
  f.on.agent_settled({}, c)
  assert.deepEqual(readLibrary(d).sessions, {})
})

test('a turn after the countdown leaves the archive alone', t => {
  const d = dir(t), f = fake(d), { c } = signedOff(f)
  f.on.agent_settled({}, c)
  t.mock.timers.enable({ apis: ['Date'], now: Date.now() + UNDO_MS + 1 })
  f.on.agent_start({}, c)
  assert.ok(readLibrary(d).sessions.me)
})

test('a signed-off chat stays open while something needs it', t => {
  const d = dir(t)
  const stays = (why: string, f: ReturnType<typeof fake>, c: any, event = {}) => { f.on.agent_settled(event, c); assert.deepEqual(readLibrary(d).sessions, {}, why) }
  for (const [text, stop] of [['Done. Shall I also tag it?', 'stop'], ['Done.\n```a2ui\n{"event":{"name":"progress.proceed"}}\n```', 'stop'], ['', 'error']]) {
    const f = fake(d), { c } = signedOff(f, text, stop)
    stays(text || stop, f, c)
  }
  const stopped = fake(d)
  stays('stopped', stopped, signedOff(stopped).c, { aborted: true })
  const wrote = fake(d), w = signedOff(wrote).c
  wrote.on.input({ source: 'interactive' })
  stays('the owner wrote', wrote, w)
  const watched = fake(d)
  watched.events.on('chat:closing', (q: any) => q.keep('Fares is watched'))
  const { c, said } = signedOff(watched)
  assert.deepEqual(said, { closes: false, why: 'Fares is watched' })
  stays('a routine', watched, c)
})

test('a message of an extension does not keep a signed-off chat open', t => {
  const d = dir(t), f = fake(d), { c } = signedOff(f)
  f.on.input({ source: 'extension' })
  f.on.agent_settled({}, c)
  assert.ok(readLibrary(d).sessions.me)
})
