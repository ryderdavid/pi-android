import { test, type TestContext } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { chmodSync, cpSync, existsSync, mkdirSync, mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { basename, join, resolve } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { Refused, changeLine, describe, enter, finish, forget, inOrder, leave, lineFile, markReady, needClean, needLanded, needMain, readLine, send, start, whereabouts, type Build } from '../src/build-line.ts'
import { BuildWatch, request, sendRequest, type BuildItem, type ReadyItem } from '../src/build-watch.ts'
import { studio } from './studio-harness.ts'

const top = resolve(import.meta.dirname, '../..')
const gitEnv = { ...process.env, GIT_AUTHOR_NAME: 'T', GIT_AUTHOR_EMAIL: 't@x', GIT_COMMITTER_NAME: 'T', GIT_COMMITTER_EMAIL: 't@x', GIT_CONFIG_GLOBAL: '/dev/null' }
const git = (cwd: string, ...args: string[]) => execFileSync('git', ['-C', cwd, ...args], { env: gitEnv, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim()

/** A project with one worktree per chat. [repo]: where it is, when a daemon already has it. */
function lab(t: TestContext, repo?: string) {
  const root = realpathSync(mkdtempSync(join(tmpdir(), 'pi-builds-'))), main = repo ?? join(root, 'app'), agentDir = join(root, 'agent')
  t.after(() => rmSync(root, { recursive: true, force: true }))
  mkdirSync(main, { recursive: true })
  if (!existsSync(join(main, '.git'))) git(main, 'init', '-q', '-b', 'main')
  const commit = (cwd: string, name: string) => { writeFileSync(join(cwd, name), name); git(cwd, 'add', name); git(cwd, 'commit', '-qm', name); return git(cwd, 'rev-parse', 'HEAD') }
  commit(main, 'first')
  /** A chat's worktree on its own branch, and the environment Pi gives its commands. */
  const chat = (branch: string, from = 'main', known = true) => {
    const cwd = join(root, branch)
    git(main, 'worktree', 'add', '-q', '-b', branch, cwd, from)
    commit(cwd, branch)
    const env = known ? { PI_SESSION_ID: 'chat-' + branch, PI_SESSION_FILE: `/s/2026_chat-${branch}.jsonl` } : {}
    return { cwd, env, at: () => whereabouts(cwd, env) }
  }
  return { root, main, agentDir, commit, chat }
}
const branches = (builds: Build[]) => inOrder(builds).map(b => b.branch)

test('a chat joins once, keeps its place and leaves; Terminal has no chat', t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b'), c = l.chat('c', 'main', false)
  assert.equal(enter(l.agentDir, a.at(), 10).place, 1)
  assert.equal(enter(l.agentDir, b.at(), 20).place, 2)
  l.commit(a.cwd, 'more')
  const again = enter(l.agentDir, a.at(), 30)
  assert.equal(again.place, 1); assert.equal(again.build.commit, git(a.cwd, 'rev-parse', 'HEAD'))
  assert.equal(enter(l.agentDir, c.at(), 40).build.chat, null)
  assert.equal(again.build.project, l.main, 'a worktree belongs to its main checkout')
  leave(l.agentDir, b.at())
  assert.deepEqual(branches(readLine(l.agentDir).builds), ['a', 'c'])
  leave(l.agentDir, null, again.build.id)
  assert.deepEqual(branches(readLine(l.agentDir).builds), ['c'])
  assert.throws(() => leave(l.agentDir, b.at()), Refused)
})

test('a release that lacks what is ahead or what went out is refused by name', t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b'), c = l.chat('c')
  const first = enter(l.agentDir, a.at(), 10).build
  assert.deepEqual(enter(l.agentDir, b.at(), 20).missing.map(m => m.branch), ['a'])
  const before = readFileSync(lineFile(l.agentDir), 'utf8')
  assert.throws(() => start(l.agentDir, b.at(), process.pid), (e: Error) => e instanceof Refused && e.message.includes('a (') && e.message.includes('leave ' + first.id))
  assert.equal(readFileSync(lineFile(l.agentDir), 'utf8'), before, 'a refusal changes nothing')

  // The first one may go, and what waits behind it doesn't hold it up.
  const running = start(l.agentDir, a.at(), process.pid, 30)
  assert.equal(running.id, first.id)
  assert.throws(() => start(l.agentDir, b.at(), process.pid), Refused)
  finish(l.agentDir, running.id, true, 40)
  assert.equal(readLine(l.agentDir).shipped[l.main].branch, 'a')
  // Gone out, and still missing.
  assert.throws(() => start(l.agentDir, b.at(), process.pid), /went out last/)
  assert.throws(() => start(l.agentDir, c.at(), process.pid), /went out last[\s\S]*forget/)
  assert.throws(() => enter(l.agentDir, a.at()), /gone out already/)

  // b takes in a, c takes in b: c goes out and b with it.
  git(b.cwd, 'merge', '-q', '--no-edit', 'a')
  git(c.cwd, 'merge', '-q', '--no-edit', 'b')
  assert.deepEqual(describe(l.agentDir, l.main).builds[0].missing, [], 'the branch is read again')
  finish(l.agentDir, start(l.agentDir, c.at(), process.pid, 50).id, true, 60)
  assert.deepEqual(readLine(l.agentDir).builds, [])
  assert.equal(readLine(l.agentDir).shipped[l.main].branch, 'c')
})

test('a build is exactly the latest main; what waits on main takes the rest along (openspec build-from-main)', t => {
  const l = lab(t), origin = join(l.root, 'origin.git')
  git(l.root, 'init', '-q', '--bare', '-b', 'main', origin)
  git(l.main, 'remote', 'add', 'origin', origin); git(l.main, 'push', '-q', '-u', 'origin', 'main')
  const a = l.chat('a'), b = l.chat('b')
  const tip = (cwd: string) => git(cwd, 'rev-parse', 'HEAD')
  assert.throws(() => needLanded(a.cwd, tip(a.cwd)), /not on main: 1 commit of it/)
  assert.throws(() => needMain(a.cwd, tip(a.cwd)), /has 1 commit that main lacks[\s\S]*Land it first/)
  git(a.cwd, 'push', '-q', 'origin', 'HEAD:main')
  needLanded(a.cwd, tip(a.cwd)); needMain(a.cwd, tip(a.cwd))
  enter(l.agentDir, a.at(), 10)

  // Another computer pushed: this one learns of it by asking.
  const other = join(l.root, 'other')
  git(l.root, 'clone', '-q', origin, other); l.commit(other, 'elsewhere'); git(other, 'push', '-q', 'origin', 'main')
  assert.throws(() => needMain(a.cwd, tip(a.cwd)), /lacks 1 commit of the latest main/)
  needLanded(a.cwd, tip(a.cwd))
  git(b.cwd, 'merge', '-q', '--no-edit', 'origin/main'); git(b.cwd, 'push', '-q', 'origin', 'HEAD:main')
  enter(l.agentDir, b.at(), 20)
  // a joined before b landed, and goes on with something else on its branch. Neither holds anybody up.
  l.commit(a.cwd, 'next thing')
  const line = describe(l.agentDir, l.main).builds
  assert.deepEqual(line.map(x => [x.branch, x.missing.length]), [['a', 0], ['b', 0]])
  assert.equal(line[0].commit, tip(b.cwd), 'it will be built from what main is now')
  needMain(b.cwd, tip(b.cwd))
  // The build has the work of both, so both are out.
  finish(l.agentDir, start(l.agentDir, b.at(), process.pid, 30).id, true, 40)
  assert.deepEqual(readLine(l.agentDir).builds, [])

  mkdirSync(join(b.cwd, '.beads')); writeFileSync(join(b.cwd, '.beads/log'), 'x'); git(b.cwd, 'add', '.beads'); needClean(b.cwd)
  writeFileSync(join(b.cwd, 'first'), 'changed'); assert.throws(() => needClean(b.cwd), /uncommitted changes in first\./)
  git(l.main, 'remote', 'set-url', 'origin', join(l.root, 'gone'))
  assert.throws(() => needMain(b.cwd, tip(b.cwd)), /could not be fetched/)
})

test('the last build stays known, with the work that is not on main (openspec keep-builds-card)', async t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b'), c = l.chat('c'), d = l.chat('d')
  const watch = new BuildWatch(l.agentDir, { title: async x => 'Chat ' + x.id, chatIn: async cwd => cwd === b.cwd ? { id: 'b', file: '/s/b.jsonl' } : null,
    place: async x => ({ sessionFile: x.file, workspaceId: 'repo:app' }), busy: async () => new Set(), send: async () => {} })
  await watch.refresh(); assert.equal(watch.projects.length, 0, 'nothing was built yet')
  git(l.main, 'merge', '-q', '--no-edit', 'a')
  finish(l.agentDir, start(l.agentDir, a.at(), process.pid).id, true, 50, '121')
  // A copy of a commit on main is on main, and a board is not work.
  l.commit(l.main, 'other'); git(l.main, 'cherry-pick', 'c')
  mkdirSync(join(a.cwd, '.beads')); writeFileSync(join(a.cwd, '.beads/log'), 'x')
  writeFileSync(join(b.cwd, 'open'), 'x')
  await watch.look([l.main]); assert.equal(await watch.refresh(), true)
  const seen = () => watch.projects.map(p => [p.project, p.last, p.unfinished.map(u => [u.branch, u.title, u.commits, u.files, u.chat?.workspaceId ?? null]).sort()])
  assert.deepEqual(seen(), [['app', { label: '121', at: 50 }, [['b', 'Chat b', 1, 1, 'repo:app'], ['d', null, 1, 0, null]]]])
  assert.equal(await watch.refresh(), false, 'nothing new is not sent again')
  // What is ready is listed there already.
  markReady(l.agentDir, d.at()); await watch.refresh()
  assert.deepEqual(watch.projects[0].unfinished.map(u => u.branch), ['b'])
})

test('failed and killed builds leave the line; a slow earlier one does not count as the last', async t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b', 'a')
  finish(l.agentDir, start(l.agentDir, a.at(), process.pid).id, false)
  assert.deepEqual(readLine(l.agentDir), { v: 1, builds: [], shipped: {} })

  const sleeper = spawn('sleep', ['60']); t.after(() => sleeper.kill())
  const one = start(l.agentDir, a.at(), sleeper.pid!, 10), two = start(l.agentDir, b.at(), process.pid, 20)
  finish(l.agentDir, two.id, true); finish(l.agentDir, one.id, true)
  assert.equal(readLine(l.agentDir).shipped[l.main].branch, 'b')
  assert.equal(forget(l.agentDir, l.main)?.branch, 'b')

  start(l.agentDir, a.at(), sleeper.pid!)
  const watch = new BuildWatch(l.agentDir, { title: async () => null, chatIn: async () => null, place: async c => ({ sessionFile: c.file, workspaceId: null }), busy: async () => new Set(), send: async () => {} })
  assert.equal(await watch.refresh(), true); assert.equal(watch.items[0].state, 'building')
  const gone = new Promise(done => sleeper.once('exit', done)); sleeper.kill('SIGKILL'); await gone
  assert.equal(await watch.refresh(), true); assert.deepEqual(watch.items, [])
  assert.deepEqual(describe(l.agentDir, l.main).builds, [])
  // Another process with that number is not the build.
  changeLine(l.agentDir, line => { line.builds[0].pid = process.pid })
  await watch.refresh(); assert.deepEqual(watch.items, [])
  enter(l.agentDir, b.at())
  assert.deepEqual(branches(readLine(l.agentDir).builds), ['b'])
})

test('a damaged record stops a release instead of letting it through', t => {
  const l = lab(t), a = l.chat('a')
  enter(l.agentDir, a.at()); writeFileSync(lineFile(l.agentDir), '{')
  assert.throws(() => start(l.agentDir, a.at(), process.pid), /cannot be read/)
  assert.equal(readFileSync(lineFile(l.agentDir), 'utf8'), '{')
})

test('the message names what is missing and is no yes to a release', () => {
  const item = { project: 'app', title: 'Its own name', branch: 'b', commit: 'bbbbbbbbbbbb', lacks: [{ id: 'b-1', title: 'Following another copy', branch: 'a', commit: 'aaaaaaaaaaaa', shipped: false }] }
  const text = request(item)
  assert.match(text, /"Following another copy" \(branch a, commit aaaaaaaa\), ahead of yours in line/)
  assert.match(text, /Your build of app \(branch b, commit bbbbbbbb\) lacks a build that goes out before it:/)
  assert.match(text, /not yet a yes to release/)
  assert.match(request({ ...item, lacks: [{ ...item.lacks[0], shipped: true }] }), /has gone out already/)
})

test('ready work is sent as one build, and is listed until that build went out', t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b'), c = l.chat('c')
  const listed = () => describe(l.agentDir, l.main).ready.map(r => r.branch)
  assert.throws(() => markReady(l.agentDir, l.chat('d', 'main', false).at()), /Only a chat/)
  const ra = markReady(l.agentDir, a.at()), rb = markReady(l.agentDir, b.at()), rc = markReady(l.agentDir, c.at())
  assert.equal(markReady(l.agentDir, a.at()).id, ra.id)
  assert.deepEqual(readLine(l.agentDir).builds, [], 'it holds nobody up')

  const { build } = send(l.agentDir, [ra.id, rb.id])
  assert.equal(build.chat?.id, 'chat-a'); assert.deepEqual(listed(), ['c'])
  for (const ids of [[ra.id], [rc.id, rb.id], ['r-00000000']]) assert.throws(() => send(l.agentDir, ids), Refused)
  // The build fails: both are ready again.
  finish(l.agentDir, start(l.agentDir, a.at(), process.pid).id, false)
  assert.deepEqual(listed(), ['a', 'b', 'c'])

  // The release branch has copies of their commits, and joining from it keeps the place.
  const again = send(l.agentDir, [ra.id, rb.id]).build
  git(a.cwd, 'switch', '-q', '-c', 'release/both', 'main'); git(a.cwd, 'commit', '-q', '--allow-empty', '-m', 'other'); git(a.cwd, 'cherry-pick', 'a', 'b')
  assert.equal(enter(l.agentDir, a.at()).build.id, again.id)
  finish(l.agentDir, start(l.agentDir, a.at(), process.pid).id, true)
  assert.deepEqual(listed(), ['c']); assert.deepEqual(readLine(l.agentDir).ready?.map(r => r.id), [rc.id])

  // What another release contains is out too, and a chat can take its work back.
  leave(l.agentDir, c.at()); assert.deepEqual(listed(), [])
  markReady(l.agentDir, c.at())
  git(b.cwd, 'switch', '-q', '-c', 'release/next', 'release/both'); git(b.cwd, 'merge', '-q', '--no-edit', 'c')
  finish(l.agentDir, start(l.agentDir, b.at(), process.pid).id, true)
  assert.deepEqual(readLine(l.agentDir).ready, [])
  assert.throws(() => markReady(l.agentDir, c.at()), /gone out already/)
})

test('a sent build is merging while its chat works; one that cannot be delivered is taken back', async t => {
  const l = lab(t), a = l.chat('a'), b = l.chat('b'), c = l.chat('c')
  const busy = new Set<string>(), sent: string[] = []
  let broken = true
  const watch = new BuildWatch(l.agentDir, { title: async x => 'Chat ' + x.id.slice(5), chatIn: async () => null, place: async x => ({ sessionFile: x.file, workspaceId: 'repo:app' }), busy: async () => busy,
    send: async (chat, text) => { if (broken) throw Error('gone'); sent.push(chat.id + ' ' + text) } })
  git(l.main, 'merge', '-q', '--no-edit', 'b')
  start(l.agentDir, c.at(), process.pid)
  const ids = [markReady(l.agentDir, a.at()).id, markReady(l.agentDir, b.at()).id]
  await watch.refresh()
  assert.deepEqual(watch.ready.map(r => [r.title, r.commits]), [['Chat a', 1], ['Chat b', 0]])
  await assert.rejects(watch.send(ids), /gone/)
  await watch.refresh(); assert.equal(watch.ready.length, 2); assert.equal(watch.items.length, 1)

  broken = false
  const taps = await Promise.allSettled([watch.send(ids), watch.send(ids)])
  assert.deepEqual(taps.map(x => x.status).sort(), ['fulfilled', 'rejected']); assert.equal(sent.length, 1)
  await watch.refresh()
  assert.deepEqual(watch.ready, []); assert.equal(watch.items[1].title, 'Chat a, Chat b')
  assert.equal(watch.items[1].merging, true, 'its chat has just been told')
  changeLine(l.agentDir, line => { line.builds[1].joinedAt -= 120_000 })
  await watch.refresh(); assert.equal(watch.items[1].merging, false)
  busy.add('chat-a'); await watch.refresh(); assert.equal(watch.items[1].merging, true)
  git(a.cwd, 'merge', '-q', '--no-edit', 'c')
  await watch.refresh(); assert.deepEqual([watch.items[1].merging, watch.items[1].lacks.length], [false, 0])
  assert.match(sent[0], /^chat-a [\s\S]*"Chat a" \(branch a, commit \w{8}\), 1 commit not on main yet\n- "Chat b" .*on main\n[\s\S]*not a yes to install/)
  assert.match(sendRequest('app', [{ title: 'One', branch: 'x', commit: 'cccccccccc', commits: 2 }]), /for this work:[\s\S]*2 commits not on main/)
})

// The real script and command, with stand-ins for what needs Android or the owner's key.
test('the release script builds the latest main only, holds its place and tells how it ended', { timeout: 60000 }, async t => {
  const l = lab(t), home = join(l.root, 'home'), sdk = join(l.root, 'sdk'), log = join(l.root, 'gradle.log'), hold = join(l.root, 'hold')
  const put = (file: string, text: string) => { mkdirSync(join(file, '..'), { recursive: true }); writeFileSync(file, text); chmodSync(file, 0o755) }
  for (const f of ['tools/build-studio-release.sh', 'tools/build-line.mjs', 'pi-remote-daemon/src/build-line.ts', 'pi-remote-daemon/src/lock.ts', 'pi-remote-daemon/src/release-history.ts', 'pi-remote-daemon/package.json']) cpSync(join(top, f), join(l.main, f))
  put(join(l.main, 'tools/ci-status.sh'), '')
  // Builds the smallest APK the script accepts, waits while told to, or fails.
  put(join(l.main, 'gradlew'), `#!/bin/bash
echo ran >> '${log}'
while [[ -e '${hold}' ]]; do sleep 0.05; done
[[ -z "\${LAB_FAIL:-}" ]] || exit 1
d=$(mktemp -d); mkdir -p app/build/outputs/apk/release $d/assets/runtime $d/assets/runtime-payloads $d/lib/arm64-v8a
touch $d/assets/runtime/{pi-engine,ubuntu-base,node}.tgz $d/lib/arm64-v8a/libstudio-pty.so $d/assets/runtime-revision.txt $d/assets/runtime-payloads/{1..22}.digest
(cd $d && zip -qr a.zip assets lib) && mv $d/a.zip app/build/outputs/apk/release/app-release.apk
`)
  put(join(l.main, 'app/src/main/assets/runtime-revision.txt'), 'x')
  put(join(sdk, 'build-tools/37.0.0/apksigner'), `#!/bin/bash\necho "Signer #1 certificate SHA-256 digest: $(openssl x509 -in "$HOME/.config/pi-studio-signing/cert.pem" -outform DER | shasum -a 256 | cut -d' ' -f1)"\n`)
  put(join(sdk, 'build-tools/37.0.0/aapt'), `#!/bin/bash\necho "package: name='pi.mac' versionCode='121' versionName='x'"; echo "targetSdkVersion:'36'"\n`)
  const signing = join(home, '.config/pi-studio-signing')
  mkdirSync(signing, { recursive: true, mode: 0o700 }); chmodSync(signing, 0o700)
  execFileSync('openssl', ['req', '-newkey', 'rsa:2048', '-nodes', '-x509', '-sha256', '-days', '2', '-subj', '/CN=T', '-keyout', join(signing, 'key.pem'), '-out', join(signing, 'cert.pem')], { stdio: 'ignore' })
  chmodSync(join(signing, 'key.pem'), 0o600); chmodSync(join(signing, 'cert.pem'), 0o600)
  writeFileSync(join(l.main, '.gitignore'), 'app/build\n')
  git(l.main, 'add', '.'); git(l.main, 'commit', '-qm', 'tools')
  const a = l.chat('a'), b = l.chat('b')
  const plain: NodeJS.ProcessEnv = { ...process.env, HOME: home, ANDROID_HOME: sdk, PI_CODING_AGENT_DIR: l.agentDir }
  delete plain.PI_SESSION_ID; delete plain.PI_SESSION_FILE
  const release = (w: { cwd: string, env: object }, more: object = {}) => spawnSync('bash', ['tools/build-studio-release.sh'], { cwd: w.cwd, env: { ...plain, ...w.env, ...more }, encoding: 'utf8' })
  const tool = (w: { cwd: string, env: object }, ...args: string[]) => spawnSync(process.execPath, ['tools/build-line.mjs', ...args], { cwd: w.cwd, env: { ...plain, ...w.env }, encoding: 'utf8' })
  const runs = () => existsSync(log) ? readFileSync(log, 'utf8').split('\n').length - 1 : 0

  for (const command of ['ready', 'join']) { const r = tool(a, command); assert.equal(r.status, 3); assert.match(r.stderr, /not on main/) }
  assert.match(release(a).stderr, /that main lacks/)
  git(l.main, 'merge', '-q', '--no-edit', 'a')
  assert.match(tool(a, 'join').stdout, /number 1 in line for app/)
  git(b.cwd, 'merge', '-q', '--no-edit', 'main'); git(l.main, 'merge', '-q', '--ff-only', 'b')
  assert.doesNotMatch(tool(b, 'join').stdout, /lacks/)
  // a is on main and lacks b by now.
  const refused = release(a)
  assert.equal(refused.status, 3); assert.match(refused.stderr, /lacks 2 commits of the latest main/); assert.equal(runs(), 0, 'nothing was built')
  assert.match(tool(b, 'list').stdout, /1\. b-\w+ a \(\w+\) waiting\n2\. b-\w+ b \(\w+\) waiting\n/)
  git(a.cwd, 'merge', '-q', '--ff-only', 'main')

  // A failure ends the place.
  assert.notEqual(release(a, { LAB_FAIL: '1' }).status, 0)
  assert.deepEqual(branches(readLine(l.agentDir).builds), ['b']); assert.deepEqual(readLine(l.agentDir).shipped, {})
  assert.equal(tool(b, 'leave').status, 0)

  // While it runs it is seen, with the chat it came from; killed, it is gone.
  writeFileSync(hold, '')
  const env = { ...plain, ...a.env }
  const killed = spawn('bash', ['tools/build-studio-release.sh'], { cwd: a.cwd, env, stdio: 'ignore', detached: true })
  for (let i = 0; i < 200 && runs() < 2; i++) await delay(50)
  const [seen] = describe(l.agentDir, l.main).builds
  assert.equal(seen.state, 'running'); assert.equal(seen.chat?.id, 'chat-a')
  const over = new Promise(done => killed.once('exit', done)); process.kill(-killed.pid!, 'SIGKILL'); await over
  assert.deepEqual(describe(l.agentDir, l.main).builds, [])
  rmSync(hold)

  const good = release(a)
  assert.equal(good.status, 0, good.stderr)
  assert.equal(readLine(l.agentDir).shipped[l.main].branch, 'a'); assert.deepEqual(readLine(l.agentDir).builds, [])
  assert.equal(readLine(l.agentDir).shipped[l.main].label, '121')
  // Checking an APK is not a release.
  assert.equal(spawnSync('bash', ['tools/build-studio-release.sh', '--verify'], { cwd: a.cwd, env, encoding: 'utf8' }).status, 0)
  assert.deepEqual(readLine(l.agentDir).builds, [])
})

test('the phone is sent the line, and a tap reaches the chat', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const l = lab(t, join(s.code, 'demo')), agentDir = s.agentDir
  const first = await s.open('repo:demo'), second = await s.open('repo:demo')
  await first.turn('Following another copy'); await second.turn('Assistant crew')
  const live = (await s.api('sessions')).json.sessions as any[]
  const envOf = (id: string) => { const file = live.find(x => x.sessionId === id).sessionFile as string; return { PI_SESSION_ID: /_([\w-]+)\.jsonl$/.exec(file)![1], PI_SESSION_FILE: file } }
  const a = l.chat('a'), b = l.chat('b'), c = l.chat('c', 'main', false)

  let builds: BuildItem[] | undefined, ready: ReadyItem[] = []
  const socket = new WebSocket(s.base.replace('http:', 'ws:') + '/ws/v1/attention', { headers: s.headers } as any)
  t.after(() => socket.close())
  socket.addEventListener('message', m => { ({ builds, ready } = JSON.parse(String(m.data))) })
  const until = async (ok: (b: BuildItem[]) => boolean) => {
    for (let i = 0; i < 400; i++) { if (builds && ok(builds)) return builds; await delay(50) }
    throw Error('Timed out with ' + JSON.stringify(builds))
  }
  await until(b => b.length === 0)

  const one = start(agentDir, whereabouts(a.cwd, envOf(first.id)), process.pid)
  const two = enter(agentDir, whereabouts(b.cwd, envOf(second.id))).build
  const three = enter(agentDir, c.at()).build
  const line = await until(b => b.length === 3)
  assert.deepEqual(line.map(b => [b.id, b.state, b.title, b.branch]), [[one.id, 'building', 'Following another copy', 'a'], [two.id, 'ready', 'Assistant crew', 'b'], [three.id, 'ready', null, 'c']])
  assert.equal(line[0].project, 'demo'); assert.equal(line[0].chat?.workspaceId, 'repo:demo'); assert.ok(line[0].startedAt)
  assert.deepEqual(line[1].lacks.map(x => x.title), ['Following another copy'])
  assert.equal(line[2].chat, null); assert.equal(line[2].lacks.length, 2)

  // Nobody to ask, nothing to ask, no such build.
  for (const id of [three.id, one.id, 'b-00000000']) assert.equal((await s.api(`builds/${id}/ask`, {})).status, 404)
  // Two taps are one message.
  const taps = await Promise.all([s.api(`builds/${two.id}/ask`, {}), s.api(`builds/${two.id}/ask`, {})])
  assert.deepEqual(taps.map(x => x.status), [200, 200])
  await until(b => b[1].asked)
  assert.equal((await s.api(`builds/${two.id}/ask`, {})).status, 200)
  const told = async (id: string) => JSON.stringify((await s.api(`sessions/${id}/history`)).json.history).split('Your build of demo (branch b').length - 1
  /** The message and the turn it begins come a moment after the answer to the tap. */
  const hears = async (id: string, times: number) => {
    for (let i = 0; i < 100 && await told(id) < times; i++) await delay(50)
    await delay(500)
    assert.equal(await told(id), times)
  }
  await hears(second.id, 1); assert.equal(await told(first.id), 0)

  // It added it: the warning goes. The first one goes out and the last still lacks it.
  git(b.cwd, 'merge', '-q', '--no-edit', 'a')
  await until(b => !b[1].lacks.length && !b[1].asked)
  finish(agentDir, one.id, true)
  const rest = await until(b => b.length === 2)
  assert.deepEqual(rest[0].lacks, []); assert.deepEqual(rest[1].lacks.map(x => [x.branch, x.shipped]), [['a', true], ['b', false]])

  // A chat whose process has ended is opened for the message.
  const later = l.commit(a.cwd, 'later')
  changeLine(agentDir, line => { line.shipped[l.main].commit = later })
  await until(b => b[0].lacks.length === 1)
  assert.equal((await fetch(s.base + '/api/v1/sessions/' + second.id, { method: 'DELETE', headers: { authorization: s.headers.authorization } })).ok, true)
  assert.equal((await s.api(`builds/${two.id}/ask`, {})).status, 200)
  const reopened = ((await s.api('sessions')).json.sessions as any[]).find(x => x.sessionFile === two.chat!.file)
  assert.notEqual(reopened.sessionId, second.id)
  await hears(reopened.sessionId, 2)

  leave(agentDir, null, two.id); leave(agentDir, null, three.id)
  await until(b => b.length === 0)

  // Ready work, sent from the phone (openspec send-ready-builds).
  const mine = markReady(agentDir, whereabouts(b.cwd, envOf(first.id)))
  await until(() => ready.length === 1)
  assert.deepEqual([ready[0].title, ready[0].project, ready[0].chat?.workspaceId], ['Following another copy', 'demo', 'repo:demo']); assert.ok(ready[0].commits > 0)
  assert.equal((await s.api('builds/send', { ready: ['r-00000000'] })).status, 409)
  assert.equal((await s.api('builds/send', { ready: [mine.id] })).status, 200)
  await until(x => x.length === 1 && x[0].chat?.id === mine.chat.id && !ready.length)
  const got = async () => JSON.stringify((await s.api(`sessions/${first.id}/history`)).json.history).includes('It is not a yes to install')
  for (let i = 0; i < 100 && !await got(); i++) await delay(50)
  assert.ok(await got())
})
