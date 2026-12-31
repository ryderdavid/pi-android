// rollout.ts end to end against daemon processes started from plists by a fake launchctl, in an
// isolated agent directory, config and port range. Nothing on this Mac's real launchd, Tailscale
// or ~/.config is touched (openspec migrate-sessions-on-daemon-rollout task 4.1).
import {test} from 'node:test'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {randomBytes, randomUUID} from 'node:crypto'
import {existsSync, readFileSync, readlinkSync} from 'node:fs'
import {mkdir, mkdtemp, realpath, rm, symlink, writeFile} from 'node:fs/promises'
import {createServer} from 'node:net'
import {tmpdir} from 'node:os'
import {join, resolve} from 'node:path'

const daemonDir = resolve(import.meta.dirname, '..')
const fixtures = join(import.meta.dirname, 'fixtures')

/** Three free consecutive loopback ports. */
async function freePorts(): Promise<number> {
  const free = (port: number) => new Promise<boolean>(ok => {
    const s = createServer().once('error', () => ok(false)).listen(port, '127.0.0.1', () => s.close(() => ok(true)))
  })
  for (let i = 0; i < 50; i++) {
    const port = 20000 + Math.floor(Math.random() * 20000)
    if (await free(port) && await free(port + 1) && await free(port + 2)) return port
  }
  throw Error('No free ports')
}

test('rollout.ts deploys next to a running daemon, moves its idle session over and retires it', {timeout: 180000}, async t => {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-rollout-')))
  const conf = join(root, 'conf'), agents = join(root, 'agents'), releases = join(root, 'releases')
  const agentDir = join(root, 'agent'), code = join(root, 'code')
  for (const dir of [conf, agents, releases, join(agentDir, 'sessions'), join(code, 'reader'), join(root, 'knowledge')]) await mkdir(dir, {recursive: true})
  const port = await freePorts()
  const token = randomBytes(32).toString('hex')
  const configFile = join(conf, 'config.json')
  await writeFile(configFile, JSON.stringify({port, codeRoot: code, agentDir, knowledgeRoot: join(root, 'knowledge'),
    bearerToken: token, watchedProjects: [], adoptIntervalMs: 200, handoverQuietMs: 300}), {mode: 0o600})
  const env = {...process.env, PI_DAEMON_CONFIG: configFile, PI_DAEMON_RELEASES: releases, PI_ROLLOUT_AGENTS: agents,
    PI_ROLLOUT_LAUNCHCTL: join(fixtures, 'fake-launchctl.sh'), PI_ROLLOUT_TAILSCALE: join(fixtures, 'fake-tailscale.sh'),
    PI_FAKE_LAUNCHD: join(root, 'launchd.json'), PI_FAKE_TAILSCALE_LOG: join(root, 'tailscale.log'), PI_DAEMON_NODE: process.execPath,
    PI_ROLLOUT_LAUNCHER: join(root, 'studio-launcher')}
  const launchd = () => existsSync(env.PI_FAKE_LAUNCHD) ? JSON.parse(readFileSync(env.PI_FAKE_LAUNCHD, 'utf8')) as Record<string, number> : {}
  t.after(async () => {
    for (const pid of Object.values(launchd())) for (const p of [pid, -pid]) try { process.kill(p, 'SIGKILL') } catch {}
    await rm(root, {recursive: true, force: true})
  })
  // The running daemon: an earlier rolling job, started from its plist like launchd would.
  const plutil = (file: string, json: object) => execFileSync('/usr/bin/plutil', ['-convert', 'xml1', '-o', file, '-'], {input: JSON.stringify(json)})
  plutil(join(conf, 'roll1.plist'), {Label: 'com.pi.remote-daemon.roll1', KeepAlive: true, WorkingDirectory: daemonDir,
    ProgramArguments: [process.execPath, join(daemonDir, 'src/main.ts')], EnvironmentVariables: {PI_DAEMON_CONFIG: configFile, HOME: process.env.HOME!},
    StandardOutPath: join(conf, 'roll1.out.log'), StandardErrorPath: join(conf, 'roll1.err.log')})
  execFileSync(env.PI_ROLLOUT_LAUNCHCTL, ['bootstrap', 'gui/0', join(conf, 'roll1.plist')], {env})
  const headers = {authorization: 'Bearer ' + token, 'content-type': 'application/json'}
  const health = (p: number) => fetch(`http://127.0.0.1:${p}/api/v1/health`, {headers}).then(r => r.json()).then((h: any) => h.sessions as number).catch(() => -1)
  for (let i = 0; i < 100 && await health(port) < 0; i++) await new Promise(r => setTimeout(r, 100))
  assert.equal(await health(port), 0)
  // An idle conversation open on it.
  const file = join(agentDir, 'sessions', randomUUID() + '.jsonl')
  const now = new Date().toISOString()
  await writeFile(file, JSON.stringify({type: 'session', version: 3, id: randomUUID(), timestamp: now, cwd: join(code, 'reader')}) + '\n')
  const opened = await (await fetch(`http://127.0.0.1:${port}/api/v1/sessions`, {method: 'POST', headers,
    body: JSON.stringify({workspaceId: 'repo:reader', sessionFile: file})})).json() as any
  assert.match(opened.sessionId, /^sess_/)
  // A release of this checkout, as release.sh would leave it.
  const commit = execFileSync('/usr/bin/git', ['-C', daemonDir, 'rev-parse', 'HEAD'], {encoding: 'utf8'}).trim()
  const release = join(releases, commit.slice(0, 12))
  await mkdir(release)
  await symlink(daemonDir, join(release, 'pi-remote-daemon'))
  await writeFile(join(release, 'RELEASE.json'), JSON.stringify({commit}))
  const rollout = (...args: string[]) => execFileSync(process.execPath, [join(daemonDir, 'scripts/rollout.ts'), ...args],
    {env, encoding: 'utf8', cwd: daemonDir})

  assert.match(rollout('deploy', 'HEAD', '--older', '--dry-run'), /Studio Launcher was not found/)
  // Stands in for the launcher: starts the command, stays its parent and passes SIGTERM on.
  await writeFile(env.PI_ROLLOUT_LAUNCHER, '#!/bin/bash\nshift 2\n"$@" &\nchild=$!\ntrap \'kill -TERM $child\' TERM\nwait $child\nwait $child\n', {mode: 0o755})
  assert.throws(() => rollout('deploy', 'HEAD', '--older', '--dry-run', '--preview-args=relative/card-preview/java.args'), /Expected a prepared preview runtime/)
  const dry = rollout('deploy', 'HEAD', '--older', '--dry-run')
  assert.match(dry, /starts through Studio Launcher/)
  assert.match(dry, /roll2 on \d+/)
  assert.equal(JSON.parse(readFileSync(configFile, 'utf8')).port, port, 'a dry run changes nothing')

  rollout('deploy', 'HEAD', '--older')
  const next = port + 1
  assert.equal(JSON.parse(readFileSync(configFile, 'utf8')).port, next)
  assert.equal(JSON.parse(readFileSync(join(conf, 'config.before2.json'), 'utf8')).port, port)
  assert.match(readFileSync(env.PI_FAKE_TAILSCALE_LOG, 'utf8'), new RegExp(`serve --bg --https=8455 http://127.0.0.1:${next}`))
  assert.equal(readlinkSync(join(root, 'current')), release)
  assert.ok(launchd()['com.pi.remote-daemon.roll2'])
  // The idle session moves onto the new daemon by itself.
  for (let i = 0; i < 150 && await health(next) < 1; i++) await new Promise(r => setTimeout(r, 100))
  assert.equal(await health(next), 1)
  assert.equal((await fetch(`http://127.0.0.1:${next}/api/v1/sessions/${opened.sessionId}/history`, {headers})).status, 200)
  // The empty old daemon has stopped without another command; the current one never does.
  const status = rollout('status')
  assert.match(status, new RegExp(`\\* ${next}`))
  assert.equal(launchd()['com.pi.remote-daemon.roll1'], undefined)
  assert.ok(existsSync(join(conf, 'retired', 'roll1.plist')))
  for (let i = 0; i < 50 && await health(port) >= 0; i++) await new Promise(r => setTimeout(r, 100))
  assert.equal(await health(port), -1, 'the old daemon stopped')
  assert.equal(await health(next), 1, 'the new daemon and its session are untouched')

  // Another rollout from a daemon behind the launcher: linked to the daemon, not to the launcher.
  const wrapper = launchd()['com.pi.remote-daemon.roll2']
  // deploy retires the previous job before returning. Observe its children while still alive.
  const children = execFileSync('/bin/ps', ['-Ao','pid=,ppid='], {encoding:'utf8'}).trim().split('\n')
    .map(line=>line.trim().split(/\s+/)).filter(([,parent])=>Number(parent)===wrapper).map(([pid])=>pid)
  rollout('deploy', 'HEAD', '--older')
  const third = next + 1
  const linked = JSON.parse(execFileSync('/usr/bin/plutil', ['-extract', 'ProgramArguments', 'json', '-o', '-', join(conf, 'roll3.plist')], {encoding: 'utf8'}))
  assert.deepEqual(linked.slice(0, 3), [env.PI_ROLLOUT_LAUNCHER, 'com.pi.remote-daemon.roll3', '--'])
  assert.notEqual(Number(linked.at(-2)), wrapper)
  assert.ok(children.includes(linked.at(-2)))
  for (let i = 0; i < 150 && await health(third) < 1; i++) await new Promise(r => setTimeout(r, 100))
  assert.equal(await health(third), 1)
  for (let i = 0; i < 50 && await health(next) >= 0; i++) await new Promise(r => setTimeout(r, 100))
  assert.equal(await health(next), -1, 'the daemon behind the launcher stopped too')
  assert.equal(await health(third), 1)
})
