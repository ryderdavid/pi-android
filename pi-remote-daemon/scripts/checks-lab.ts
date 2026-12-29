// A throwaway daemon whose chats wait with a checklist, for answering them from Changes (openspec answer-checks-in-changes).
//   PI_SIGN_OFF=<package> node scripts/checks-lab.ts [port]     prints {endpoint, token}; the port after it tells what the chats hold
// `near` has its checklist 100 messages back, `far` 400, `three` has three items and a change of its own. pi-sign-off is the real one,
// the model is scripted. Pair with repo:other through `adb reverse` of both ports, then run ChecksLiveTest. Ctrl-C ends it.
import { appendFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { createServer } from 'node:http'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { recordRelease } from '../src/release-history.ts'
import { studio } from '../test/studio-harness.ts'

const ends: (() => unknown)[] = [], port = Number(process.argv[2] ?? 4199)
const s = await studio({ after: f => ends.push(f) }, { config: { port } })
const settings = join(s.agentDir, 'settings.json'), repo = join(s.code, 'demo')
const signOff = process.env.PI_SIGN_OFF ?? join(homedir(), 'Code/pi-studio-extensions/packages/pi-sign-off')
writeFileSync(settings, JSON.stringify({ ...JSON.parse(readFileSync(settings, 'utf8')), extensions: [join(signOff, 'extensions/index.ts')] }))
// The chat answers as a real one does: with the package's tool.
s.scripts(request => {
  const last = JSON.stringify(request.messages.at(-1)), sent = /\\"works\\":(\[.*?\]),\\"problems\\":(\[.*?\]),\\"waiting\\"/.exec(last)
  return sent ? { tool: { name: 'sign_off', args: { action: 'answer', works: JSON.parse(sent[1].replaceAll('\\"', '"')), problems: JSON.parse(sent[2].replaceAll('\\"', '"')) } } } : null
})
const files: Record<string, string> = {}
// Without a repository the app calls the records incomplete.
execFileSync('git', ['-C', repo, 'init', '-q', '-b', 'main']); execFileSync('git', ['-C', repo, '-c', 'user.name=T', '-c', 'user.email=t@x', 'commit', '-q', '--allow-empty', '-m', 'first'])
for (const [name, title, items, after] of [['near', 'A list of colours', ['Colours are listed'], 100], ['far', 'A calmer theme', ['The theme is calm'], 400], ['three', 'Files in a chat', ['A file opens', 'A picture shows', 'Sending is quick'], 4]] as const) {
  mkdirSync(join(repo, 'openspec/changes', name), { recursive: true })
  writeFileSync(join(repo, 'openspec/changes', name, 'proposal.md'), `# ${title}\n`)
  const c = await s.open('repo:demo')
  await c.turn('Release ' + title); await c.call('session.name', { name: 'Chat about ' + name })
  const file = files[name] = ((await s.api('sessions')).json.sessions as any[]).find(x => x.sessionId === c.id).sessionFile
  c.ws.close()
  await fetch(`${s.base}/api/v1/sessions/${c.id}`, { method: 'DELETE', headers: { authorization: s.headers.authorization } })
  await delay(700)
  const lines = readFileSync(file, 'utf8').trim().split('\n').map(l => JSON.parse(l)), reply = lines.findLast(l => l.message?.role === 'assistant')
  let parent = lines.at(-1).id, n = 0
  const add = (e: object) => { const id = (0xa0000000 + ++n).toString(16); appendFileSync(file, JSON.stringify({ ...e, id, parentId: parent, timestamp: new Date().toISOString() }) + '\n'); parent = id }
  const say = (text: string) => add({ type: 'message', message: { ...reply.message, content: [{ type: 'text', text }], timestamp: Date.now() } })
  const list = items.map((label, i) => ({ id: 'item-' + (i + 1), label, try: 'Look at ' + label.toLowerCase() })), surface = 'signoff-lab-' + name
  add({ type: 'custom', customType: 'sign-off', data: { title: 'Build 9', status: 'open', surface, cards: 1, projects: [{ dir: repo, change: name }], items: list.map(i => ({ ...i, issues: [], state: 'waiting' })) } })
  say('It is on your phone.\n\n```a2ui\n' + JSON.stringify({ version: '1.0', createSurface: { surfaceId: surface, catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'SignOff', items: { '@path': '/items' }, closing: 'Then I push.', submit: { event: { name: 'signoff.submit', context: { release: 'Build 9' } } } }], dataModel: { items: list } } }) + '\n```')
  for (let i = 0; i < after / 2; i++) { add({ type: 'message', message: { role: 'user', content: [{ type: 'text', text: `Question ${i} about something else` }], timestamp: Date.now() } }); say(`Answer ${i}. ` + 'It has a few lines of text. '.repeat(6)) }
}
recordRelease(s.agentDir,{project:repo,id:'lab',target:'direct',at:Date.now(),label:'9',changes:Object.keys(files),
  commit:execFileSync('git',['-C',repo,'rev-parse','HEAD'],{encoding:'utf8'}).trim()})
createServer((req, res) => {
  const entries = readFileSync(files[(req.url ?? '/').slice(1)] ?? files.three, 'utf8').trim().split('\n').map(l => JSON.parse(l))
  res.end(JSON.stringify({ answers: entries.filter(e => e.customType === 'a2ui.action').map(e => e.details.context), check: entries.findLast(e => e.customType === 'sign-off').data }))
}).listen(port + 1, '127.0.0.1')
console.log(JSON.stringify({ endpoint: s.base, token: s.config.bearerToken }))
process.on('SIGINT', async () => { for (const end of ends.reverse()) await end(); process.exit() })
