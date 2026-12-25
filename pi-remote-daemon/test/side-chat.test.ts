// The side chat of a session (openspec btw-side-chat), through a real SDK host, a scripted model and a real `bd`.
import assert from 'node:assert/strict'
import test from 'node:test'
import { execFile } from 'node:child_process'
import { chmod, mkdir, readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { setTimeout as delay } from 'node:timers/promises'
import { studio, systemOf } from './studio-harness.ts'

const run = promisify(execFile)
const hasBd = await run('bd', ['--version']).then(() => true, () => false)
type Chat = Awaited<ReturnType<Awaited<ReturnType<typeof studio>>['open']>>

const bd = async (project: string, ...args: string[]) =>
  JSON.parse((await run('bd', [...args, '--json'], { cwd: project, env: { ...process.env, BEADS_DIR: join(project, '.beads') } })).stdout || '[]')
const board = (project: string, prefix: string) =>
  run('bd', ['init', '--non-interactive', '--quiet', '--skip-agents', '--skip-hooks', '--prefix', prefix], { cwd: project })

/** Asks on the side and waits for the answer. */
async function ask(chat: Chat, text: string, about?: string) {
  const from = chat.frames.length
  const r = await chat.call('side.ask', { text, ...(about ? { about } : {}) })
  assert.equal(r.ok, true, JSON.stringify(r.error))
  return (await chat.wait(f => f.name === 'side' && f.data.running === false, from)).data
}
const said = (request: any) => { const c = request.messages.at(-1).content; return typeof c === 'string' ? c : c.map((b: any) => b.text ?? '').join('') }
const isSide = (request: any) => systemOf(request).includes("owner's side questions")

test('a question on the side is answered during a turn and leaves the main chat alone', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('Add offline search')
  s.scripts(r => isSide(r) ? { text: 'Not yet.' } : { text: 'Working on it.', slowMs: 2500 })
  await chat.call('chat.send', { message: 'carry on' })
  await chat.wait(f => f.name === 'agent' && f.data?.type === 'agent_start')
  const from = chat.frames.length
  const view = await ask(chat, 'Will old articles show up?')
  assert.deepEqual(view.items.map((i: any) => [i.role, i.text]), [['owner', 'Will old articles show up?'], ['side', 'Not yet.']])
  assert.equal(view.unread, true)
  assert.ok(!chat.frames.slice(from).some(f => f.name === 'agent' && f.data?.type === 'agent_settled'), 'the turn is still running')
  await chat.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled', from)
  const main = (await chat.call('session.messages')).data
  assert.ok(!JSON.stringify(main).includes('Will old articles'))

  const request = s.requests.find(isSide)
  assert.match(said(request), /\[User\]: Add offline search/)
  assert.deepEqual(request.tools.map((x: any) => x.function.name).sort(), ['find', 'grep', 'ls', 'read'])
  const stats = (await chat.call('session.snapshot', {})).data
  assert.ok(stats.tokens.input >= 10, 'its usage is counted in the chat')
})

test('later questions carry only what is new, and seeing the answer puts the light out', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('first task')
  await ask(chat, 'one')
  const seen = (await chat.call('side.seen')).data
  assert.equal(seen.unread, false)
  await chat.turn('second task')
  await ask(chat, 'two')
  const last = said(s.requests.filter(isSide).at(-1))
  assert.match(last, /since your last answer/)
  assert.match(last, /second task/)
  assert.doesNotMatch(last, /first task/)
  await ask(chat, 'three')
  assert.equal(said(s.requests.filter(isSide).at(-1)), 'three')
})

test('the thread is in the chat file: a new process has it, and tells the model about it', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  s.scripts(r => isSide(r) ? { text: 'Blue.' } : null)
  await ask(chat, 'Which colour?')
  const { sessionFile } = (await chat.call('session.snapshot', {})).data
  assert.match(await readFile(sessionFile, 'utf8'), /"customType":"studio.side"/)
  await s.api('sessions/' + chat.id, undefined, 'DELETE')
  await delay(300)
  const again = await s.open('repo:demo', sessionFile)
  const view = (await again.call('side.state')).data
  assert.deepEqual(view.items.map((i: any) => i.text), ['Which colour?', 'Blue.'])
  assert.equal(view.unread, true)
  await ask(again, 'Why?')
  assert.match(said(s.requests.filter(isSide).at(-1)), /<earlier-side-chat>\nOwner: Which colour\?\n\nSide chat: Blue\./)
  const empty = (await again.call('side.clear')).data
  assert.deepEqual([empty.items, empty.unread], [[], false])
  assert.deepEqual((await again.call('side.state')).data.items, [])
  // Another conversation in the same process has its own.
  await ask(again, 'mine')
  await again.call('session.new', {})
  assert.deepEqual((await again.call('side.state')).data.items, [])
})

test('stopping, a second question meanwhile, and a model that fails', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  s.scripts(r => isSide(r) ? { text: 'Half an', slowMs: 4000 } : null)
  const from = chat.frames.length
  await chat.call('side.ask', { text: 'slow one' })
  await chat.wait(f => f.name === 'side.text', from)
  assert.equal((await chat.call('side.ask', { text: 'too soon' })).error.code, 'busy')
  await chat.call('side.stop')
  const stopped = (await chat.wait(f => f.name === 'side' && f.data.running === false, from)).data
  assert.deepEqual([stopped.items.at(-1).stopped, stopped.items.at(-1).text, stopped.unread], [true, 'Half an', false])
  s.scripts(null)
  s.fails(true)
  const failed = await ask(chat, 'will this work?')
  assert.ok(failed.items.at(-1).error)
  s.fails(false)
  assert.equal((await ask(chat, 'and now?')).items.at(-1).text, 'done')
})

test('a working side chat is not idle for a handover', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  s.config.handoverQuietMs = 0
  s.scripts(r => isSide(r) ? { text: 'x', slowMs: 1500 } : null)
  const from = chat.frames.length
  await chat.call('side.ask', { text: 'slow' })
  assert.equal((await s.api('sessions/' + chat.id + '/handover/begin', {})).status, 409)
  await chat.wait(f => f.name === 'side' && f.data.running === false, from)
})

test('bringing back writes a summary or the whole side chat and sends nothing', async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  assert.equal((await chat.call('side.digest', {})).ok, false)
  s.scripts(r => isSide(r) ? { text: 'Rebuild the index.' } : { text: 'Please rebuild the index.' })
  await ask(chat, 'How do we fix it?')
  assert.equal((await chat.call('side.digest', { whole: true })).data.text, 'Me: How do we fix it?\n\nAnswer: Rebuild the index.')
  assert.equal((await chat.call('side.digest', {})).data.text, 'Please rebuild the index.')
  assert.ok(!s.requests.at(-1).tools?.length)
  assert.equal((await chat.call('session.snapshot', {})).data.messageCounts.user, 1)
})

const pinning = (title: string) => (r: any) => isSide(r) ? { tool: { name: 'pin_idea', args: { title, note: 'Needs its own index.' } } } : null

test('pinning, editing, undoing and listing ideas on the project board', { skip: !hasBd }, async t => {
  const s = await studio(t)
  const demo = join(s.code, 'demo')
  await board(demo, 'dem')
  const chat = await s.open('repo:demo')
  await chat.turn('Add offline search')
  s.scripts(pinning('Search "inside" $(highlights)'))
  const view = await ask(chat, 'Pin that for later')
  assert.deepEqual(view.pins, { available: true, board: 'demo' })
  const item = view.items.at(-1)
  assert.deepEqual([item.role, item.pin.state, item.pin.board, view.unread], ['pin', 'saved', 'demo', true])
  const [issue] = await bd(demo, 'list', '--all')
  assert.deepEqual([issue.title, issue.status, issue.labels], ['Search "inside" $(highlights)', 'deferred', ['pinned']])
  assert.deepEqual(await bd(demo, 'ready'), [])

  assert.equal((await chat.call('side.digest', { whole: true })).ok, false, 'a pin alone is nothing to bring back')

  await chat.call('side.pinEdit', { id: item.id, title: '--force highlights', note: 'New note' })
  const { pins } = (await chat.call('side.pins')).data
  assert.deepEqual(pins.map((p: any) => [p.id, p.title, p.note, p.from]), [[item.pin.issue, '--force highlights', 'New note', 'Add offline search']])
  const undone = (await chat.call('side.pinUndo', { id: item.id })).data
  assert.equal(undone.items.at(-1).pin.state, 'undone')
  assert.deepEqual(await bd(demo, 'list', '--all'), [])
  assert.equal((await chat.call('side.pinUndo', { id: item.id })).error.code, 'not_found')
})

test('without a board the idea waits until a project is picked', { skip: !hasBd }, async t => {
  const s = await studio(t)
  const other = join(s.code, 'other')
  await board(other, 'oth')
  const chat = await s.open('knowledge')
  await chat.turn('hello')
  s.scripts(pinning('A tide widget'))
  const view = await ask(chat, 'Pin that')
  const item = view.items.at(-1)
  assert.deepEqual([item.pin.state, item.pin.projects, view.pins.board], ['choose', ['other'], null])
  assert.deepEqual(await bd(other, 'list', '--all'), [])
  assert.equal((await chat.call('side.pinOn', { id: item.id, project: '../agent' })).error.code, 'not_found')
  const saved = (await chat.call('side.pinOn', { id: item.id, project: 'other' })).data.items.at(-1).pin
  assert.deepEqual([saved.state, saved.board], ['saved', 'other'])
  assert.equal((await bd(other, 'list', '--all'))[0].status, 'deferred')
})

test('a board that fails halfway keeps nothing and says so', async t => {
  // A stand-in `bd` that creates and deletes but cannot update.
  const s = await studio(t)
  const bin = join(s.root, 'bin'), log = join(s.root, 'bd.log')
  await mkdir(bin)
  await writeFile(join(bin, 'bd'), `#!/bin/sh\necho "$1" >> '${log}'\ncase "$1" in create) echo '{"id":"dem-1"}';; update) echo 'database is locked' >&2; exit 1;; *) echo '{}';; esac\n`)
  await chmod(join(bin, 'bd'), 0o755)
  await mkdir(join(s.code, 'demo', '.beads'))
  await writeFile(join(s.code, 'demo', '.beads', 'metadata.json'), '{}')
  const path = process.env.PATH
  process.env.PATH = bin + ':' + path
  t.after(() => { process.env.PATH = path })
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  s.scripts(pinning('An idea'))
  const { pin } = (await ask(chat, 'Pin that')).items.at(-1)
  assert.deepEqual([pin.state, pin.error], ['failed', 'database is locked'])
  assert.deepEqual((await readFile(log, 'utf8')).trim().split('\n'), ['create', 'update', 'delete'])
})
