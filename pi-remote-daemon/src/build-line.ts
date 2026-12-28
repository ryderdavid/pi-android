// The builds of each project in line (openspec show-builds-in-line): what is being built, what waits behind it, and
// what went out last. Chats and the release script change it through tools/build-line.mjs; the daemon reads it.
//
// Only Node's own modules: the release script runs this in worktrees without node_modules (D3).
import { execFileSync, spawnSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { mkdirSync, readFileSync, realpathSync, renameSync, statSync, writeFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { basename, dirname, join } from 'node:path'
import { recordRelease } from './release-history.ts'
import { locked } from './lock.ts'

export type BuildChat = { id: string, file: string }
export type Build = {
  id: string
  /** The project's main checkout, also when the build is made in a worktree. */
  project: string
  branch: string | null
  /** Where the branch was when it joined; what is built, once it is running. */
  commit: string
  /** Null: started outside a chat. */
  chat: BuildChat | null
  state: 'waiting' | 'running'
  joinedAt: number
  startedAt?: number
  pid?: number
  /** When that process began, so that another one with the same number is not taken for it. */
  pidStart?: string
  /** What its chat was last asked to add, and for which commit (D10). */
  asked?: string
  /** The owner sent these ready entries as this one build (openspec send-ready-builds D4). */
  parts?: string[]
}
/** Finished work that is in no build yet. Not a build: an older script would take it for one that waits (D1). */
export type Ready = { id: string, project: string, branch: string | null, commit: string, chat: BuildChat, at: number, /** Of work that the Mac found (openspec find-finished-work). */ title?: string }
export type Shipped = { commit: string, branch: string | null, chat: BuildChat | null, at: number, /** Its build number, when the script gave one. */ label?: string }
export type Line = { v: 1, builds: Build[], shipped: Record<string, Shipped>, ready?: Ready[] }
export type Missing = { id: string | null, branch: string | null, commit: string, chat: BuildChat | null, shipped: boolean }

/** Something the caller has to know, not a fault. */
export class Refused extends Error {}

export const agentDirOf = (env: NodeJS.ProcessEnv = process.env) => env.PI_CODING_AGENT_DIR || join(homedir(), '.pi/agent')
export const lineFile = (agentDir: string) => join(agentDir, 'build-line.json')
export const lineStamp = (agentDir: string) => { try { const s = statSync(lineFile(agentDir)); return s.mtimeMs + ':' + s.ino } catch { return '' } }

export function readLine(agentDir: string): Line {
  let raw: string
  try { raw = readFileSync(lineFile(agentDir), 'utf8') } catch (error: any) {
    if (error.code === 'ENOENT') return { v: 1, builds: [], shipped: {} }
    throw error
  }
  try {
    const line = JSON.parse(raw)
    if (line?.v === 1 && Array.isArray(line.builds) && line.shipped && typeof line.shipped === 'object') return line
  } catch {}
  // Left as it is: without it nobody can say what a release must contain.
  throw Error(lineFile(agentDir) + ' cannot be read')
}
export function changeLine<T>(agentDir: string, work: (line: Line) => T): T {
  mkdirSync(agentDir, { recursive: true, mode: 0o700 })
  const file = lineFile(agentDir)
  return locked(file, () => {
    const line = readLine(agentDir), before = JSON.stringify(line), result = work(line)
    if (JSON.stringify(line) !== before) {
      writeFileSync(file + '.tmp', JSON.stringify(line, null, 1), { mode: 0o600 })
      renameSync(file + '.tmp', file)
    }
    return result
  })
}

/** First out on top: what is being built, then what waits, each in the order it came. */
export const inOrder = (builds: Build[]) => [...builds].sort((a, b) =>
  Number(b.state === 'running') - Number(a.state === 'running') || (a.startedAt ?? a.joinedAt) - (b.startedAt ?? b.joinedAt))

const quiet = { encoding: 'utf8' as const, stdio: ['ignore', 'pipe', 'ignore'] as ['ignore', 'pipe', 'ignore'] }
const git = (cwd: string, ...args: string[]) => execFileSync('git', ['-C', cwd, ...args], quiet).trim()
const tried = <T>(work: () => T): T | null => { try { return work() } catch { return null } }

/** Null when Git no longer has one of them, so nothing can be said. */
function contains(project: string, commit: string, earlier: string): boolean | null {
  if (commit === earlier) return true
  const code = spawnSync('git', ['-C', project, 'merge-base', '--is-ancestor', earlier, commit], { stdio: 'ignore' }).status
  return code === 0 ? true : code === 1 ? false : null
}

/** Where `main` can be, the pushed one first: the main checkout is often behind. */
export const MAIN_REFS = ['refs/remotes/origin/main', 'refs/remotes/origin/master', 'refs/heads/main', 'refs/heads/master']
const commitOf = (project: string, ref: string) => tried(() => git(project, 'rev-parse', '--verify', '--quiet', ref + '^{commit}'))
const mainTip = (project: string) => { for (const ref of MAIN_REFS) { const commit = commitOf(project, ref); if (commit) return commit } return null }
const onMain = (project: string, commit: string) => { const main = mainTip(project); return main && contains(project, main, commit) ? main : null }
const branchTip = (b: Build) => (b.branch && commitOf(b.project, 'refs/heads/' + b.branch)) || b.commit
/** What a build will have. Work on `main` is built from what `main` is then (openspec build-from-main D2); of other work
 *  the branch is read again, so that what was added after joining counts. */
const tipOf = (b: Build) => b.state === 'running' ? b.commit : onMain(b.project, b.commit) ?? branchTip(b)
/** What was asked to go out with it. */
const wantOf = (b: Build) => b.state === 'running' || onMain(b.project, b.commit) ? b.commit : branchTip(b)

export const PS_ENV = { PATH: '/bin:/usr/bin', LC_ALL: 'C', TZ: 'UTC' }
export const psArgs = (pid: number) => ['-o', 'lstart=', '-p', String(pid)]
const startOf = (pid: number) => tried(() => execFileSync('ps', psArgs(pid), { ...quiet, env: PS_ENV }).trim()) || null
const dead = (b: Build) => b.state === 'running' && startOf(b.pid!) !== b.pidStart

/** Which checkout, branch, commit and chat a command was run for. */
export function whereabouts(cwd: string, env: NodeJS.ProcessEnv = process.env) {
  const common = tried(() => git(cwd, 'rev-parse', '--path-format=absolute', '--git-common-dir'))
  const commit = tried(() => git(cwd, 'rev-parse', '--verify', 'HEAD^{commit}'))
  if (!common || !commit) throw new Refused(cwd + ' is not a Git checkout with a commit.')
  const { PI_SESSION_ID: id, PI_SESSION_FILE: file } = env
  return { project: realpathSync(dirname(common)), branch: git(cwd, 'branch', '--show-current') || null, commit, chat: id && file ? { id, file } : null }
}
type Where = ReturnType<typeof whereabouts>
const isMine = (w: Where) => (b: Build) => b.project === w.project && (w.chat ? b.chat?.id === w.chat.id : !b.chat && b.branch === w.branch)

const short = (commit: string) => commit.slice(0, 8)
export const nameOf = (m: { branch: string | null, commit: string }) => m.branch ? `${m.branch} (${short(m.commit)})` : short(m.commit)

/** What [commit] lacks of the builds [ahead] and of what went out last. */
function lacks(line: Line, project: string, commit: string, ahead: Build[]): Missing[] {
  const found: Missing[] = []
  const out = line.shipped[project]
  if (out && contains(project, commit, out.commit) === false) found.push({ id: null, branch: out.branch, commit: out.commit, chat: out.chat, shipped: true })
  for (const b of ahead) {
    const tip = wantOf(b)
    if (contains(project, commit, tip) === false) found.push({ id: b.id, branch: b.branch, commit: tip, chat: b.chat, shipped: false })
  }
  return found
}
/** The branch goes on, but `main` also gets the work of others. */
export const readyRef = (r: Ready) => r.branch && !/^(main|master)$/.test(r.branch) ? r.branch : null
const readyTip = (r: Ready) => readyRef(r) ? wantOf({ ...r, state: 'waiting', joinedAt: 0 }) : r.commit
/** What is listed: not while a build with it, or of its chat, is in line (D6). */
export const unsent = (ready: Ready[] | undefined, builds: Build[]) => (ready ?? []).filter(r =>
  !builds.some(b => b.project === r.project && (b.chat?.id === r.chat.id || b.parts?.includes(r.id))))
const drop = (line: Line, gone: (b: Build) => boolean) => { line.builds = line.builds.filter(b => !gone(b)) }

/** A chat's work is ready for the owner's yes. Joining again keeps the place. */
export function enter(agentDir: string, w: Where, now = Date.now()): { build: Build, place: number, missing: Missing[] } {
  return changeLine(agentDir, line => {
    drop(line, dead)
    const out = line.shipped[w.project]
    if (out && contains(w.project, out.commit, w.commit)) throw new Refused('This commit has gone out already, so there is nothing to put in line.')
    let build = line.builds.find(b => b.state === 'waiting' && isMine(w)(b))
    if (build) Object.assign(build, { branch: w.branch, commit: w.commit })
    else line.builds.push(build = { id: 'b-' + randomBytes(4).toString('hex'), project: w.project, branch: w.branch, commit: w.commit, chat: w.chat, state: 'waiting', joinedAt: now })
    const all = inOrder(line.builds.filter(b => b.project === w.project)), at = all.indexOf(build)
    return { build, place: at + 1, missing: lacks(line, w.project, w.commit, all.slice(0, at)) }
  })
}

/** A chat's work is finished and tested, and in no build yet. The owner decides when it goes out. */
export function markReady(agentDir: string, w: Where, now = Date.now()): Ready {
  const { project, branch, commit, chat } = w
  if (!chat) throw new Refused('Only a chat can say that its work is ready: the owner sends it back to that chat.')
  return changeLine(agentDir, line => {
    const out = line.shipped[project]
    if (out && contains(project, out.commit, commit)) throw new Refused('This commit has gone out already.')
    const known = line.ready?.find(r => r.project === project && r.chat.id === chat.id && r.branch === branch)
    if (known) return Object.assign(known, { commit, chat })
    const entry = { id: 'r-' + randomBytes(4).toString('hex'), project, branch, commit, chat, at: now }
    line.ready = [...line.ready ?? [], entry]
    return entry
  })
}

/** The owner sends ready work [ids] as one build to the end of the line. The first one's chat leads (D4). */
export function send(agentDir: string, ids: string[], now = Date.now(), found: Ready[] = []): { build: Build, entries: Ready[] } {
  return changeLine(agentDir, line => {
    drop(line, dead)
    // Work that the Mac found is written down when it is sent.
    const fresh = found.filter(f => ids.includes(f.id) && !line.ready?.some(r => r.id === f.id))
    if (fresh.length) line.ready = [...line.ready ?? [], ...fresh]
    const listed = unsent(line.ready, line.builds), entries = ids.map(id => listed.find(r => r.id === id))
    const [lead] = entries
    if (!lead || entries.some(r => r?.project !== lead.project)) throw new Refused('Not all of it is ready any more.')
    const build: Build = { id: 'b-' + randomBytes(4).toString('hex'), project: lead.project, branch: lead.branch, commit: lead.commit, chat: lead.chat, state: 'waiting', joinedAt: now, parts: ids }
    line.builds.push(build)
    return { build, entries: entries as Ready[] }
  })
}

/** Takes a waiting build out: the one named [id], or the caller's own. Without one, what the caller said was ready. */
export function leave(agentDir: string, w: Where | null, id?: string): Build | Ready {
  return changeLine(agentDir, line => {
    const waits = line.builds.some(b => b.state === 'waiting' && (id ? b.id === id : !!w && isMine(w)(b)))
    const entry = waits ? undefined : line.ready?.find(r => id ? r.id === id : !!w?.chat && r.project === w.project && r.chat.id === w.chat.id)
    if (entry) {
      line.ready = line.ready!.filter(r => r !== entry)
      return entry
    }
    const build = line.builds.find(b => b.state === 'waiting' && (id ? b.id === id : !!w && isMine(w)(b)))
    if (!build) throw new Refused(id ? `No waiting build ${id}.` : 'This chat has no waiting build here.')
    drop(line, b => b === build)
    return build
  })
}

/** A release begins in process [pid]. Refused when it lacks what went out or what is ahead of it. */
export function start(agentDir: string, w: Where, pid: number, now = Date.now()): Build {
  const pidStart = startOf(pid)
  if (!pidStart) throw new Refused(`Process ${pid} is not running.`)
  return changeLine(agentDir, line => {
    drop(line, dead)
    const all = inOrder(line.builds.filter(b => b.project === w.project)), own = all.findIndex(b => b.state === 'waiting' && isMine(w)(b))
    const missing = lacks(line, w.project, w.commit, own < 0 ? all : all.slice(0, own))
    if (missing.length) throw new Refused(refusal(w, missing))
    const known = all[own]
    const build: Build = { id: known?.id ?? 'b-' + randomBytes(4).toString('hex'), project: w.project, branch: w.branch, commit: w.commit, chat: w.chat,
      state: 'running', joinedAt: known?.joinedAt ?? now, startedAt: now, pid, pidStart, ...(known?.parts ? { parts: known.parts } : {}) }
    drop(line, b => b === known)
    line.builds.push(build)
    return build
  })
}

/** The release [id] ended. [ok]: it is signed and verified, so it counts as out (D6). */
export function finish(agentDir: string, id: string, ok: boolean, now = Date.now(), label?: string, digest?:string) {
  changeLine(agentDir, line => {
    const build = line.builds.find(b => b.id === id)
    if (!build) return
    recordRelease(agentDir,{id,project:build.project,commit:build.commit,at:now,label:label??build.commit.slice(0,8),
      target:'build',failed:!ok,parts:build.parts,chat:build.chat?.file,digest})
    drop(line, b => b === build)
    if (!ok) return
    const { project, commit, branch, chat } = build, out = line.shipped[project]
    // One that began earlier and took longer does not take the place of a later one that contains it.
    if (!out || !contains(project, out.commit, commit)) line.shipped[project] = { commit, branch, chat, at: now, ...(label ? { label } : {}) }
    const along = line.builds.filter(b => b.project === project && b.state === 'waiting' && contains(project, commit, wantOf(b)) === true)
    drop(line, b => along.includes(b))
    // Release branches are often cherry-picked, so what the build was sent with counts as well as what it contains (D6).
    const gone = [build, ...along]
    if (line.ready) line.ready = line.ready.filter(r => r.project !== project || !(gone.some(b => b.parts?.includes(r.id) || b.chat?.id === r.chat.id)
      || contains(project, commit, readyTip(r)) === true))
  })
}

/** For a commit that was rebased after its release: nothing new can contain it (D8). */
export const forget = (agentDir: string, project: string) => changeLine(agentDir, line => {
  const out = line.shipped[project]
  delete line.shipped[project]
  return out ?? null
})

export function refusal(w: { project: string, branch: string | null, commit: string }, missing: Missing[]) {
  const waiting = missing.find(m => !m.shipped)
  return [`Not built: ${nameOf(w)} of ${basename(w.project)} lacks`,
    ...missing.map(m => `  - ${nameOf(m)}, ${m.shipped ? 'which went out last' : `ahead of it in line as ${m.id}`}`),
    'Bring what is missing onto main if it is not there, take in the latest main, run the affected tests again and start the build again.',
    ...(waiting ? [`Only if the owner says that this one goes first: node tools/build-line.mjs leave ${waiting.id}`] : []),
    ...(missing.some(m => m.shipped) ? ['Only if that commit was rebased after its release: node tools/build-line.mjs forget'] : []),
  ].join('\n')
}

export function describe(agentDir: string, project: string) {
  const line = readLine(agentDir), all = inOrder(line.builds.filter(b => b.project === project && !dead(b)))
  const ready = unsent(line.ready, all).filter(r => r.project === project)
  return { shipped: line.shipped[project] ?? null, ready, builds: all.map((b, i) => ({ ...b, commit: tipOf(b), missing: lacks(line, project, tipOf(b), all.slice(0, i)) })) }
}

/** Asks the remote what `main` is now. Without one the `main` on this Mac counts. */
function latestMain(cwd: string) {
  if (tried(() => git(cwd, 'remote'))?.split('\n').includes('origin') && tried(() => git(cwd, 'fetch', '--quiet', 'origin')) === null)
    throw new Refused('The latest main could not be fetched from origin, so nobody can say what is missing. Try again when the connection is back.')
  const main = mainTip(cwd)
  if (!main) throw new Refused('This project has no main branch.')
  return main
}
const commits = (cwd: string, range: string) => { const n = Number(git(cwd, 'rev-list', '--count', range)); return `${n} commit${n === 1 ? '' : 's'}` }
const LAND = 'Land it first: the land tool, or take in the latest main, run the checks on that, and push main without force.'

/** Finished work is on `main` before it is listed or joins the line (openspec build-from-main D1). */
export function needLanded(cwd: string, commit: string) {
  const main = latestMain(cwd)
  if (contains(cwd, main, commit) !== true) throw new Refused(`${short(commit)} is not on main: ${commits(cwd, `${main}..${commit}`)} of it are missing there. ${LAND}`)
}
/** A build is made from exactly the latest `main`, so that nothing finished is left out. */
export function needMain(cwd: string, commit: string) {
  const main = latestMain(cwd)
  if (commit !== main) {
    if (contains(cwd, main, commit) !== true) throw new Refused(`Not built: ${short(commit)} has ${commits(cwd, `${main}..${commit}`)} that main lacks. ${LAND}`)
    throw new Refused(`Not built: ${short(commit)} lacks ${commits(cwd, `${commit}..${main}`)} of the latest main. Take them in (git merge --ff-only origin/main) and start again.`)
  }
}
/** What is built is what is committed. The board is written all the time and is in no build. */
export function needClean(cwd: string) {
  const changed = git(cwd, 'diff', '--name-only', 'HEAD', '--', ':(top)', ':(top,exclude).beads').split('\n').filter(Boolean)
  if (changed.length) throw new Refused(`Not built: uncommitted changes in ${changed.slice(0, 10).join(', ')}${changed.length > 10 ? ` and ${changed.length - 10} more` : ''}.`)
}
