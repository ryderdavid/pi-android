// A daemon on loopback with a scripted OpenAI-compatible model, for tests that drive real SDK hosts.
// No account files, no network: the agent directory, Scratch folder and projects are temporary.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { createServer } from 'node:http'
import { mkdir, mkdtemp, readFile, realpath, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { WebSocket } from 'ws'
import { schema } from '../src/config.ts'
import { PreviousSessions } from '../src/previous-sessions.ts'
import { buildServer } from '../src/server.ts'

// A key from the caller's shell would make real models available, and a test could then ask one (pia-mb1).
for (const name of Object.keys(process.env)) if (/_API_KEY$|_TOKEN$/.test(name)) delete process.env[name]

process.env.PI_OFFLINE = '1'

const model = (id: string, reasoning: boolean) => ({ id, name: id, reasoning, input: ['text'], contextWindow: 100000, maxTokens: 4096, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 } })

export type Frame = { t?: string, id?: string, name?: string, ok?: boolean, data?: any, error?: any }

// The owner's own keys stay out: with one in the environment, Pi offers its real, paid models to a test.
for (const name of Object.keys(process.env)) if (/_(API_KEY|TOKEN)$/.test(name)) delete process.env[name]

// Tests started from a chat get the running daemon's own renderer of cards, which would draw instead of the stand-in.
delete process.env.PI_CARD_PREVIEW_ARGS

export async function studio(t: { after: (fn: () => unknown) => void }, { persona = 'persona' as string | null, classifier = false, assistant = undefined as { times: any, extension: string, screen?: string } | undefined, quick = false, config: more = {} as object } = {}) {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-idea-')))
  const code = join(root, 'code'), agentDir = join(root, 'agent'), knowledgeRoot = join(root, 'knowledge')
  const scratch = join(code, 'Notes', 'Scratch')
  for (const d of [join(code, 'demo'), join(code, 'other'), scratch, agentDir, knowledgeRoot]) await mkdir(d, { recursive: true })
  // The scripted model: records every request, answers "done", optionally slowly.
  const requests: any[] = []
  let slowMs = 0
  let reply: string | null = null
  let failing = false
  // A scripted answer to one request: a tool call, or text. Null leaves the usual "done".
  let script: ((request: any) => { tool?: { name: string, args: object }, /** Several calls in one message. */ tools?: { name: string, args: object }[], text?: string, slowMs?: number } | null) | null = null
  // The scripted decision model (classifier: true): a message answers with the label it starts with, else plain.
  const decisions: any[] = []
  let decisionMs = 0
  const server = createServer((req, res) => {
    let body = ''
    req.on('data', c => body += c)
    req.on('end', async () => {
      if (req.url?.endsWith('/systemone')) {
        const { state } = JSON.parse(body)
        decisions.push(state)
        if (decisionMs) await delay(decisionMs)
        const choice = /^(full|coding|plain)\b/.exec(state.message)?.[1]
        if (!choice) { res.writeHead(400); res.end('{}'); return }
        res.writeHead(200, { 'content-type': 'application/json' })
        res.end(JSON.stringify({ answers: { mode: { type: 'choice', choice, probabilities: { [choice]: 0.9 }, confidence: 0.9 } } }))
        return
      }
      requests.push(JSON.parse(body || '{}'))
      if (failing) { res.writeHead(400, { 'content-type': 'application/json' }); res.end('{"error":{"message":"no such model"}}'); return }
      res.writeHead(200, { 'content-type': 'text/event-stream' })
      const send = (o: object) => res.write('data: ' + JSON.stringify({ id: 'x', object: 'chat.completion.chunk', created: 0, model: 's', ...o }) + '\n\n')
      const scripted = script?.(requests.at(-1))
      if (scripted) {
        if (scripted.text) send({ choices: [{ index: 0, delta: { content: scripted.text }, finish_reason: null }] })
        if (scripted.slowMs) await delay(scripted.slowMs)
        const tools = scripted.tools ?? (scripted.tool ? [scripted.tool] : [])
        if (tools.length) send({ choices: [{ index: 0, delta: { tool_calls: tools.map((tool: any, index: number) => ({ index, id: 'call-' + requests.length + (index ? '-' + index : ''), type: 'function',
          function: { name: tool.name, arguments: JSON.stringify(tool.args) } })) }, finish_reason: null }] })
        send({ choices: [{ index: 0, delta: {}, finish_reason: tools.length ? 'tool_calls' : 'stop' }], usage: { prompt_tokens: 10, completion_tokens: 5, total_tokens: 15 } })
        res.end('data: [DONE]\n\n')
        return
      }
      send({ choices: [{ index: 0, delta: { content: 'do' }, finish_reason: null }] })
      if (slowMs) await delay(slowMs)
      send({ choices: [{ index: 0, delta: { content: reply === null ? 'ne' : 'ne. ' + reply }, finish_reason: null }] })
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'stop' }] })
      res.end('data: [DONE]\n\n')
    })
  })
  await new Promise<void>(done => server.listen(0, '127.0.0.1', done))
  const port = (server.address() as any).port
  await writeFile(join(agentDir, 'models.json'), JSON.stringify({ providers: { lab: {
    baseUrl: `http://127.0.0.1:${port}/v1`, api: 'openai-completions', apiKey: 'x',
    models: [model('s', true), model('persona', true)],
  }, ...(classifier ? { openrouter: { baseUrl: `http://127.0.0.1:${port}/v1`, apiKey: 'x' } } : {}) } }))
  await writeFile(join(agentDir, 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 's', defaultThinkingLevel: 'medium' }))
  await writeFile(join(agentDir, 'pi-studio-chat.json'), JSON.stringify({ folder: 'Notes/Scratch' }))
  if (persona) {
    await mkdir(join(scratch, '.pi'))
    await writeFile(join(scratch, '.pi', 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: persona, defaultThinkingLevel: 'high' }))
  }
  // The owner's assistant has its own agent directory; the scripted model answers it as well.
  const assistantDir = join(root, 'assistant'), agentFiles = join(root, 'files')
  if (assistant) {
    await mkdir(assistantDir); await mkdir(agentFiles, { mode: 0o700 })
    for (const f of ['models.json', 'settings.json']) await writeFile(join(assistantDir, f), await readFile(join(agentDir, f)))
    await writeFile(join(assistantDir, 'package.mjs'), assistant.extension)
    await writeFile(join(assistantDir, 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 's', extensions: [join(assistantDir, 'package.mjs')] }))
    await writeFile(join(agentFiles, 'assistant.json'), JSON.stringify({ agentDir: assistantDir, desk: join(root, 'desk'), ...(assistant.screen ? { screen: assistant.screen } : {}) }), { mode: 0o600 })
  }
  const config = schema.parse({ ...(assistant ? { agentFiles, handoverQuietMs: 150, assistantTimes: { ...assistant.times, ...(quick ? { readyMs: 2500 } : {}) } } : {}), codeRoot: code, agentDir, knowledgeRoot, attachmentsRoot: join(root, 'attachments'), watchedProjects: [], adoptSessions: false, attentionSettleMs: 300, ...(classifier ? {} : { ideaClassifier: 'off' }), crewRouter: 'off', ...more, bearerToken: randomBytes(32).toString('hex') })
  const app = await buildServer(config)
  const base = await app.listen({ host: '127.0.0.1', port: (more as any).port ?? 0 })
  const headers = { authorization: 'Bearer ' + config.bearerToken, 'content-type': 'application/json' }
  const sockets: WebSocket[] = []
  t.after(async () => { for (const s of sockets) s.terminate(); await app.close(); server.close(); /* A process that is ending may still write. */ await rm(root, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 }) })

  /** What the next daemon says of itself. Only it may reach the assistant's session as such. */
  const daemon = { 'x-pi-daemon': '1' }
  /** An app that knows the assistant says whom it means (agent-routes.ts). */
  const whom: Record<string, string> = assistant ? { 'x-pi-agent': 'assistant' } : {}
  const api = async (path: string, payload?: object, method = payload ? 'POST' : 'GET', more: Record<string, string> = {}) => {
    const r = await fetch(base + '/api/v1/' + path, { method, headers: { ...whom, ...(payload ? headers : { authorization: headers.authorization }), ...more }, body: payload ? JSON.stringify(payload) : undefined })
    const text = await r.text()
    return { status: r.status, json: text ? JSON.parse(text) : undefined }
  }

  /** Opens a session the way the app does: POST, then a socket, then `session.open` (unless the daemon opened a file). */
  async function open(workspaceId: string, sessionFile?: string, opened = !!sessionFile, /** One that a handoff has reserved. */ reserved?: string) {
    const as = workspaceId === 'assistant' ? daemon : {}
    const created = await api('sessions', { workspaceId, ...(sessionFile ? { sessionFile } : {}), ...(reserved ? { sessionId: reserved } : {}) }, 'POST', as)
    assert.equal(created.status, 200, JSON.stringify(created.json))
    const id: string = created.json.sessionId
    const frames: Frame[] = []
    const terminal: string[] = []
    const ws = new WebSocket(base.replace('http:', 'ws:') + '/ws/v1/sessions/' + id + '?afterSeq=0', { headers: { ...headers, ...as } })
    sockets.push(ws)
    ws.on('message', raw => {
      const m = JSON.parse(raw.toString())
      if (m.kind === 'pi_frame') frames.push(JSON.parse(m.payload))
      if (m.kind === 'pty_output') terminal.push(m.payload)
    })
    await new Promise(done => ws.once('open', done))
    const wait = async (match: (f: Frame) => boolean, after = 0, ms = 30000) => {
      for (const end = Date.now() + ms; Date.now() < end;) {
        const f = frames.slice(after).find(match)
        if (f) return f
        await delay(25)
      }
      throw Error('timed out; last frames ' + JSON.stringify(frames.slice(-4)).slice(0, 800))
    }
    let seq = 0
    const send = (cmd: string, args: object = {}) => {
      const rid = 'c' + (++seq)
      ws.send(JSON.stringify({ kind: 'pi_frame', payload: JSON.stringify({ cmd, id: rid, args }) }))
      return rid
    }
    const call = async (cmd: string, args: object = {}) => {
      const rid = send(cmd, args)
      return wait(f => f.t === 'res' && f.id === rid)
    }
    await wait(f => f.name === 'host.ready')
    if (!opened) {
      const opened = await call('session.open', {})
      assert.equal(opened.ok, true, JSON.stringify(opened.error))
    }
    if (workspaceId !== 'assistant') await wait(f => f.name === 'ext.bound')
    /** The latest `idea` status the host published. */
    const idea = () => frames.filter(f => f.name === 'ui.status' && f.data?.key === 'idea').at(-1)?.data?.text ?? null
    /** Sends a message and waits for the turn to settle. */
    const turn = async (message: string) => {
      const from = frames.length
      const r = await call('chat.send', { message })
      assert.equal(r.ok, true, JSON.stringify(r.error))
      await wait(f => f.name === 'agent' && f.data?.type === 'agent_settled', from)
    }
    return { id, frames, terminal, ws, call, send, wait, idea, turn }
  }

  /** Watches which chats need the owner, as the app does. */
  async function watch() {
    const lists: any[][] = []
    const ws = new WebSocket(base.replace('http:', 'ws:') + '/ws/v1/attention', { headers })
    sockets.push(ws)
    ws.on('message', raw => lists.push(JSON.parse(raw.toString()).items))
    const until = async (match: (items: any[]) => boolean, ms = 15000) => {
      for (const end = Date.now() + ms; Date.now() < end;) {
        const now = lists.at(-1)
        if (now && match(now)) return now
        await delay(25)
      }
      throw Error('timed out; last list ' + JSON.stringify(lists.at(-1)))
    }
    await until(() => true)
    return { lists, until }
  }

  /** Attaches to a live session from [cursor], as the app does when it opens a chat from a snapshot. */
  async function attach(id: string, cursor: number) {
    const frames: any[] = []
    const ws = new WebSocket(base.replace('http:', 'ws:') + '/ws/v1/sessions/' + id + '?afterSeq=' + cursor, { headers })
    sockets.push(ws)
    ws.on('message', raw => { const m = JSON.parse(raw.toString()); if (m.kind === 'pi_frame') frames.push(JSON.parse(m.payload)) })
    await new Promise(done => ws.once('open', done))
    const wait = async (match: (f: any) => boolean) => {
      for (const end = Date.now() + 5000; Date.now() < end; await delay(25)) { const f = frames.find(match); if (f) return f }
      throw Error('timed out')
    }
    let seq = 0
    return { frames, wait, send: (cmd: string, args: object) => ws.send(JSON.stringify({ kind: 'pi_frame', payload: JSON.stringify({ cmd, id: 'x' + (++seq), args }) })) }
  }

  /** The processes this one has started. In a test of the assistant those are its chat's. */
  const assistantPids = () => { try { return execFileSync('/usr/bin/pgrep', ['-P', String(process.pid), '-f', 'sdk-host'], { encoding: 'utf8' }).trim().split('\n').map(Number) } catch { return [] } }
  /** With [linked] it is the newer one of an update, and takes over what is idle in the first. */
  async function secondDaemon(linked = false, more: object = {}) {
    const first = assistantPids()
    const second = await buildServer({ ...config, ...(linked ? { adoptSessions: true, adoptIntervalMs: 100 } : {}), ...more },
      linked ? new PreviousSessions(config, process.pid, Number(new URL(base).port)) : undefined)
    const at = await second.listen({ host: '127.0.0.1', port: 0 })
    t.after(() => second.close())
    return { api: async (path: string, payload?: object) => { const r = await fetch(at + '/api/v1/' + path, { method: payload ? 'POST' : 'GET', headers: { ...whom, ...(payload ? headers : { authorization: headers.authorization }) }, body: payload ? JSON.stringify(payload) : undefined }); const text = await r.text(); return { status: r.status, json: text ? JSON.parse(text) : undefined } },
      base: at, pids: () => assistantPids().filter(p => !first.includes(p)), sessions: async () => (await (await fetch(at + '/api/v1/sessions?all=1', { headers: { ...headers, ...daemon } })).json()).sessions,
      agent: async () => (await (await fetch(at + '/api/v1/agent', { headers })).json()).agent }
  }

  return { daemon, assistantDir, openAssistant: () => open('assistant', undefined, true), assistantPid: () => assistantPids()[0], assistantPids, secondDaemon, closeFirst: () => app.close(), root, code, watch, attach, says: (text: string | null) => { reply = text }, fails: (on: boolean) => { failing = on }, scripts: (next: typeof script) => { script = next }, scratch, agentDir, config, base, headers, api, open, requests, slow: (ms: number) => { slowMs = ms },
    decisions, slowDecisions: (ms: number) => { decisionMs = ms } }
}

/** The system prompt of a recorded model request. */
export const systemOf = (request: any) => (request?.messages ?? []).filter((m: any) => m.role === 'system' || m.role === 'developer')
  .map((m: any) => typeof m.content === 'string' ? m.content : (m.content ?? []).map((c: any) => c.text ?? '').join('')).join('\n')
