// A throwaway daemon with builds in line, for seeing the Builds card in the app (openspec show-builds-in-line 1.8).
//   node scripts/builds-lab.ts [port]     prints {endpoint, token}; the port after it takes /chats, /merge, /empty, /out and /nothing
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
// Finished work of two more chats, in no build yet (openspec send-ready-builds).
for (const [branch, name] of [['files', 'Files for the assistant'], ['quotes', 'Quotes in the box']]) markReady(s.agentDir, whereabouts(worktree(branch), await chat(name)))
await s.api('library', { ops: [{ op: 'lab', kind: 'archive', id: ids['Standing portraits'] }] })

createServer((req, res) => {
  if (req.url === '/merge') git(second, 'merge', '-q', '--no-edit', 'follow-other-copy')
  if (req.url === '/empty') changeLine(s.agentDir, line => { line.builds = []; line.ready = [] })
  // A build went out, so the branches with work of their own are found (openspec find-finished-work); then all of it goes out.
  const out = () => changeLine(s.agentDir, line => { const { project, commit } = whereabouts(demo, {}); line.shipped[project] = { commit, branch: 'main', chat: null, at: Date.now() - 5 * 3600_000 } })
  if (req.url === '/out') out()
  if (req.url === '/nothing') { git(demo, 'merge', '-q', '--no-edit', 'follow-other-copy', 'assistant-crew', 'by-hand', 'files', 'quotes'); out() }
  res.end(JSON.stringify(ids))
}).listen(port + 1, '127.0.0.1')
console.log(JSON.stringify({ endpoint: s.base, token: s.config.bearerToken }))
process.on('SIGINT', async () => { for (const end of ends.reverse()) await end(); process.exit() })
