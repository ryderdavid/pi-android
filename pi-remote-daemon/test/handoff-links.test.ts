// openspec link-handoff-chats: the worker of a handoff has a name from the start, and both chats lead to each other.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { chmod, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { readFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { chatId } from '../src/attention.ts'
import { fingerprint } from '../src/handoff-spec.ts'
import { addLink, bindWorker, readLinks, startWorker } from '../src/handoff-links.ts'
import { studio } from './studio-harness.ts'

const { reading } = JSON.parse(readFileSync(new URL('./fixtures/handoff-briefs.json', import.meta.url), 'utf8'))
const link = (sessionId: string) => ({ sessionId, kind: 'new_change' as const, title: 'Offline  history\n', change: 'add-offline-history', brief: null,
  workspaceId: 'worktree:reader:add-offline-history', source: { workspaceId: 'repo:app', file: '/s/2026_a.jsonl' } })

test('the worker is the unsaved conversation in which the first turn begins', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-links-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  assert.deepEqual(readLinks(dir), [])
  addLink(dir, link('sess_a')); addLink(dir, link('sess_b'))
  assert.equal(bindWorker(dir, 'sess_other', join(dir, 'x.jsonl')), null, 'an ordinary session')
  assert.equal(bindWorker(dir, 'sess_a', join(dir, 'one.jsonl')), 'Offline history')
  assert.equal(bindWorker(dir, 'sess_a', join(dir, 'two.jsonl')), 'Offline history')
  await writeFile(join(dir, 'saved.jsonl'), '{}')
  assert.equal(bindWorker(dir, 'sess_a', join(dir, 'saved.jsonl')), null, 'an existing chat is neither renamed nor linked')
  startWorker(dir, 'sess_a', join(dir, 'saved.jsonl'))
  assert.equal(readLinks(dir)[0].started, false)
  startWorker(dir, 'sess_a', join(dir, 'two.jsonl'))
  assert.equal(bindWorker(dir, 'sess_a', join(dir, 'three.jsonl')), null, 'a later chat in the same process is another one')
  assert.deepEqual(readLinks(dir).map(l => [l.sessionId, l.worker.file, l.started]), [['sess_a', join(dir, 'two.jsonl'), true], ['sess_b', null, false]])
})

const git = (cwd: string, ...args: string[]) => execFileSync('/usr/bin/git', ['-c', 'user.name=Lab', '-c', 'user.email=lab@localhost', ...args], { cwd })

test('real hosts: a new change and a continued one, from the first moment to after a restart', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const bin = join(s.root, 'bin'), path = process.env.PATH
  await mkdir(bin)
  await writeFile(join(bin, 'bd'), `#!/bin/sh\n[ "$1" = init ] && { mkdir .beads; echo '{}' > .beads/metadata.json; }\n[ "$1" = create ] && echo "lab-$$"\nexit 0\n`)
  await chmod(join(bin, 'bd'), 0o755)
  process.env.PATH = bin + ':' + path
  t.after(() => { process.env.PATH = path })
  const repo = join(s.code, 'other')
  git(repo, 'init', '-q', '-b', 'main'); git(repo, 'commit', '-q', '--allow-empty', '-m', 'Initial')
  const { repo: _, ...card } = reading

  const source = await s.open('repo:demo')
  s.says('Agreed:\n```pi-ui\n' + JSON.stringify(card) + '\n```')
  await source.turn('Offline history, please')
  s.says(null)
  const links = async (id: string) => { const r = await s.api(`sessions/${id}/handoffs`); assert.equal(r.status, 200); return r.json }
  assert.deepEqual(await links(source.id), { source: null, workers: [] })

  const p = await s.api('control/handoff/preview', { sourceSessionId: source.id, targetMode: 'existing_repo', targetRepo: 'other', branchOrWorktree: card.change,
    briefFingerprint: fingerprint(JSON.stringify(card)), createOpenSpecSeed: true, initBeadsGraph: true, autoStartGoalLoop: false })
  assert.equal(p.json.planning, 'complete', JSON.stringify(p.json))
  const accepted = Object.fromEntries(p.json.corrections.filter((c: any) => c.accept).map((c: any) => [c.field, c.to]))
  const made = await s.api('control/handoff', { nonce: p.json.nonce, approvePreparation: true, autoStartGoalLoop: false, accepted })
  assert.equal(made.status, 200, JSON.stringify(made.json))
  assert.deepEqual((await links(source.id)).workers, [], 'nothing to open before the app has opened it')

  const worker = await s.open(made.json.workspaceId, undefined, false, made.json.sessionId)
  assert.equal(worker.id, made.json.sessionId)
  const until = async (match: (l: any) => boolean, id = source.id) => {
    for (const end = Date.now() + 10000; ; await delay(50)) { const l = await links(id); if (match(l)) return l; if (Date.now() > end) throw Error(JSON.stringify(l)) }
  }
  const [fresh] = (await until(l => l.workers.length === 1)).workers
  assert.deepEqual([fresh.name, fresh.state, fresh.change, fresh.brief, fresh.workspaceId, fresh.cwd],
    [card.title, 'new', card.change, fingerprint(JSON.stringify(card)), made.json.workspaceId, made.json.cwd])
  assert.equal((await worker.call('session.snapshot', { messages: false })).data.sessionName, card.title, 'named before the first message')

  s.slow(1500)
  const running = worker.turn('Read the proposal, design, specs, tasks.md and handoff.json')
  await until(l => l.workers[0].state === 'working' && l.workers[0].name === card.title)
  await running; s.slow(0)
  await until(l => l.workers[0].state === 'idle')
  s.says('Shall I go on?')
  await worker.turn('Next')
  await until(l => l.workers[0].state === 'waiting')
  s.says(null)
  const back = (await links(worker.id)).source
  assert.deepEqual([back.workspaceId, chatId(back.file), back.firstMessage], ['repo:demo', chatId((await s.api('sessions')).json.sessions.find((x: any) => x.sessionId === source.id).sessionFile), 'Offline history, please'])

  // The owner's own name shows, and a new chat in the worker's process is not the worker.
  await worker.call('session.name', { name: 'Reading offline' })
  await until(l => l.workers[0].name === 'Reading offline')
  const file = (await links(source.id)).workers[0].file
  await worker.call('session.new', {})
  assert.equal((await links(source.id)).workers[0].file, file)
  assert.equal((await links(source.id)).workers[0].name, 'Reading offline', 'read from the file once it is closed')

  // Continue: the app opens the reserved session and then a second conversation in it.
  await mkdir(join(repo, 'openspec', 'changes', 'tidy'), { recursive: true })
  await writeFile(join(repo, 'openspec', 'changes', 'tidy', 'proposal.md'), '## Why\n\nIt is untidy.\n')
  await writeFile(join(repo, 'openspec', 'changes', 'tidy', 'tasks.md'), '# Tasks\n\n- [ ] 1.1 Tidy\n')
  const q = await s.api('control/handoff/preview', { intent: 'continue_change', sourceSessionId: source.id, targetWorkspace: 'repo:other', change: 'tidy' })
  assert.equal(q.status, 200, JSON.stringify(q.json))
  const c = await s.api('control/handoff', { intent: 'continue_change', nonce: q.json.nonce, approveOpen: true })
  const second = await s.open('repo:other', undefined, false, c.json.sessionId)
  await second.call('session.new', {})
  await delay(300)
  assert.equal((await second.call('session.snapshot', { messages: false })).data.sessionName, 'tidy')
  await second.turn('Continue')
  const two = (await until(l => l.workers.length === 2 && l.workers[0].state === 'idle')).workers
  assert.deepEqual(two.map((w: any) => [w.name, w.change, !!w.brief]), [['tidy', 'tidy', false], ['Reading offline', card.change, true]])
  assert.equal(chatId((await links(second.id)).source.file), chatId(back.file))

  // Another daemon, with none of these processes: the original is opened from its file and still knows both.
  const next = await s.secondDaemon()
  const again = (await next.api('sessions', { workspaceId: 'repo:demo', sessionFile: back.file })).json.sessionId
  const kept = (await next.api(`sessions/${again}/handoffs`)).json
  assert.deepEqual(kept.workers.map((w: any) => [w.name, w.file]), two.map((w: any) => [w.name, w.file]))

  // A damaged record costs the links, not the chats.
  await writeFile(join(s.agentDir, 'studio-handoffs.json'), '{')
  assert.deepEqual(await links(source.id), { source: null, workers: [] })
  await source.turn('Still here?')
  assert.equal(await readFile(join(s.agentDir, 'studio-handoffs.json'), 'utf8'), '{')
  assert.equal((await s.api('sessions/sess_none/handoffs')).status, 404)
})
