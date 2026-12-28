import { test, type TestContext } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, realpathSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { changeLine, enter, finish, markReady, readLine, start, whereabouts } from '../src/build-line.ts'
import { BuildWatch } from '../src/build-watch.ts'
import { findWork, openSteps } from '../src/build-work.ts'
import { chatsOfWork } from '../src/spec-chats.ts'

const env = { ...process.env, GIT_AUTHOR_NAME: 'T', GIT_AUTHOR_EMAIL: 't@x', GIT_COMMITTER_NAME: 'T', GIT_COMMITTER_EMAIL: 't@x', GIT_CONFIG_GLOBAL: '/dev/null' }
const git = (cwd: string, ...args: string[]) => execFileSync('git', ['-C', cwd, ...args], { env, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim()
function lab(t: TestContext) {
  const root = realpathSync(mkdtempSync(join(tmpdir(), 'pi-work-'))), main = join(root, 'app'), agentDir = join(root, 'agent')
  t.after(() => rmSync(root, { recursive: true, force: true }))
  mkdirSync(main); git(main, 'init', '-q', '-b', 'main')
  const commit = (cwd: string, subject: string, files: Record<string, string>) => {
    for (const [f, text] of Object.entries(files)) { mkdirSync(dirname(join(cwd, f)), { recursive: true }); writeFileSync(join(cwd, f), text); git(cwd, 'add', f) }
    git(cwd, 'commit', '-qm', subject); return git(cwd, 'rev-parse', 'HEAD')
  }
  const tree = (branch: string) => { const cwd = join(root, branch.replaceAll('/', '-')); git(main, 'worktree', 'add', '-q', '-b', branch, cwd, 'main'); return cwd }
  return { root, main, agentDir, commit, tree, first: commit(main, 'first', { 'a.kt': '1' }) }
}
const plan = (change: string, tasks: string, title?: string) => ({ [`openspec/changes/${change}/tasks.md`]: tasks, ...(title ? { [`openspec/changes/${change}/proposal.md`]: `# ${title}\n\n## Why\n` } : {}) })
const DONE = '- [x] 1.1 Build it\n- [ ] 2.1 Rollout after the owner\'s yes: daemon release, then the app.\n'

test('release steps are not open work', () => {
  assert.deepEqual(openSteps(DONE), { steps: 2, left: 0 })
  assert.deepEqual(openSteps('- [ ] 3.1 After a yes: merge, daemon, build, sign-off.\n- [ ] 1.2 Card\n  - [x] sub\n'), { steps: 3, left: 1 })
  assert.deepEqual(openSteps('nothing'), { steps: 0, left: 0 })
})

test('work on main is one entry per effort, without what changes no build', async t => {
  const l = lab(t)
  l.commit(l.main, 'The list (abc-x1y.1)', { 'list.kt': '1', ...plan('add-list', DONE, 'A list of things') })
  l.commit(l.main, 'The list has pictures (abc-x1y.2)', { 'list.kt': '2' })
  l.commit(l.main, 'Crash on rotation (abc-q0w)', { 'fix.kt': '1' })
  l.commit(l.main, 'Board: later (abc-zzz) [skip ci]', { 'design/b.html': '1', 'docs/n.md': '1' })
  l.commit(l.main, 'Plan: something', plan('plan-only', '- [ ] 1.1 All of it\n'))
  l.commit(l.main, 'Build 7: a list', { 'v.gradle': '7' })
  const found = await findWork(l.main, 'main', [l.first])
  assert.deepEqual(found.map(f => [f.key, f.title, f.subject, f.commits, f.finished]),
    [['issue abc-q0w', null, 'Crash on rotation', 0, true], ['change add-list', 'A list of things', 'The list', 0, true]])
  assert.deepEqual(found[1].issues.sort(), ['abc-x1y.1', 'abc-x1y.2'])
  assert.deepEqual((await findWork(l.main, 'main', [l.first])).map(f => f.id), found.map(f => f.id), 'the ids stay')
  assert.deepEqual(await findWork(l.main, 'main', [git(l.main, 'rev-parse', 'HEAD')]), [])
})

test('a branch is ready when only its release is open and nothing is uncommitted', async t => {
  const l = lab(t), a = l.tree('feat/a'), b = l.tree('feat/b'), c = l.tree('feat/c'), d = l.tree('feat/d'), e = l.tree('release/copied')
  l.commit(a, 'A (abc-aaa)', { 'a2.kt': '1', ...plan('do-a', DONE, 'Do A') })
  l.commit(b, 'B', { 'b.kt': '1', ...plan('do-b', '- [x] 1.1 x\n- [ ] 1.2 y\n- [ ] 1.3 z\n- [ ] 2.1 Release\n') })
  l.commit(c, 'No plan at all', { 'c.kt': '1' })
  l.commit(d, 'Board only', { 'design/x.html': '1' })
  git(e, 'commit', '-q', '--allow-empty', '-m', 'other'); git(e, 'cherry-pick', 'feat/a'); git(l.main, 'cherry-pick', 'feat/a')
  const l1 = l.commit(a, 'A more', { 'a3.kt': '1' })
  const see = async () => Object.fromEntries((await findWork(l.main, 'main', [git(l.main, 'rev-parse', 'HEAD')])).map(f => [f.branch, [f.finished, f.left, f.commits]]))
  // What was copied to main is there: of feat/a one commit is left, which has no plan of its own.
  assert.deepEqual(await see(), { 'feat/a': [false, null, 1], 'feat/b': [false, 2, 1], 'feat/c': [false, null, 1] })
  l.commit(a, 'A done', { 'a4.kt': '1', ...plan('do-a', DONE + '\n') })
  assert.deepEqual((await see())['feat/a'], [true, 0, 2])
  writeFileSync(join(a, 'a4.kt'), '2'); assert.deepEqual((await see())['feat/a'], [false, 0, 2])
  git(a, 'checkout', '-q', '--', '.')
  assert.equal(l1.length, 40)
  assert.deepEqual(await findWork(l.main, 'main', [l1], Date.now() + 15 * 86400_000).then(f => f.filter(x => x.branch)), [], 'old branches are left alone')
})

test('whose work it is: the chat that did most of it, and for a branch one in its worktree', async t => {
  const l = lab(t), roots = [join(l.root, 'sessions')], tree = join(l.root, 'tree')
  mkdirSync(roots[0])
  const chat = (id: string, cwd: string, ...commands: [string, string][]) => writeFileSync(join(roots[0], `x_${id}.jsonl`), [{ type: 'session', id, cwd, timestamp: '2026-12-01T00:00:00Z' },
    { type: 'session_info', name: 'Chat ' + id }, ...commands.map(([at, command], i) => ({ type: 'message', timestamp: at, message: { role: 'assistant', timestamp: Date.parse(at), content: [{ type: 'toolCall', id: id + i, name: 'bash', arguments: { command } }] } })),
    ...commands.map(([at], i) => ({ type: 'message', timestamp: at, message: { role: 'toolResult', timestamp: Date.parse(at), toolCallId: id + i, isError: false, content: [{ type: 'text', text: 'ok' }] } }))].map(x => JSON.stringify(x)).join('\n') + '\n')
  chat('aaaaaaaa', l.main, ['2026-12-02T00:00:00Z', 'git add openspec/changes/do-a/tasks.md'])
  chat('bbbbbbbb', l.main, ['2026-12-03T00:00:00Z', 'git add openspec/changes/do-a/tasks.md'], ['2026-12-03T00:01:00Z', 'git commit openspec/changes/do-a/design.md'], ['2026-12-03T00:02:00Z', 'bd close abc-q0w'])
  chat('cccccccc', tree)
  chat('dddddddd', l.main, ['2026-12-09T00:00:00Z', 'git add openspec/changes/do-a/tasks.md'])
  const g = (key: string, changes: string[], issues: string[] = [], cwd: string | null = null) => ({ key, changes, issues, cwd })
  const own = await chatsOfWork(roots, new Set([l.main, tree]), [g('a', ['do-a']), g('i', [], ['abc-q0w']), g('b', ['do-a'], [], tree), g('n', ['other'])])
  assert.deepEqual([...own].map(([k, v]) => [k, v.name]), [['a', 'Chat bbbbbbbb'], ['i', 'Chat bbbbbbbb'], ['b', 'Chat cccccccc']])
})

test('found work is listed, sent and gone once it is out; an empty line says what went out last', async t => {
  const l = lab(t), b = l.tree('feat/b'), sent: string[] = []
  let broken = true, now = Date.now()
  const at = (cwd: string, id: string) => whereabouts(cwd, { PI_SESSION_ID: id, PI_SESSION_FILE: `/s/x_${id}.jsonl` })
  const watch = new BuildWatch(l.agentDir, { title: async c => 'Chat ' + c.id, place: async c => ({ sessionFile: c.file, workspaceId: 'repo:app' }), busy: async () => new Set(),
    owners: async groups => new Map(groups.filter(g => g.key !== 'issue abc-non').map(g => [g.key, { file: `/s/x_${g.key.includes('branch') ? 'chat-bbb' : 'chat-aaa'}.jsonl`, name: null }])),
    send: async (chat, text) => { if (broken) throw Error('gone'); sent.push(chat.id + text) } })
  const look = async () => { now += 20_000; await watch.look(now); await watch.refresh() }
  await look(); assert.deepEqual([watch.ready, watch.last], [[], []], 'a project without builds is not looked at')
  l.commit(l.main, 'Build 41: before', { 'v.gradle': '41' })
  finish(l.agentDir, start(l.agentDir, at(l.main, 'chat-old'), process.pid).id, true)
  await look()
  assert.deepEqual([watch.items, watch.ready, watch.making], [[], [], []])
  assert.deepEqual(watch.last.map(x => [x.project, x.number, x.title]), [['app', 41, 'Chat chat-old']])

  l.commit(l.main, 'A (abc-aaa)', { 'a2.kt': '1', ...plan('do-a', DONE, 'Do A') }); l.commit(l.main, 'Nobody (abc-non)', { 'n.kt': '1' })
  l.commit(b, 'B', { 'b.kt': '1', ...plan('do-b', '- [ ] 1.2 y\n') })
  await look()
  assert.deepEqual(watch.ready.map(r => [r.title, r.chat.id, r.commits]), [['Do A', 'chat-aaa', 0]])
  assert.deepEqual(watch.making.map(r => [r.title, r.chat?.id, r.left]), [['Nobody', undefined, 0], ['B', 'chat-bbb', 1]])
  assert.equal(readLine(l.agentDir).ready, undefined, 'finding writes nothing')

  const [{ id }] = watch.ready
  await assert.rejects(watch.send([id]), /gone/); assert.deepEqual(readLine(l.agentDir).ready, []); assert.deepEqual(readLine(l.agentDir).builds, [])
  await look(); assert.equal(watch.ready.length, 1)
  broken = false; await watch.send([id]); await watch.refresh()
  assert.match(sent[0], /^chat-aaa[\s\S]*"Do A"/)
  assert.deepEqual([watch.ready.length, watch.items.length, watch.items[0].title], [0, 1, 'Do A'])
  // Everything on main goes along, so nothing of it is in no build.
  await look(); assert.deepEqual(watch.making.map(m => m.title), ['B'])
  finish(l.agentDir, start(l.agentDir, at(l.main, 'chat-aaa'), process.pid).id, true)
  await look(); assert.deepEqual([watch.items, watch.ready, readLine(l.agentDir).ready], [[], [], []])

  // What a chat says itself takes the place of what was found.
  l.commit(l.main, 'A again (abc-aaa)', { 'a2.kt': '2', ...plan('do-a', DONE + '\n') })
  markReady(l.agentDir, at(l.main, 'chat-aaa')); await look()
  assert.deepEqual(watch.ready.map(r => r.title), ['Chat chat-aaa'])
  enter(l.agentDir, at(l.main, 'chat-aaa')); await look(); assert.deepEqual(watch.ready, [])
  changeLine(l.agentDir, line => { line.builds = [] }); await look(); assert.equal(await watch.look(now + 1), false, 'not at every tick')
})
