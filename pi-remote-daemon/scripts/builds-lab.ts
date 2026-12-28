// A throwaway daemon with builds in line, for seeing the Builds card in the app (openspec show-builds-in-line 1.8).
//   node scripts/builds-lab.ts [port]     prints {endpoint, token}; the port after it takes /chats, /merge, /empty and /out
// One build is running, an archived chat waits behind it without its work, and one was started outside a chat. Pair with
// workspace repo:other, through `adb reverse` of both ports, then run BuildsLiveTest. Nothing of the owner's is used. Ctrl-C ends it.
import { execFileSync } from 'node:child_process'
import { writeFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { join } from 'node:path'
import { changeLine, enter, markReady, start, whereabouts } from '../src/build-line.ts'
import { studio } from '../test/studio-harness.ts'

const ends: (() => unknown)[] = [], port = Number(process.argv[2] ?? 4199)
const s = await studio({ after: f => ends.push(f) }, { config: { port } })
const demo = join(s.code, 'demo')
const git = (cwd: string, ...args: string[]) => execFileSync('git', ['-C', cwd, '-c', 'user.name=T', '-c', 'user.email=t@x', ...args], { stdio: 'ignore' })
const commit = (cwd: string, name: string) => { writeFileSync(join(cwd, name), name); git(cwd, 'add', name); git(cwd, 'commit', '-qm', name) }
git(demo, 'init', '-q', '-b', 'main'); commit(demo, 'first')
const worktree = (branch: string) => { const cwd = join(demo, '..', '..', branch); git(demo, 'worktree', 'add', '-q', '-b', branch, cwd); commit(cwd, branch); return cwd }

const ids: Record<string, string> = {}
async function chat(name: string) {
  const c = await s.open('repo:demo')
  await c.turn('Work on ' + name); await c.call('session.name', { name })
  const file = ((await s.api('sessions')).json.sessions as any[]).find(x => x.sessionId === c.id).sessionFile as string
  const id = ids[name] = /_([\w-]+)\.jsonl$/.exec(file)![1]
  c.ws.close()
  return { PI_SESSION_ID: id, PI_SESSION_FILE: file }
}
const first = worktree('follow-other-copy'), second = worktree('assistant-crew'), third = worktree('by-hand')
start(s.agentDir, whereabouts(first, await chat('Following another copy')), process.pid, Date.now() - 4 * 60_000)
enter(s.agentDir, whereabouts(second, await chat('Standing portraits')))
enter(s.agentDir, whereabouts(third, {}))
// Both selected changes are on main, as required by the current release safeguards.
const staged = ['files','quotes'].map(branch=>worktree(branch))
for(const branch of ['files','quotes'])git(demo,'merge','-q','--no-edit',branch)
for (const [i, name] of ['Files for the assistant', 'Quotes in the box'].entries()) markReady(s.agentDir, whereabouts(staged[i], await chat(name)))
await s.api('library', { ops: [{ op: 'lab', kind: 'archive', id: ids['Standing portraits'] }] })

createServer((req, res) => {
  if (req.url === '/merge') git(second, 'merge', '-q', '--no-edit', 'follow-other-copy')
  if (req.url === '/empty') changeLine(s.agentDir, line => { line.builds = []; line.ready = [] })
  // The last build has only the first commit: the work of `files`, on main by now, is found (openspec find-finished-work).
  if (req.url === '/out') {
    const { project } = whereabouts(demo, {})
    const commit=execFileSync('git',['-C',demo,'rev-list','--max-parents=0','HEAD'],{encoding:'utf8'}).trim()
    changeLine(s.agentDir, line => { line.shipped[project] = { commit, branch: 'main', chat: null, at: Date.now() - 5 * 3600_000, label: '41' } })
    git(demo, 'merge', '-q', '--no-edit', 'files')
  }
  res.end(JSON.stringify(ids))
}).listen(port + 1, '127.0.0.1')
console.log(JSON.stringify({ endpoint: s.base, token: s.config.bearerToken }))
process.on('SIGINT', async () => { for (const end of ends.reverse()) await end(); process.exit() })
