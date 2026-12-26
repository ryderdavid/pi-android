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
  registerArchiveChat({ registerTool: (x: any) => { tool = x }, on: (e: string, f: Function) => { on[e] = f } }, d)
  const ctx = (answer: boolean, hasUI = true) => ({ hasUI, sessionManager: { getSessionId: () => 'me' },
    ui: { confirm: async () => answer, setStatus: (k: string, v: any) => { status[k] = v }, notify() {} } })
  return { on, status, ctx, run: (c: any) => tool.execute('1', {}, undefined, undefined, c) }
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
