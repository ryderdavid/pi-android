// Roll out a daemon release next to the running one and retire old daemons
// (openspec migrate-sessions-on-daemon-rollout D6, D7).
//
//   node scripts/rollout.ts status
//   node scripts/rollout.ts deploy <commit-or-tag> [--older] [--dry-run] [--preview-args=/absolute/path/to/java.args]
//   node scripts/rollout.ts retire [--legacy] [--dry-run]
//
// deploy: builds the release (scripts/release.sh), starts it as the next com.pi.remote-daemon.rollN job
// linked to the running daemon, checks it on loopback, points the tailnet listener and the login link
// at it. Idle sessions then move onto it by themselves, and the daemons that become empty stop. Nothing is changed if
// the new daemon fails. The commit has to be the latest main; --older is for going back (openspec build-from-main).
// retire: stops old daemons from the old end of the chain once they and everything older hold nothing.
import {execFileSync} from 'node:child_process'
import {copyFileSync, existsSync, readFileSync, readdirSync, renameSync, rmSync, writeFileSync, mkdirSync} from 'node:fs'
import {join, resolve} from 'node:path'
import {homedir} from 'node:os'
import {loadConfig, configPath} from '../src/config.ts'
import {recordRelease} from '../src/release-history.ts'
import {needMain,whereabouts} from '../src/build-line.ts'
import {LOGIN_AGENT, daemonPid, listeningPorts, nextRoll, retirable, rollingPlist, type Daemon} from '../src/rollout.ts'

const args = process.argv.slice(2)
const dry = args.includes('--dry-run')
const [command, target] = args.filter(a => !a.startsWith('--'))
const configDir = resolve(configPath, '..')
// Overridable for the fixture test; the defaults are this Mac's.
const agents = process.env.PI_ROLLOUT_AGENTS ?? join(homedir(), 'Library/LaunchAgents')
const launchctl = process.env.PI_ROLLOUT_LAUNCHCTL ?? '/bin/launchctl'
const tailscale = process.env.PI_ROLLOUT_TAILSCALE ?? '/opt/homebrew/bin/tailscale'
// One signed app with Full Disk Access that starts this Mac's background jobs (~/Code/studio-launcher).
const launcherPath = process.env.PI_ROLLOUT_LAUNCHER ?? join(homedir(), 'Applications/Studio Launcher.app/Contents/MacOS/studio-launcher')
const uid = process.getuid!()
const here = resolve(import.meta.dirname, '..')
const sh = (cmd: string, argv: string[], opts: object = {}) => execFileSync(cmd, argv, {encoding: 'utf8', ...opts}).trim()
const step = (what: string, act: () => void) => { console.log((dry ? '[dry-run] ' : '') + what); if (!dry) act() }

function plistOf(label: string) {
  for (const f of [join(configDir, label.replace(LOGIN_AGENT + '.', '') + '.plist'), join(agents, label + '.plist')])
    if (existsSync(f)) return f
  return undefined
}

async function discover(): Promise<Daemon[]> {
  const config = loadConfig()
  const headers = {authorization: 'Bearer ' + config.bearerToken}
  const ps = sh('/bin/ps', ['-Ao', 'pid=,ppid=,command='], {maxBuffer: 64 * 1024 * 1024})
  const jobs = sh(launchctl, ['list']).split('\n').map(l => l.split('\t'))
    .filter(c => c[2] === LOGIN_AGENT || c[2]?.startsWith(LOGIN_AGENT + '.roll'))
    .map(c => ({pid: Number(c[0]), label: c[2]})).filter(j => j.pid > 0)
    .map(j => ({...j, pid: daemonPid(j.pid, ps)}))
  const out: Daemon[] = []
  for (const job of jobs) {
    let port = 0
    try {
      const l = sh('/usr/sbin/lsof', ['-nP', '-a', '-p', String(job.pid), '-iTCP@127.0.0.1', '-sTCP:LISTEN', '-Fn'])
      port = Number(/:(\d+)\n?/.exec(l.split('\n').find(x => x.startsWith('n')) ?? '')?.[1] ?? 0)
    } catch {}
    if (!port) continue
    const base = 'http://127.0.0.1:' + port
    const health = await fetch(base + '/api/v1/health', {headers}).then(r => r.json()).catch(() => null) as any
    const listing = await fetch(base + '/api/v1/sessions', {headers}).then(r => r.status).catch(() => 0)
    let connections = 0
    try {
      connections = sh('/usr/sbin/lsof', ['-nP', '-iTCP@127.0.0.1:' + port, '-sTCP:ESTABLISHED', '-t'])
        .split("\n").filter(p => p && Number(p) !== job.pid && Number(p) !== process.pid).length
    } catch {}
    out.push({label: job.label, pid: job.pid, port, sessions: health?.sessions ?? -1, handover: listing === 200, connections})
  }
  return out.sort((a, b) => a.port - b.port)
}

function print(daemons: Daemon[], current: number) {
  for (const d of daemons)
    console.log(`${d.port === current ? '*' : ' '} ${String(d.port).padEnd(5)} pid ${String(d.pid).padEnd(6)} ${d.label.padEnd(32)} sessions ${d.sessions}  connections ${d.connections}  ${d.handover ? 'handover' : 'legacy'}`)
}

async function deploy(ref: string) {
  if (!ref) throw Error('usage: rollout.ts deploy <commit-or-tag>')
  const config = loadConfig()
  const daemons = await discover()
  const running = daemons.find(d => d.port === config.port)
  if (!running) throw Error(`No daemon is listening on the configured port ${config.port}`)
  const node = process.env.PI_DAEMON_NODE ?? process.execPath
  const commit = sh('/usr/bin/git', ['-C', here, 'rev-parse', '--verify', ref + '^{commit}'])
  if (!args.includes('--older')) needMain(here, commit)
  const releases = process.env.PI_DAEMON_RELEASES ?? join(homedir(), '.local/share/pi-remote-daemon/releases')
  let release = join(releases, commit.slice(0, 12))
  if (existsSync(release)) console.log('Using the existing release ' + release)
  else step(`Build release ${commit.slice(0, 12)}`, () => {
    release = sh('/bin/bash', [join(here, 'scripts/release.sh'), commit], {env: {...process.env, PI_DAEMON_NODE: node}}).split('\n').pop()!
  })
  const labels = readdirSync(configDir).filter(f => /^roll\d+\.plist$/.test(f)).map(f => LOGIN_AGENT + '.' + f.replace('.plist', ''))
  // Any listener counts, not only daemons: another program on the port would fail the new job's start.
  const used = [...daemons.map(d => d.port), ...listeningPorts(sh('/usr/sbin/lsof', ['-nP', '-iTCP', '-sTCP:LISTEN', '-Fn']))]
  const {label, n, port} = nextRoll([...labels, ...daemons.map(d => d.label)], config.port, used)
  const template = plistOf(running.label) ?? join(agents, LOGIN_AGENT + '.plist')
  const env = JSON.parse(sh('/usr/bin/plutil', ['-extract', 'EnvironmentVariables', 'json', '-o', '-', template]))
  // Only an explicit local operator option can change the worker. Never inherit a development checkout.
  const preview = args.find(arg => arg.startsWith('--preview-args='))?.slice('--preview-args='.length)
  if (preview !== undefined) {
    if (!preview.startsWith('/') || !preview.endsWith('/card-preview/java.args') ||
        !readFileSync(preview, 'utf8').includes('"app.pi.ui.a2ui.CardPreviewKt"')) throw Error('Expected a prepared preview runtime')
    env.PI_CARD_PREVIEW_ARGS = preview
  }
  const plist = join(configDir, `roll${n}.plist`)
  const backup = join(configDir, `config.before${n}.json`)
  console.log(`Previous daemon: ${running.label} (pid ${running.pid}, port ${running.port}). New: ${label} on ${port}.`)
  const launcher = existsSync(launcherPath) ? launcherPath : undefined
  console.log(launcher ? 'It starts through Studio Launcher.' : `Studio Launcher was not found at ${launcherPath}. The daemon starts directly, so macOS may ask for its file access.`)
  step(`Write ${plist}`, () => writeFileSync(plist, rollingPlist({label, node, release, previousPid: running.pid,
    previousPort: running.port, logDir: configDir, n, env, launcher}), {mode: 0o600, flag: 'wx'}))
  step(`Back up the config to ${backup} and set port ${port}`, () => {
    copyFileSync(configPath, backup)
    const cfg = JSON.parse(readFileSync(configPath, 'utf8'))
    cfg.port = port
    writeFileSync(configPath + '.tmp', JSON.stringify(cfg, null, 2) + '\n', {mode: 0o600})
    renameSync(configPath + '.tmp', configPath)
  })
  const undo = () => {
    try { sh(launchctl, ['bootout', `gui/${uid}/${label}`]) } catch {}
    copyFileSync(backup, configPath)
    rmSync(plist, {force: true})
  }
  step(`Start ${label}`, () => sh(launchctl, ['bootstrap', `gui/${uid}`, plist]))
  if (!dry) {
    const headers = {authorization: 'Bearer ' + config.bearerToken}
    let ok = false
    for (let i = 0; i < 60 && !ok; i++) {
      await new Promise(r => setTimeout(r, 500))
      const h = await fetch(`http://127.0.0.1:${port}/api/v1/health`, {headers}).then(r => r.ok).catch(() => false)
      const l = h && await fetch(`http://127.0.0.1:${port}/api/v1/sessions`, {headers}).then(r => r.status === 200).catch(() => false)
      ok = !!l
    }
    if (!ok) { undo(); throw Error(`${label} did not pass its checks on port ${port}; the listener and config are unchanged`) }
    console.log(`${label} answers on loopback with the live-session listing.`)
  }
  step(`Point the tailnet listener 8455 at ${port}`, () => sh(tailscale, ['serve', '--bg', '--https=8455', `http://127.0.0.1:${port}`]))
  step(`Point the login link at ${release}`, () => sh('/bin/bash', [join(here, 'scripts/activate.sh'), release]))
  if (dry) return
  recordRelease(config.agentDir,{project:whereabouts(here).project,commit,at:Date.now(),target:'daemon',id:label,label:'roll'+n,chat:process.env.PI_SESSION_FILE})
  console.log('Idle sessions now move to the new daemon by themselves. Waiting for that, then the empty daemons stop.')
  // A session that is working stays where it is, and its daemon goes with the next rollout (openspec build-from-main D4).
  for (const end = Date.now() + 90_000; Date.now() < end; await new Promise(r => setTimeout(r, 3000)))
    if ((await discover()).every(d => d.port === port || d.sessions <= 0)) break
  await retire(false)
}

async function retire(legacy: boolean) {
  const config = loadConfig()
  const daemons = await discover()
  print(daemons, config.port)
  const going = retirable(daemons, config.port, legacy)
  const held = daemons.filter(d => d.port !== config.port && !going.includes(d) && d.label !== LOGIN_AGENT)
  if (!going.length) console.log('Nothing to retire yet.')
  for (const d of going) step(`Stop ${d.label} on ${d.port}`, () => {
    sh(launchctl, ['bootout', `gui/${uid}/${d.label}`])
    const p = plistOf(d.label)
    if (p && p.startsWith(configDir)) {
      mkdirSync(join(configDir, 'retired'), {recursive: true, mode: 0o700})
      renameSync(p, join(configDir, 'retired', p.split('/').pop()!))
    }
  })
  if (held.length) console.log(`Still running: ${held.map(d => `${d.label} (${d.sessions} chats)`).join(', ')}. What is empty then stops with the next rollout.`)
  const legacyHeld = held.filter(d => !d.handover)
  if (legacyHeld.length && !legacy) console.log(`${legacyHeld.length} older daemon(s) predate handover. Stop the empty ones with: rollout.ts retire --legacy`)
}

const main = async () => {
  if (command === 'status') print(await discover(), loadConfig().port)
  else if (command === 'deploy') await deploy(target)
  else if (command === 'retire') await retire(args.includes('--legacy'))
  else throw Error('usage: rollout.ts status | deploy <commit-or-tag> [--older] [--dry-run] | retire [--legacy] [--dry-run]')
}
main().catch(e => { console.error(String(e.message ?? e)); process.exit(1) })
