// A throwaway Studio daemon for checking Idea mode on a test phone through `adb reverse`
// (openspec unify-chat-into-idea-mode 7.4, 9.3). Temporary agent directory, a Scratch folder with a
// persona, two projects, and a scripted model: no accounts, no network, nothing of the owner's.
//
//   node scripts/idea-lab.ts [port]        prints {endpoint, token}; Ctrl-C ends it and deletes everything
//
// The scripted model answers from the last user message: "move" → a move block for `reader`,
// "compare" → a comparison block, "update?" → the progress report as taught, and its Proceed names the step it starts (openspec progress-report-card), "archive" → a call to archive_chat (openspec archive-on-mac), "sleep" → a 40 s command (openspec reconnect-running-turn), anything else → one line. It reports whether the Idea prompt was sent.
import { randomBytes } from 'node:crypto'
import { createServer } from 'node:http'
import { mkdir, mkdtemp, realpath, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { Heartbeat } from '../src/heartbeat.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { baselinePrompt } from '../src/idea-prompt.mjs'

process.env.PI_OFFLINE = '1'
const port = Number(process.argv[2] ?? 4199)
const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-idea-lab-')))
const code = join(root, 'code'), agentDir = join(root, 'agent'), scratch = join(code, 'Notes', 'Scratch')
for (const d of [join(code, 'reader'), join(code, 'pi-android'), join(scratch, '.pi'), agentDir, join(root, 'knowledge')]) await mkdir(d, { recursive: true })

const fence = '```'
const report = /```a2ui\n.*progress\.proceed.*\n```/.exec(baselinePrompt())![0]
function answer(body: any) {
  const system = (body.messages ?? []).filter((m: any) => m.role === 'system' || m.role === 'developer').map((m: any) => JSON.stringify(m.content)).join('')
  const user = [...(body.messages ?? [])].reverse().find((m: any) => m.role === 'user')
  const text = JSON.stringify(user?.content ?? '').toLowerCase()
  const idea = system.includes('# Idea mode') ? 'Idea mode is on.' : 'Idea mode is off.'
  if (text.includes('progress.proceed')) return `Starting: ${/step[\\":]+([^\\"]+)/.exec(text)?.[1]}.`
  if (text.includes('update?')) return `Drafts are saved on the phone. One check is left.\n\n${report}`
  if (text.includes('move')) return `${idea} This is about the reader app, so it belongs in its project.\n\n${fence}pi-ui\n{"type":"move","project":"reader","reason":"We are planning changes to its search screen."}\n${fence}\n\nTap to continue there, or keep going here.`
  if (text.includes('compare')) return `${idea} FTS5 wins on setup.\n\n${fence}pi-ui\n{"type":"comparison","title":"Search index","columns":["FTS5","Tantivy"],"rows":[["Setup","Low","High"],["Ranking","2/3","3/3"],["Offline","yes","yes"]],"recommended":0}\n${fence}\n\nPick FTS5 unless ranking matters most.`
  return `${idea} Done.`
}
const model = createServer((req, res) => {
  let raw = ''
  req.on('data', c => raw += c)
  req.on('end', () => {
    const body = JSON.parse(raw || '{}')
    const content = answer(body)
    const last = body.messages?.at(-1)
    const asks = (word: string) => last?.role === 'user' && JSON.stringify(last.content).toLowerCase().includes(word)
    const call = asks('archive') ? { name: 'archive_chat', arguments: '{}' }
      : asks('sleep') ? { name: 'bash', arguments: JSON.stringify({ command: 'sleep 40; echo slept' }) } : undefined
    res.writeHead(200, { 'content-type': 'text/event-stream' })
    const send = (o: object) => res.write('data: ' + JSON.stringify({ id: 'x', object: 'chat.completion.chunk', created: 0, model: 'lab', ...o }) + '\n\n')
    if (call) {
      send({ choices: [{ index: 0, delta: { tool_calls: [{ index: 0, id: 'call_' + randomBytes(4).toString('hex'), type: 'function', function: call }] }, finish_reason: null }] })
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }] })
      return void res.end('data: [DONE]\n\n')
    }
    for (const piece of content.match(/[\s\S]{1,40}/g) ?? []) send({ choices: [{ index: 0, delta: { content: piece }, finish_reason: null }] })
    send({ choices: [{ index: 0, delta: {}, finish_reason: 'stop' }] })
    res.end('data: [DONE]\n\n')
  })
})
await new Promise<void>(done => model.listen(0, '127.0.0.1', done))
const modelPort = (model.address() as any).port
const lab = (id: string) => ({ id, name: id, reasoning: true, input: ['text'], contextWindow: 100000, maxTokens: 4096, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 } })
await writeFile(join(agentDir, 'models.json'), JSON.stringify({ providers: { lab: { baseUrl: `http://127.0.0.1:${modelPort}/v1`, api: 'openai-completions', apiKey: 'x', models: [lab('general'), lab('scratch-persona')] } } }))
await writeFile(join(agentDir, 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 'general', defaultThinkingLevel: 'medium' }))
await writeFile(join(agentDir, 'pi-studio-chat.json'), JSON.stringify({ folder: 'Notes/Scratch' }))
await writeFile(join(scratch, '.pi', 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 'scratch-persona', defaultThinkingLevel: 'high' }))
// A conversation that says "slow" takes six seconds to give way to a new session (FreshChatLiveTest).
await mkdir(join(agentDir, 'extensions'), { recursive: true })
await writeFile(join(agentDir, 'extensions', 'slow-new.ts'), `export default (pi: any) => pi.on('session_before_switch', async (event: any, ctx: any) => {
  if (event.reason === 'new' && JSON.stringify(ctx.sessionManager.getEntries()).includes('slow')) await new Promise(done => setTimeout(done, 6000))
})
`)
const config = schema.parse({ codeRoot: code, agentDir, knowledgeRoot: join(root, 'knowledge'), attachmentsRoot: join(root, 'attachments'), port, watchedProjects: [], adoptSessions: false, bearerToken: randomBytes(32).toString('hex') })
// One "For you" briefing, which opens in Scratch.
await new Heartbeat(config).publish('repo', 'lab-briefing', 'reader: search proposal changed', 'The offline search proposal gained two tasks.', join(code, 'reader'), 'What changed in the reader search proposal?')
const app = await buildServer(config)
await app.listen({ host: '127.0.0.1', port })
console.log(JSON.stringify({ endpoint: `http://127.0.0.1:${port}`, token: config.bearerToken, root }))
const end = async () => { await app.close(); model.close(); await rm(root, { recursive: true, force: true }); process.exit(0) }
for (const signal of ['SIGINT', 'SIGTERM'] as const) process.once(signal, () => void end())
