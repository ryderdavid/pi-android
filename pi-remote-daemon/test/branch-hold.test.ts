// Why branches stay off main, and the chat that is told when it can go on (openspec settle-finished-branches).
import { test, type TestContext } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { chmodSync, mkdirSync, mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { BranchWaits, holdsIn, type WaitHost } from '../src/branch-hold.ts'
import { finish, start, whereabouts } from '../src/build-line.ts'
import { BuildWatch } from '../src/build-watch.ts'

const env = { ...process.env, GIT_AUTHOR_NAME: 'T', GIT_AUTHOR_EMAIL: 't@x', GIT_COMMITTER_NAME: 'T', GIT_COMMITTER_EMAIL: 't@x', GIT_CONFIG_GLOBAL: '/dev/null' }
const git = (cwd: string, ...args: string[]) => execFileSync('git', ['-C', cwd, ...args], { env, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim()
function lab(t: TestContext) {
  const root = realpathSync(mkdtempSync(join(tmpdir(), 'pi-hold-'))), agentDir = join(root, 'agent'), states = join(root, 'states.json')
  t.after(() => rmSync(root, { recursive: true, force: true })); mkdirSync(agentDir)
  const put = (cwd: string, files: Record<string, string>, subject = 'work') => {
    for (const [f, text] of Object.entries(files)) { mkdirSync(dirname(join(cwd, f)), { recursive: true }); writeFileSync(join(cwd, f), text); git(cwd, 'add', '-f', f) }
    git(cwd, 'commit', '-qm', subject); return git(cwd, 'rev-parse', 'HEAD')
  }
  const repo = (name: string) => { const at = join(root, name); mkdirSync(at); git(at, 'init', '-q', '-b', 'main'); put(at, { 'a.kt': '1', '.beads/metadata.json': '{}' }); return at }
  const tree = (main: string, branch: string) => { const cwd = join(root, branch.replaceAll('/', '-')); git(main, 'worktree', 'add', '-q', '-b', branch, cwd, 'main'); return cwd }
  const hold = (cwd: string, more: object) => git(cwd, 'config', '--local', '--replace-all', `branch.${git(cwd, 'branch', '--show-current')}.pi-hold`, JSON.stringify({ why: 'unfinished', text: '', commit: git(cwd, 'rev-parse', 'HEAD'), at: '2026-12-29T10:00:00.000Z', ...more }))
  // Stands in for bd: the states by board and issue. A board that is missing cannot be read.
  const bd = join(root, 'bd'); writeFileSync(bd, `#!/usr/bin/env node
const s=JSON.parse(require('fs').readFileSync(${JSON.stringify(states)},'utf8'))[process.env.BEADS_DIR],id=process.argv[4]
if(!s||!s[id])process.exit(1);console.log(JSON.stringify([{id,title:'x',status:s[id]}]))`); chmodSync(bd, 0o755)
  const board = (all: Record<string, Record<string, string>>) => writeFileSync(states, JSON.stringify(Object.fromEntries(Object.entries(all).map(([at, s]) => [join(at, '.beads'), s]))))
  return { root, agentDir, put, repo, tree, hold, bd, board }
}
const chatFile = '/s/2026-12-29T10-00-00-000Z_01a2bb35-9435-758c.jsonl'
function host(repos: string[], more: Partial<WaitHost> = {}) {
  const sent: [string, string][] = [], busy = new Set<string>()
  const h: WaitHost = { repos: async () => repos, chatIn: async () => null, place: async c => ({ sessionFile: c.file, workspaceId: 'repo:app' }), busy: async () => busy, send: async (c, text) => { sent.push([c.id, text]) }, ...more }
  return { h, sent, busy }
}

test('a branch that waits for an issue in another repository: its chat is told once, when the last one is closed and the chat is idle', async t => {
  const l = lab(t), app = l.repo('app'), ext = l.repo('ext'), cwd = l.tree(app, 'feat/half.one')
  l.put(cwd, { 'half.kt': '1' })
  l.hold(cwd, { why: 'waits', text: 'the package has its half', issues: [{ id: 'ext-6bo', repo: ext }, { id: 'app-1.2', repo: app }], chat: chatFile })
  const { h, sent, busy } = host([app, ext, join(l.root, 'agent')]), waits = new BranchWaits(l.agentDir, h, l.bd), kept = (await holdsIn(app)).get('feat/half.one')!
  l.board({ [ext]: { 'ext-6bo': 'closed' }, [app]: { 'app-1.2': 'open' } })
  await waits.look(); assert.deepEqual([sent.length, waits.isFree(app, 'feat/half.one', kept)], [0, false])
  l.board({ [app]: { 'app-1.2': 'closed' } })
  await waits.look(); assert.equal(waits.isFree(app, 'feat/half.one', kept), false, 'a board that cannot be read')
  l.board({ [ext]: { 'ext-6bo': 'closed' }, [app]: { 'app-1.2': 'closed' } }); busy.add('01a2bb35-9435-758c')
  await waits.look(); assert.deepEqual([sent.length, waits.isFree(app, 'feat/half.one', kept)], [0, true], 'not while it works')
  busy.clear()
  await waits.look(); await waits.look()
  // Another daemon, or this one after a restart.
  await new BranchWaits(l.agentDir, h, l.bd).look()
  assert.equal(sent.length, 1)
  assert.equal(sent[0][0], '01a2bb35-9435-758c')
  assert.match(sent[0][1], /the branch feat\/half\.one of app waited for is done\. ext-6bo, app-1\.2 are closed\. You had written: "the package has its half"[^]*no yes to build/)
  // Landed: nothing is kept of it.
  git(cwd, 'config', '--local', '--unset-all', 'branch.feat/half.one.pi-hold')
  await waits.look(); assert.equal(readFileSync(join(l.agentDir, 'branch-waits.json'), 'utf8'), '{}')
})

test('new work ends the wait, a chat that cannot be reached is tried three times, and the one of the folder steps in', async t => {
  const l = lab(t), app = l.repo('app'), cwd = l.tree(app, 'half'), first = l.put(cwd, { 'half.kt': '1' }), wait = { why: 'waits', issues: [{ id: 'app-1', repo: app }], chat: chatFile }
  l.board({ [app]: { 'app-1': 'closed' } })
  let tries = 0
  const down = host([app], { send: async () => { tries++; throw Error('no') } }), waits = new BranchWaits(l.agentDir, down.h, l.bd)
  l.hold(cwd, wait)
  t.mock.method(console, 'warn', () => {})
  for (let i = 0; i < 5; i++) await waits.look()
  assert.equal(tries, 3)
  l.put(cwd, { 'more.kt': '1' })
  const { h, sent } = host([app], { place: async c => ({ sessionFile: c.file, workspaceId: c.id === 'here' ? 'repo:app' : null }), chatIn: async at => at === cwd ? { id: 'here', file: '/s/here.jsonl' } : null }), later = new BranchWaits(l.agentDir, h, l.bd)
  await later.look(); assert.equal(sent.length, 0, 'the reason was for ' + first)
  l.hold(cwd, wait); await later.look()
  assert.deepEqual(sent.map(s => s[0]), ['here'])
})

test('the card gets each reason, and what can go on or was not explained comes first', async t => {
  const l = lab(t), app = l.repo('app'), at = Date.now()
  finish(l.agentDir, start(l.agentDir, whereabouts(app), process.pid).id, true, at, '7')
  const work = (branch: string, more?: object, files: Record<string, string> = { [branch + '.kt']: '1' }) => { const cwd = l.tree(app, branch); l.put(cwd, files); if (more) l.hold(cwd, more); return cwd }
  work('later', { text: 'the tests' }); work('ask', { why: 'owner', text: 'Which colour?' }); work('forgot'); work('plans', undefined, { 'openspec/changes/x/tasks.md': 'x' })
  work('wait', { why: 'waits', text: '', issues: [{ id: 'app-1', repo: app }] }); work('go', { why: 'waits', text: 'x', issues: [{ id: 'app-2', repo: app }] })
  const old = work('old', { text: 'then' }); l.put(old, { 'new.kt': '1' })
  // Its plan says finished. Its chat says it waits.
  const done = work('done', undefined, { 'd.kt': '1', 'openspec/changes/d/tasks.md': '- [x] 1.1 All\n' }); l.hold(done, { why: 'owner', text: 'Keep it?' })
  l.board({ [app]: { 'app-1': 'open', 'app-2': 'closed' } })
  const { h } = host([app]), waits = new BranchWaits(l.agentDir, h, l.bd); await waits.look()
  const watch = new BuildWatch(l.agentDir, { ...h, title: async () => null, free: (r, b, x) => waits.isFree(r, b, x) })
  await watch.look([app]); await watch.refresh()
  const seen = watch.projects[0].unfinished.map(u => [u.branch, u.why?.kind ?? null, u.why?.text ?? '', u.why?.issues.join() ?? ''])
  assert.equal(seen[0][0], 'go'); assert.deepEqual(seen.slice(1, 3).map(s => s[0]).sort(), ['forgot', 'old'])
  assert.deepEqual(seen.sort((a, b) => a[0]! < b[0]! ? -1 : 1), [['ask', 'owner', 'Which colour?', ''], ['done', 'owner', 'Keep it?', ''], ['forgot', 'none', '', ''], ['go', 'free', 'x', 'app-2'], ['later', 'unfinished', 'the tests', ''], ['old', 'none', '', ''], ['plans', null, '', ''], ['wait', 'waits', '', 'app-1']])
  assert.deepEqual(watch.ready.map(r => r.branch), [])
})

test('what is no reason of the package is not one', async t => {
  const l = lab(t), app = l.repo('app'), cwd = l.tree(app, 'odd'); l.put(cwd, { 'x.kt': '1' })
  for (const bad of [{ why: 'because' }, { why: 'waits' }, { why: 'waits', issues: [{ id: '--db=/x', repo: app }] }, { why: 'waits', issues: [{ id: 'app-1', repo: 'relative' }] }, { text: 5 }]) {
    l.hold(cwd, bad); assert.equal((await holdsIn(app)).size, 0, JSON.stringify(bad))
  }
  assert.equal((await holdsIn(l.agentDir)).size, 0, 'no repository')
})
