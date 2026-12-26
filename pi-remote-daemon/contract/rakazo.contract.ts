// Runs the daemon against a real, disposable Rakazo (openspec add-agent-chat 1.18). It is not part of
// `npm test`: it needs Docker and the Rakazo image. `contract/run.sh` starts the server, runs this and removes
// it. RAKAZO_CONTRACT_URL runs it against a server that is already up, for example one with a new release.
// Only ever point it at a disposable server: it creates an account and an agent and changes its settings.
import assert from 'node:assert/strict'
import { randomBytes, randomUUID } from 'node:crypto'
import { mkdir, mkdtemp, realpath, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { after, before, test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { WebSocket } from 'ws'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { writeSettings, writeToken } from '../src/agent-config.ts'
import { RakazoClient, rakazoSignIn } from '../src/rakazo.ts'

const url = process.env.RAKAZO_CONTRACT_URL ?? 'http://127.0.0.1:14496'
const expected = process.env.RAKAZO_CONTRACT_VERSION ?? '0.41.0'
const email = `owner-${randomUUID()}@example.test`, password = randomUUID()
let root: string, files: string, token: string, botId: string, spaceId: string, frames: any[] = [], base: string, headers: Record<string, string>
let app: Awaited<ReturnType<typeof buildServer>>, socket: WebSocket

/** Straight to Rakazo, for what the owner would do in its own app. */
const rakazo = async (call: string, input: unknown) => {
  const r = await fetch(url + '/rpc/' + call, { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer ' + token, ...(spaceId ? { 'x-rakazo-space-id': spaceId } : {}) }, body: JSON.stringify({ json: input }) })
  const body: any = await r.json()
  assert.equal(r.status, 200, call + ' ' + JSON.stringify(body).slice(0, 300))
  return body.json
}
const api = async (path: string, body?: object) => {
  const r = await fetch(base + '/api/v1/agent' + path, body ? { method: 'POST', headers: { ...headers, 'content-type': 'application/json' }, body: JSON.stringify(body) } : { headers })
  return { status: r.status, json: await r.json() as any }
}
const until = async <T>(what: string, find: () => T | undefined | null | false | Promise<T | undefined | null | false>, ms = 20_000): Promise<T> => {
  for (const end = Date.now() + ms; Date.now() < end;) { const v = await find(); if (v) return v; await delay(50) }
  throw Error('Never: ' + what + '\n' + JSON.stringify((await api('/view')).json).slice(-1800))
}
const view = async () => (await api('/view')).json
const say = (text: string, id = randomUUID()) => api('/send', { id, text })
const blocks = async () => (await view()).messages.flatMap((m: any) => m.blocks.map((b: any) => ({ ...b, m })))
const pending = (kind: string) => until(kind, async () => (await blocks()).findLast((b: any) => b.kind === kind && b.state === 'pending'))
const idle = () => until('idle', async () => { const v = await view(); return v.mood !== 'working' && v })
async function start() {
  app = await buildServer(schema.parse({ codeRoot: join(root, 'code'), agentDir: join(root, 'agent'), knowledgeRoot: join(root, 'knowledge'), agentFiles: files,
    agentRetryMs: 100, watchedProjects: [], adoptSessions: false, ideaClassifier: 'off', bearerToken: headers.authorization.slice(7) }))
  base = await app.listen({ host: '127.0.0.1', port: 0 })
  socket = new WebSocket(base.replace('http:', 'ws:') + '/ws/v1/agent', { headers })
  socket.on('message', d => frames.push(JSON.parse(String(d))))
  await until('live', async () => (await view()).link === 'live')
}
async function stop() { socket.terminate(); await app.close() }

before(async () => {
  const health: any = await (await fetch(url + '/internal/health')).json()
  assert.equal(health.runtime, 'scripted', 'This is not a disposable contract server')
  const joined = await fetch(url + '/api/auth/sign-up/email', { method: 'POST', headers: { 'content-type': 'application/json', origin: url }, body: JSON.stringify({ email, password, name: 'Owner' }) })
  assert.equal(joined.status, 200)
  token = await rakazoSignIn(url, url, email, password)
  const bot = await rakazo('bots/create', { name: 'Contract Agent', instructions: 'Proactive messages only between 09:00 and 21:30.' })
  botId = bot.id; spaceId = bot.spaceId
  await rakazo('autoReview/set', { mode: 'ask' })
  root = await realpath(await mkdtemp(join(tmpdir(), 'pi-contract-'))); files = join(root, 'private')
  for (const d of ['code', 'agent', 'knowledge', 'private']) await mkdir(join(root, d))
  writeSettings(files, { apiUrl: url, webUrl: url, spaceId, botId }); writeToken(files, token)
  headers = { authorization: 'Bearer ' + randomBytes(32).toString('hex') }
  await start()
})
after(async () => { await stop().catch(() => {}); if (root) await rm(root, { recursive: true, force: true }) })

test('sign-in finds the agent and the release is the expected one', async () => {
  assert.deepEqual(await new RakazoClient({ apiUrl: url, webUrl: url, spaceId: '', botId: '' }, token).agents(), [{ id: botId, spaceId, name: 'Contract Agent' }])
  const { version, name } = await view()
  assert.equal(name, 'Contract Agent')
  assert.equal(version.name, expected)
})

test('a message is saved once and its reply arrives', async () => {
  const id = randomUUID(), first = await say('hello there', id), again = await say('hello there', id)
  assert.deepEqual([first.status, again.status, first.json.seq], [200, 200, again.json.seq])
  await until('reply', async () => (await blocks()).some((b: any) => b.kind === 'text' && b.m.role === 'agent' && b.text.includes('hello there')))
  assert.equal((await blocks()).filter((b: any) => b.m.role === 'user' && b.text === 'hello there').length, 1)
  assert.ok(frames.some(f => f.mood === 'working'), 'the work was visible')
})

test('a choice is recorded and cannot be made twice', async () => {
  await idle(); await say('show tappable choices')
  const card = await pending('question')
  assert.deepEqual(card.options.map((o: any) => o.label), ['Berlin', 'Seoul', 'Toronto', 'Lisbon'])
  const answer = { messageId: card.m.id, runId: card.runId, answer: card.options[1].id }
  const first = (await api('/answer', answer)).json
  assert.deepEqual([first.accepted, first.message.blocks[0].answer], [true, 'Seoul'])
  assert.equal((await api('/answer', { ...answer, answer: card.options[0].id })).json.accepted, false)
})

test('an approval refused elsewhere runs nothing; another effect is not accepted by Rakazo either', async () => {
  await idle(); await say('write this to the crm please')
  const card = await pending('approval')
  assert.ok(card.title.includes('Destination write'))
  assert.deepEqual(card.facts[0], { label: 'Collection', value: 'notes' })
  const refused = await fetch(url + '/rpc/threads/answer', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer ' + token, 'x-rakazo-space-id': spaceId },
    body: JSON.stringify({ json: { botId, messageId: card.m.id, runId: card.runId, approvalEffectId: 'another', answer: 'allow' } }) })
  assert.equal(refused.status, 409)
  await rakazo('threads/answer', { botId, messageId: card.m.id, runId: card.runId, approvalEffectId: card.effectId, answer: 'deny' })
  const late = (await api('/answer', { messageId: card.m.id, runId: card.runId, effectId: card.effectId, answer: 'allow' })).json
  assert.deepEqual([late.accepted, late.message.blocks[0].state], [false, 'denied'])
})

test('refusing an approval from the phone reaches Rakazo', async () => {
  await idle(); await say('show the fetch approval card')
  const card = await pending('approval')
  const { json } = await api('/answer', { messageId: card.m.id, runId: card.runId, effectId: card.effectId, answer: 'deny' })
  assert.deepEqual([json.accepted, json.message.blocks[0].state], [true, 'denied'])
})

test('always allow keeps a rule for a tool or a site, and a paid request has no such answer', async () => {
  const rules = async () => JSON.stringify(await rakazo('approvalRules/list', {}))
  await idle(); await say('show a paid request card')
  const paid = await pending('approval')
  assert.equal(paid.standing, undefined)
  const wide = { messageId: paid.m.id, runId: paid.runId, effectId: paid.effectId, answer: 'always' }
  assert.deepEqual([(await api('/answer', wide)).json.accepted, (await rules()).includes('always_allow')], [false, false])
  await api('/answer', { ...wide, answer: 'deny' })
  await idle(); await say('show the fetch approval card')
  const fetching = await pending('approval')
  assert.equal(fetching.standing.scope, 'site')
  await api('/answer', { messageId: fetching.m.id, runId: fetching.runId, effectId: fetching.effectId, answer: 'deny' })
  await idle(); await say('write this to the crm please')
  const tool = await pending('approval')
  assert.deepEqual(tool.standing, { scope: 'tool' })
  const { json } = await api('/answer', { messageId: tool.m.id, runId: tool.runId, effectId: tool.effectId, answer: 'always' })
  assert.deepEqual([json.accepted, json.message.blocks[0].state, json.message.blocks[0].always], [true, 'approved', true])
  assert.ok((await rules()).includes('always_allow'))
})

test('a request for a secret is only named', async () => {
  await idle(); await say('show a secret card')
  const b: any = await until('secret', async () => (await blocks()).findLast((b: any) => b.type === 'secret'))
  assert.equal(b.waiting, true)
  await rakazo('threads/stop', { botId })
})

test('he is taught the cards beside his own instructions, and an answer to one reads as a receipt', async () => {
  await until('taught', async () => (await rakazo('bots/get', { botId })).instructions.includes('# End of cards in Pi Studio'))
  const { instructions } = await rakazo('bots/get', { botId })
  assert.ok(instructions.startsWith('Proactive messages only between 09:00 and 21:30.\n\n# Cards in Pi Studio'))
  await idle()
  const answer = { id: randomUUID(), name: 'when.set', surfaceId: 'when1', sourceComponentId: 'go', context: { at: '2027-01-02T10:00' }, summary: 'Jan 2, 10:00' }
  assert.equal((await api('/card', answer)).status, 200)
  assert.equal((await api('/card', answer)).status, 200)
  const receipts = (await blocks()).filter((b: any) => b.kind === 'receipt')
  assert.deepEqual(receipts.map((b: any) => b.card), [answer])
})

test('stopping ends the run and the chat says so', async () => {
  await idle(); await say('keep working until i stop you')
  await until('at work', async () => { const v = await view(); return v.mood === 'working' && /still working/i.test(v.activity ?? '') })
  assert.equal((await api('/stop', {})).status, 200)
  await until('stopped', async () => (await blocks()).at(-1)?.note === 'stopped')
  assert.equal((await rakazo('runs/list', { filter: 'active' })).runs.length, 0)
})

test('a failure is shown with its reason', async () => {
  await idle(); await say('fail this run')
  await until('failed', async () => { const v = await view(); return v.mood === 'failed' && v.messages.at(-1).blocks[0].note === 'failed' })
  await api('/seen', { seq: (await view()).messages.findLast((m: any) => Number.isInteger(m.seq)).seq })
  assert.equal((await view()).mood, 'idle')
})

test('he speaks first while the daemon is away: it arrives once, unread and unprompted, and reading clears it in Rakazo', async () => {
  await api('/seen', { seq: (await idle()).messages.findLast((m: any) => Number.isInteger(m.seq)).seq })
  assert.equal((await rakazo('bots/get', { botId })).unread, false)
  const known = new Set((await view()).messages.map((m: any) => m.id))
  await stop()
  const routine = await rakazo('routines/create', { botId, name: 'Noon check', prompt: 'say good morning', crons: ['0 12 * * *'], timezone: 'America/Phoenix', active: true })
  await rakazo('routines/testRun', { routineId: routine.id, clientNonce: randomUUID() })
  for (let i = 0; !(await rakazo('bots/get', { botId })).unread; i++) { assert.ok(i < 120, 'Rakazo marks it unread'); await delay(250) }
  await start()
  const v = await idle()
  assert.equal(v.messages.filter((m: any) => !known.has(m.id) && m.blocks.some((b: any) => b.kind === 'text')).length, 1)
  assert.equal(new Set(v.messages.map((m: any) => m.id)).size, v.messages.length)
  assert.deepEqual([v.unread, v.unprompted], [true, true])
  assert.equal((await api('')).json.agent.attention.kind, 'done')
  await api('/seen', { seq: v.messages.findLast((m: any) => Number.isInteger(m.seq)).seq })
  assert.equal((await rakazo('bots/get', { botId })).unread, false)
  assert.equal((await api('')).json.agent.attention, null)
})

test('older messages follow on without gaps or repeats', async () => {
  for (let i = 0; i < 30; i++) await say('note ' + i)
  const v = await idle(), all = v.messages.filter((m: any) => Number.isInteger(m.seq))
  assert.notEqual(v.olderCursor, null, 'more than one page')
  for (let cursor = v.olderCursor; cursor !== null;) { const { json } = await api('/messages?before=' + cursor); all.unshift(...json.messages.filter((m: any) => Number.isInteger(m.seq))); cursor = json.olderCursor }
  assert.equal(new Set(all.map((m: any) => m.id)).size, all.length)
  assert.deepEqual(all.map((m: any) => m.seq), [...all.map((m: any) => m.seq)].sort((a, b) => a - b))
  assert.equal(all.filter((m: any) => m.role === 'user' && /^note \d+$/.test(m.blocks[0].text)).length, 30)
})

test('the models of the account, and his own model is set and set back', async () => {
  const client = new RakazoClient({ apiUrl: url, webUrl: url, spaceId, botId }, token)
  const models = await client.models()
  assert.ok(models.catalog.size > 0)
  assert.deepEqual(models.accounts, [])
  const before = await client.bot()
  assert.deepEqual([before.modelProvider, before.modelId], [null, null])
  await client.setModel(null)
  await assert.rejects(client.setModel({ provider: 'anthropic', id: 'claude-opus-5-6' }), (e: any) => e.status === 400, 'no account, no model')
  const sent = await client.send((await rakazo('threads/get', { botId })).threadId, 'contract-' + randomUUID(), 'which run is this')
  const run = await until('run', async () => (await rakazo('threads/get', { botId })).messages.find((m: any) => m.seq === sent.seq)?.runId)
  assert.equal(sent.runId, run)
  await idle()
})

test('every row of the page has a value', async () => {
  await rakazo('scratchpad/create', { botId, title: 'Get a quote', notes: 'Waiting' })
  const { json } = await api('/page')
  for (const row of ['checkIns', 'work', 'notes', 'files', 'approvals', 'hours']) assert.equal(json[row].ok, true, row)
  assert.ok(json.checkIns.value[0].nextAt > Date.now())
  assert.deepEqual([json.work.value[0].title, json.approvals.value, json.hours.value], ['Get a quote', 'ask', { from: '09:00', to: '21:30' }])
  assert.ok(json.computer)
})

test('his screen is woken, watched, controlled and handed back', async () => {
  await idle()
  assert.equal((await api('/computer/wake', {})).json.state, 'running')
  const pass = /^http:\/\/127\.0\.0\.1:\d+\/novnc\/session\/(view|control)\/\d+\./
  assert.equal(pass.exec((await api('/computer/screen', {})).json.url)?.[1], 'view')
  const { leaseId } = (await api('/computer/take', {})).json
  assert.deepEqual([(await api('/computer')).json.control, (await api('/computer')).json.leaseId], ['owner', leaseId])
  assert.equal((await api('/computer/take', {})).json.leaseId, leaseId, 'again renews')
  assert.equal(pass.exec((await api('/computer/screen', { leaseId })).json.url)?.[1], 'control')
  assert.equal((await api('/computer/keep', { leaseId, used: true })).status, 200)
  assert.equal((await api('/computer/give', { leaseId })).status, 200)
  assert.notEqual((await api('/computer')).json.control, 'owner')
  assert.equal((await api('/computer/keep', { leaseId })).status, 422)
  assert.equal((await api('/computer/screen', { leaseId })).status, 422)
})

test('he is seen to drive as soon as he uses his screen, and not for other work', async () => {
  await idle(); const from = frames.length
  await say('hello again'); await idle()
  assert.ok(!frames.slice(from).some(f => f.driving))
  await say('please observe your screen')
  const seen: any = await until('driving', () => frames.slice(from).find(f => f.driving))
  await idle()
  assert.equal((await view()).driving, seen.driving, 'still worth a look')
})

test('his request for help is answered with done, with skip, and not twice', async () => {
  for (const reason of ['done', 'skipped']) {
    await idle(); await say('please take over')
    const asked: any = await until('asked', async () => (await blocks()).findLast((b: any) => b.type === 'computer' && b.waiting))
    assert.match(asked.label, /Sign in to continue/)
    const { leaseId } = (await api('/computer/take', {})).json
    assert.equal((await api('/computer/give', { leaseId })).status, 200)
    assert.equal((await view()).mood, 'needs_you', 'closing the screen answers nothing')
    const answer = { reason, runId: asked.m.runId }
    assert.equal((await api('/computer/give', { answer })).status, 200)
    assert.equal((await api('/computer/give', { answer })).status, 422)
    const v = await until('he went on', async () => { const v = await view(); return v.mood === 'idle' && v })
    assert.equal(v.messages.some((m: any) => m.blocks.some((b: any) => b.waiting)), false)
  }
})

test('clearing deletes the conversation while he works and keeps what he knows', async () => {
  const kept = async () => { const { json } = await api('/page'); return [json.checkIns, json.work, json.notes, json.files] }
  const before = await kept(), { instructions } = await rakazo('bots/get', { botId })
  await idle(); await say('keep working until i stop you')
  await until('at work', async () => { const v = await view(); return v.mood === 'working' && /still working/i.test(v.activity ?? '') })
  assert.equal((await api('/clear', {})).status, 200)
  const v = await idle()
  assert.deepEqual([v.messages, v.olderCursor, v.mood], [[], null, 'idle'])
  assert.equal((await rakazo('threads/messages', { botId })).messages.length, 0)
  assert.equal((await rakazo('runs/list', { filter: 'active' })).runs.length, 0)
  assert.deepEqual(await kept(), before)
  assert.equal((await rakazo('bots/get', { botId })).instructions, instructions)
  await say('hello afresh')
  await until('reply', async () => (await blocks()).some((b: any) => b.kind === 'text' && b.m.role === 'agent' && b.text.includes('hello afresh')))
  assert.equal((await blocks()).filter((b: any) => b.m.role === 'user').length, 1)
})

test('a session ended in Rakazo needs a new sign-in', async () => {
  const out = await fetch(url + '/api/auth/sign-out', { method: 'POST', headers: { authorization: 'Bearer ' + token, origin: url, 'content-type': 'application/json' }, body: '{}' })
  assert.equal(out.status, 200)
  await until('signed out', async () => (await view()).link === 'signed_out', 45_000)
  assert.ok((await view()).messages.length)
})
