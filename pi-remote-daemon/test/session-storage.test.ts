// openspec standard-session-storage: the move into Pi's standard folders, and back. Temporary folders only.
import {test} from 'node:test'
import assert from 'node:assert/strict'
import {existsSync, statSync} from 'node:fs'
import {appendFile, link, mkdir, mkdtemp, readFile, realpath, rm, symlink, utimes, writeFile} from 'node:fs/promises'
import {tmpdir} from 'node:os'
import {basename, dirname, join} from 'node:path'
import {applyStorage, locateChat, previewStorage, undoStorage, type StorageHost} from '../src/session-storage.ts'
import {putAttention} from '../src/attention.ts'
import {studio} from './studio-harness.ts'

const enc = (cwd: string) => `--${cwd.slice(1).replaceAll('/', '-')}--`
const OLD = new Date(Date.now() - 3600_000)
const line = (o: object) => JSON.stringify(o) + '\n'

async function chat(dir: string, id: string, cwd: string, {parentSession, when = OLD}: {parentSession?: string, when?: Date} = {}) {
  await mkdir(dir, {recursive: true})
  const file = join(dir, `2026-12-20T10-00-00-000Z_${id}.jsonl`)
  await writeFile(file, line({type: 'session', version: 3, id, timestamp: OLD.toISOString(), cwd, parentSession, extra: 'ü'}) +
    line({type: 'message', id: 'm1', parentId: null, timestamp: OLD.toISOString(), message: {role: 'user', content: [{type: 'text', text: 'hello from ' + id}], timestamp: OLD.getTime()}}))
  await utimes(file, when, when)
  return file
}

async function setup(t: any) {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-storage-')))
  t.after(() => rm(root, {recursive: true, force: true}))
  const agentDir = join(root, 'agent'), sessions = join(agentDir, 'sessions'), knowledge = join(agentDir, 'knowledge-sessions')
  const project = join(root, 'code', 'demo'), scratch = join(root, 'code', 'Scratch')
  for (const d of [sessions, knowledge, project, scratch]) await mkdir(d, {recursive: true})
  const live = new Set<string>()
  let known = true
  const host: StorageHost = {agentDir, folderName: async cwd => enc(cwd), liveFiles: async () => known ? live : null, settled: f => !live.has(f),
    projectFolder: async (cwd, inScratch) => { const real = await realpath(cwd).catch(() => cwd); return inScratch && real !== scratch ? null : real }}
  return {root, agentDir, sessions, knowledge, project, scratch, host, live, unknown: () => { known = false }}
}

test('preview changes nothing; apply moves, keeps content, times and backups; undo returns chats with new messages', async t => {
  const s = await setup(t)
  const parent = await chat(s.knowledge, 'scratch-0001', s.scratch)
  const child = await chat(s.sessions, 'project-0001', s.project, {parentSession: parent})
  const deskChild = await chat(join(s.sessions, enc(s.project)), 'desktop-0001', s.project, {parentSession: child})
  const text = await readFile(parent, 'utf8'), childBody = (await readFile(child, 'utf8')).split('\n').slice(1).join('\n')
  const seen = await previewStorage(s.host)
  assert.equal(seen.moves.length, 2)
  assert.deepEqual(seen.parents.sort(), [child, deskChild].sort())
  assert.ok(existsSync(parent) && existsSync(child) && !existsSync(join(s.agentDir, 'session-storage-backup')))

  const done = await applyStorage(s.host)
  const at = (f: string, cwd: string) => join(s.sessions, enc(cwd), basename(f))
  assert.deepEqual(done.moves, seen.moves)
  assert.ok(!existsSync(parent) && !existsSync(child))
  assert.equal(await readFile(at(parent, s.scratch), 'utf8'), text)
  assert.equal(Math.round(statSync(at(parent, s.scratch)).mtimeMs), OLD.getTime())
  const moved = await readFile(at(child, s.project), 'utf8')
  const header = JSON.parse(moved.split('\n')[0])
  assert.deepEqual([header.id, header.cwd, header.extra, header.parentSession], ['project-0001', s.project, 'ü', at(parent, s.scratch)])
  assert.equal(moved.split('\n').slice(1).join('\n'), childBody, 'only the header line changes')
  assert.equal(Math.round(statSync(at(child, s.project)).mtimeMs), OLD.getTime())
  assert.equal(JSON.parse((await readFile(deskChild, 'utf8')).split('\n')[0]).parentSession, at(child, s.project))
  assert.equal(await readFile(join(done.backup!, 'knowledge-sessions', basename(parent)), 'utf8'), text)
  assert.equal(await locateChat(s.agentDir, parent), at(parent, s.scratch), 'an old path finds the chat')
  assert.equal(await locateChat(s.agentDir, '/etc/' + basename(parent)), '/etc/' + basename(parent), 'only inside the storage folders')
  assert.deepEqual(await applyStorage(s.host), {moves: [], parents: [], skipped: [], backup: null}, 'a second run has nothing to do')

  await appendFile(at(parent, s.scratch), line({type: 'message', id: 'm2'}))
  await utimes(at(parent, s.scratch), OLD, OLD)
  const undone = await undoStorage(s.host)
  assert.equal(undone.moves.length, 2)
  assert.equal(await readFile(parent, 'utf8'), text + line({type: 'message', id: 'm2'}))
  assert.equal(JSON.parse((await readFile(child, 'utf8')).split('\n')[0]).parentSession, parent)
  assert.ok(existsSync(deskChild), 'a chat that was always in a standard folder stays')
  assert.equal((await undoStorage(s.host)).moves.length, 0)
})

test('live, recent, unreadable and foreign chats are skipped, and move on a later run', async t => {
  const s = await setup(t)
  const open = await chat(s.sessions, 'live-000001', s.project)
  const recent = await chat(s.sessions, 'recent-0001', s.project, {when: new Date()})
  const foreign = await chat(s.knowledge, 'foreign-0001', join(s.root, 'elsewhere'))
  const broken = join(s.sessions, 'broken.jsonl')
  await writeFile(broken, 'not json\n')
  s.live.add(open)
  const first = await applyStorage(s.host)
  assert.equal(first.moves.length, 0)
  assert.deepEqual(new Map(first.skipped.map(x => [x.file, x.reason])), new Map([[open, 'live'], [recent, 'recent'], [foreign, 'unknown_folder'], [broken, 'unreadable']]))
  s.live.clear()
  assert.deepEqual((await applyStorage(s.host)).moves.map(m => m.from), [open])
  s.unknown()
  await assert.rejects(applyStorage(s.host), /does not report/)
})

test('a chat that goes live during the run is left alone', async t => {
  const s = await setup(t)
  const file = await chat(s.sessions, 'late-000001', s.project)
  s.host.settled = () => false
  const r = await applyStorage(s.host)
  assert.equal(r.moves.length, 0)
  assert.ok(existsSync(file))
})

test('a taken name is reported and neither file changes; an interrupted move is finished', async t => {
  const s = await setup(t)
  const taken = await chat(s.sessions, 'taken-00001', s.project)
  const other = join(s.sessions, enc(s.project), basename(taken))
  await mkdir(dirname(other), {recursive: true})
  await writeFile(other, 'something else\n')
  const half = await chat(s.sessions, 'half-000001', s.project)
  await link(half, join(s.sessions, enc(s.project), basename(half)))
  const r = await applyStorage(s.host)
  assert.deepEqual(r.skipped, [{file: taken, reason: 'taken'}])
  assert.equal(await readFile(other, 'utf8'), 'something else\n')
  assert.ok(existsSync(taken) && !existsSync(half) && existsSync(join(s.sessions, enc(s.project), basename(half))))
})

test('a symlinked project path goes to the real folder, a missing project keeps its recorded one', async t => {
  const s = await setup(t)
  await symlink(join(s.root, 'code'), join(s.root, 'alias'))
  const linked = await chat(s.sessions, 'linked-0001', join(s.root, 'alias', 'demo'))
  const gone = await chat(s.sessions, 'gone-000001', join(s.root, 'code', 'removed'))
  await applyStorage(s.host)
  assert.ok(existsSync(join(s.sessions, enc(s.project), basename(linked))))
  assert.ok(existsSync(join(s.sessions, enc(join(s.root, 'code', 'removed')), basename(gone))))
})

test('through the daemon: a live chat stays, old paths open the moved chat, Scratch stays Scratch', {timeout: 120000}, async t => {
  const s = await studio(t)
  const demo = join(s.code, 'demo'), sessions = join(s.agentDir, 'sessions'), knowledge = join(s.agentDir, 'knowledge-sessions')
  const note = await chat(knowledge, 'note-000001', s.scratch)
  const early = await chat(knowledge, 'early-00001', join(s.root, 'knowledge'))
  const old = await chat(sessions, 'demo-000001', demo)
  const open = await chat(sessions, 'demo-000002', demo)
  putAttention(s.agentDir, {id: 'demo-000001', kind: 'done', at: 1, name: 'n', text: 't', workspaceId: 'repo:demo', sessionFile: old})
  const held = await s.open('repo:demo', open)
  assert.equal((await s.api('control/session-storage', {action: 'apply'})).status, 400, 'needs confirming')
  const preview = await s.api('control/session-storage', {action: 'preview'})
  assert.equal(preview.json.moves.length, 3, JSON.stringify(preview.json))
  const {status, json} = await s.api('control/session-storage', {action: 'apply', confirmed: true})
  assert.equal(status, 200)
  assert.equal(json.moves.length, 3)
  assert.deepEqual(json.skipped, [{file: open, reason: 'live'}])
  const now = (f: string, cwd: string) => join(sessions, enc(cwd), basename(f))
  assert.equal((await s.api('attention')).json.items[0].sessionFile, now(old, demo))

  // The phone's cached list still names the old paths: through the daemon, and through a host's own switch.
  const again = await s.open('repo:demo', old)
  assert.equal((await again.call('session.snapshot')).data.sessionFile, now(old, demo))
  const list = (await held.call('session.list', {scope: 'all', refresh: true})).data.rows.map((r: any) => r.id).sort()
  assert.deepEqual(list, ['demo-000001', 'demo-000002', 'early-00001', 'note-000001'])
  const switched = await held.call('session.switch', {sessionPath: old})
  assert.equal(switched.data.state.sessionFile, now(old, demo))
  assert.ok(!existsSync(old), 'no second copy at the old path')

  for (const [file, cwd] of [[note, s.scratch], [early, join(s.root, 'knowledge')]]) {
    const scratch = await s.open('knowledge', now(file, cwd))
    assert.equal((await scratch.call('session.snapshot')).data.cwd, s.scratch)
  }
  assert.equal((await s.api('sessions', {workspaceId: 'knowledge', sessionFile: now(old, demo)})).status, 409, 'a project chat does not open in Scratch')
  assert.equal((await s.api('sessions', {workspaceId: 'repo:demo', sessionFile: now(note, s.scratch)})).status, 409)

  // Changing the Scratch folder keeps the chats of the earlier one.
  await mkdir(join(s.code, 'Notes', 'New'), {recursive: true})
  assert.equal((await s.api('control/chat', {folder: 'Notes/New'})).status, 200)
  const listed = (await s.api('workspaces')).json.workspaces[0]
  assert.ok(listed.aliases.includes(s.scratch), JSON.stringify(listed))
  await s.open('knowledge', now(note, s.scratch))
})
