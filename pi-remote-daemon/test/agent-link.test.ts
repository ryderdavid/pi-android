import assert from 'node:assert/strict'

test('assistant guidance includes a bounded visual example without an outbound action',()=>{
  const prompt=assistantCards()
  assert.match(prompt,/dataModel.ui.n/)
  assert.ok(prompt.includes('"name":"QuickView"'))
  assert.ok(prompt.includes('No buttons or events'))
})
import { randomBytes } from 'node:crypto'
import { chmodSync, readFileSync } from 'node:fs'
import { mkdir, mkdtemp, readFile, readdir, realpath, rm, stat, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test, type TestContext } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { WebSocket } from 'ws'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { readArtwork, readSettings, readToken, writeSettings, writeToken } from '../src/agent-config.ts'
import { interruptionHours, rakazoSignIn } from '../src/rakazo.ts'
import { AGENT_COMPONENTS } from '../src/a2ui-catalog.ts'
import { assistantCards, CARD_ACTIONS, CARDS_VERSION, cardsSection, mendCards, readAnswer, withCards } from '../src/agent-cards.ts'
import { FakeRakazo, PASSWORD, TOKEN } from './fixtures/fake-rakazo.ts'

/** A daemon connected to the fake Rakazo, and a phone on its live socket. */
async function lab(t: TestContext, { configured = true, token = TOKEN, before = (_: FakeRakazo) => {}, linger = 180_000 } = {}) {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-agent-')))
  const files = join(root, 'private')
  for (const d of ['code/demo', 'agent', 'knowledge', 'private']) await mkdir(join(root, d), { recursive: true })
  const rakazo = await new FakeRakazo().listen()
  before(rakazo)
  if (configured) { writeSettings(files, { apiUrl: rakazo.url, webUrl: 'https://rakazo.example.test', spaceId: 'space_1', botId: 'bot_1' }); writeToken(files, token) }
  const config = schema.parse({ codeRoot: join(root, 'code'), agentDir: join(root, 'agent'), knowledgeRoot: join(root, 'knowledge'), agentFiles: files,
    agentRetryMs: 25, agentLingerMs: linger, watchedProjects: [], adoptSessions: false, ideaClassifier: 'off', bearerToken: randomBytes(32).toString('hex') })
  const logged: string[] = []
  for (const level of ['log', 'info', 'warn', 'error'] as const) t.mock.method(console, level, (...a: unknown[]) => { logged.push(a.map(String).join(' ')) })
  const seen: string[] = []
  let app = await buildServer(config), base = await app.listen({ host: '127.0.0.1', port: 0 })
  const headers = { authorization: 'Bearer ' + config.bearerToken }
  const sockets: WebSocket[] = []
  t.after(async () => { for (const s of sockets) s.terminate(); await app.close(); await rakazo.close(); await rm(root, { recursive: true, force: true }) })
  const api = async (path: string, body?: object) => {
    const r = await fetch(base + '/api/v1/' + path, body ? { method: 'POST', headers: { ...headers, 'content-type': 'application/json' }, body: JSON.stringify(body) } : { headers })
    const text = await r.text(); seen.push(text)
    return { status: r.status, json: text ? JSON.parse(text) : undefined }
  }
  const watch = (path: string) => {
    const frames: any[] = [], ws = new WebSocket(base.replace('http:', 'ws:') + '/ws/v1/' + path, { headers })
    sockets.push(ws)
    ws.on('message', d => { seen.push(String(d)); frames.push(JSON.parse(String(d))) }); ws.on('error', () => {})
    return Object.assign(frames, { ws })
  }
  const until = async <T>(what: string, find: () => T | undefined | null | false | Promise<T | undefined | null | false>, ms = 4000): Promise<T> => {
    for (const end = Date.now() + ms; Date.now() < end;) { const v = await find(); if (v) return v; await delay(10) }
    throw Error('Never: ' + what + '\n' + JSON.stringify((await api('agent/view')).json).slice(0, 1500))
  }
  const view = async () => (await api('agent/view')).json
  const live = () => until('live', async () => { const v = await view(); return v?.link === 'live' && v })
  return { rakazo, files, config, api, watch, until, view, live, logged, seen,
    texts: async () => (await view()).messages.flatMap((m: any) => m.blocks.filter((b: any) => b.kind === 'text').map((b: any) => b.text)),
    restart: async () => { await app.close(); app = await buildServer(config); base = await app.listen({ host: '127.0.0.1', port: 0 }) } }
}

test('no agent configured: nothing is offered and nothing is contacted', async t => {
  const s = await lab(t, { configured: false })
  assert.deepEqual((await s.api('agent')).json, { agent: null })
  assert.equal((await s.api('agent/view')).status, 404)
  assert.equal((await s.api('agent/send', { id: 'abcdefgh1', text: 'hi' })).status, 404)
  assert.equal((await s.api('attention')).json.agent, null)
  await delay(80)
  assert.equal(s.rakazo.calls.length, 0)
})

test('the setup is picked up while the daemon runs', async t => {
  const s = await lab(t, { configured: false })
  await delay(60)
  writeToken(s.files, TOKEN); writeSettings(s.files, { apiUrl: s.rakazo.url, webUrl: 'https://rakazo.example.test', spaceId: 'space_1', botId: 'bot_1' })
  assert.equal((await s.live()).name, 'Test Agent')
})

test('missed messages appear once and in order after Rakazo, the network or the daemon restarts', async t => {
  const s = await lab(t, { before: r => { r.text('user', 'one'); r.text('bot', 'two') } })
  await s.live()
  // The network: the stream breaks and more is said before it is back.
  s.rakazo.cut(); s.rakazo.text('bot', 'three')
  await s.until('three', async () => (await s.texts()).includes('three'))
  // Rakazo itself goes away and comes back with news.
  s.rakazo.down = true; s.rakazo.cut()
  await s.until('unreachable', async () => (await s.view()).link === 'unreachable')
  assert.deepEqual(await s.texts(), ['one', 'two', 'three'], 'the loaded history stays')
  s.rakazo.text('bot', 'four'); s.rakazo.text('user', 'five'); s.rakazo.down = false
  await s.live()
  assert.deepEqual(await s.texts(), ['one', 'two', 'three', 'four', 'five'])
  await s.restart()
  s.rakazo.text('bot', 'six')
  await s.live()
  await s.until('six', async () => (await s.texts()).includes('six'))
  assert.deepEqual(await s.texts(), ['one', 'two', 'three', 'four', 'five', 'six'])
  assert.equal(s.rakazo.listeners, 1, 'one connection, however often it came back')
})

test('a rejected session is reported once and not retried until the owner signs in again', async t => {
  const s = await lab(t, { before: r => { r.text('bot', 'earlier') } })
  const phone = s.watch('agent')
  await s.live()
  s.rakazo.valid = false; s.rakazo.cut()
  await s.until('signed out', async () => (await s.view()).link === 'signed_out')
  assert.deepEqual(await s.texts(), ['earlier'])
  const calls = s.rakazo.calls.length
  await delay(400)
  // Only the phone's own reads reach the daemon; none reach Rakazo.
  assert.equal(s.rakazo.calls.length, calls)
  assert.deepEqual([(await s.api('agent/send', { id: 'abcdefgh1', text: 'hi' })).status, (await s.api('agent/page')).json.error], [503, 'unreachable'])
  s.rakazo.valid = true; writeToken(s.files, TOKEN)
  await s.live()
  assert.ok(phone.some(f => f.link === 'signed_out'))
})

test('the session stays in an owner-only file, out of every answer and out of the log', async t => {
  const s = await lab(t, { before: r => {
    r.say('bot', [{ kind: 'tool_question', status: 'pending', publicKey: TOKEN, question: { message: 'Which?', fields: [] } }, { kind: 'future_kind', token: TOKEN }, { kind: 'image', name: 'plan.png', artifactId: TOKEN }])
  } })
  const phone = s.watch('agent'), list = s.watch('attention')
  await s.live()
  await s.api('agent'); await s.api('agent/page'); await s.api('agent/messages?before=5'); await s.api('health'); await s.api('attention')
  s.rakazo.valid = false; s.rakazo.cut()
  await s.until('signed out', async () => (await s.view()).link === 'signed_out')
  assert.ok(phone.length && list.length)
  assert.ok(s.logged.some(l => l.includes('sign-in')))
  for (const text of [...s.seen, ...s.logged]) assert.ok(!text.includes(TOKEN) && !text.includes('fixture-s'), text.slice(0, 200))
  assert.equal((await stat(join(s.files, 'agent-session.json'))).mode & 0o777, 0o600)
  chmodSync(join(s.files, 'agent-session.json'), 0o644)
  assert.throws(() => readToken(s.files), /0600/)
})

test('an untested release is named, by its revision or else its build', async t => {
  const s = await lab(t)
  assert.deepEqual((await s.live()).version, { name: '0.41.0', tested: true })
  s.rakazo.revision = 'ffff0000aaaa1111bbbb'; s.rakazo.cut()
  await s.until('named', async () => (await s.view()).version?.name === 'ffff0000aaaa' && !(await s.view()).version.tested)
  s.rakazo.revision = undefined; s.rakazo.build = '20270101000000'; s.rakazo.cut()
  await s.until('build', async () => (await s.api('agent/page')).json.version?.name === 'build 20270101000000')
})

test('older messages are read on demand and in order', async t => {
  const s = await lab(t, { before: r => { r.pageSize = 3; for (let i = 0; i < 8; i++) r.text(i % 2 ? 'bot' : 'user', 'm' + i) } })
  const v = await s.live(), all = [...v.messages]
  for (let cursor = v.olderCursor; cursor !== null;) {
    const { json } = await s.api('agent/messages?before=' + cursor)
    all.unshift(...json.messages); cursor = json.olderCursor
  }
  assert.deepEqual(all.map(m => m.blocks[0].text), ['m0', 'm1', 'm2', 'm3', 'm4', 'm5', 'm6', 'm7'])
})

test('a message is saved once although its answer was lost, and the whole reply arrives', async t => {
  const s = await lab(t), phone = s.watch('agent')
  await s.live()
  s.rakazo.dropAfterSend = true
  const message = { id: 'b6d1c0de-0001', text: 'Is it clear on Sunday?' }
  assert.equal((await s.api('agent/send', message)).status, 503)
  const again = await s.api('agent/send', message)
  assert.equal(again.status, 200)
  assert.equal((await s.texts()).filter((x: string) => x === message.text).length, 1)
  assert.equal(s.rakazo.messages[again.json.seq].blocks[0].text, message.text)
  // The reply as it is written, across a broken stream, then as saved.
  const r = s.rakazo.run()
  s.rakazo.emit('thread.progress', { text: 'Checking three calendars', activity: true }, r.id)
  s.rakazo.emit('thread.progress', { thinkingDelta: 'private reasoning' }, r.id)
  s.rakazo.emit('thread.progress', { delta: 'It is ' }, r.id)
  await s.until('first words', () => phone.some(f => f.kind === 'live' && f.writing === 'It is '))
  s.rakazo.emit('thread.progress', { delta: 'clear.' }, r.id)
  await s.until('more words', () => phone.some(f => f.writing === 'It is clear.' && f.activity === 'Checking three calendars'))
  s.rakazo.cut()
  s.rakazo.text('bot', 'It is clear. Nothing is in the way.', r.id); s.rakazo.end(r)
  await s.until('whole reply', async () => (await s.texts()).at(-1) === 'It is clear. Nothing is in the way.')
  const v = await s.view()
  assert.deepEqual([v.mood, v.writing, v.activity], ['idle', '', null])
  assert.ok(!phone.some(f => JSON.stringify(f).includes('private reasoning')))
})

test('stopping ends the run and leaves a line that survives a restart', async t => {
  const s = await lab(t)
  await s.live()
  const r = s.rakazo.run(); s.rakazo.text('user', 'keep going', r.id)
  await s.until('working', async () => (await s.view()).mood === 'working')
  assert.equal((await s.api('agent/stop', {})).status, 200)
  assert.equal(r.status, 'cancelled')
  const stopped = async () => (await s.view()).messages.filter((m: any) => m.blocks[0].note === 'stopped')
  await s.until('line', async () => (await stopped()).length === 1)
  assert.equal((await s.view()).mood, 'idle')
  s.rakazo.text('user', 'next', 'other')
  await s.restart(); await s.live()
  const v = await s.view()
  assert.deepEqual(v.messages.map((m: any) => m.blocks[0].note ?? m.blocks[0].text), ['keep going', 'stopped', 'next'])
  // A queued run that a newer message replaced was not stopped by anyone.
  const queued = s.rakazo.run('user', 'queued'); s.rakazo.end(queued, 'cancelled')
  await delay(80)
  assert.equal((await stopped()).length, 1)
  // Clearing the conversation in Rakazo takes the line with it.
  s.rakazo.messages = []; s.rakazo.emit('thread.cleared')
  await s.until('cleared', async () => (await s.view()).messages.length === 0)
  s.rakazo.text('user', 'afresh', 'new')
  await s.until('afresh', async () => (await s.texts()).length === 1)
  assert.equal((await stopped()).length, 0)
})

test('clearing deletes the conversation in Rakazo, also while he works, and nothing of it comes back', async t => {
  const s = await lab(t)
  const phone = s.watch('agent')
  assert.equal((await s.live()).canClear, true)
  const failed = s.rakazo.run(); s.rakazo.text('user', 'fail', failed.id); s.rakazo.end(failed, 'failed', 'No model')
  await s.until('failed', async () => (await s.view()).mood === 'failed')
  assert.equal((await s.api('agent/clear', {})).status, 200)
  assert.deepEqual([(await s.view()).messages, (await s.view()).mood], [[], 'idle'], 'an old failure is gone too')
  const r = s.rakazo.run(); s.rakazo.text('user', 'keep going', r.id)
  await s.until('working', async () => (await s.view()).mood === 'working')
  assert.equal((await s.api('agent/clear', {})).status, 200)
  assert.equal(r.status, 'cancelled')
  assert.equal(phone.findLast(f => f.kind === 'agent').messages.length, 0, 'the phone is told')
  assert.equal((await s.api('agent/clear', {})).status, 200, 'again is harmless')
  await s.api('agent/send', { id: 'afresh-0001', text: 'afresh' })
  await s.until('afresh', async () => (await s.texts()).length === 1)
  await s.restart(); await s.live()
  assert.deepEqual((await s.view()).messages.map((m: any) => m.blocks[0].note ?? m.blocks[0].text), ['afresh'])
})

test('a conversation that could not be cleared is kept', async t => {
  const s = await lab(t, { before: r => { r.text('bot', 'still here') } })
  await s.live()
  s.rakazo.broken.add('threads/clear')
  assert.deepEqual([(await s.api('agent/clear', {})).status, await s.texts()], [503, ['still here']])
  s.rakazo.down = true; s.rakazo.cut()
  assert.equal((await s.api('agent/clear', {})).status, 503)
  assert.deepEqual(await s.texts(), ['still here'])
})

test('his screen: woken, watched with one pass and controlled with another, never with the session', async t => {
  const s = await lab(t)
  const v = await s.live()
  assert.equal(v.screen, true)
  assert.deepEqual((await s.api('agent/computer')).json, { state: 'suspended', control: 'none', screen: false, width: 1280, height: 800 })
  assert.deepEqual((await s.api('agent/computer/screen', {})).json, { url: null }, 'nothing to see while it sleeps')
  assert.equal((await s.api('agent/computer/take', {})).status, 422)
  assert.equal((await s.api('agent/computer/wake', {})).json.state, 'running')
  const watch = (await s.api('agent/computer/screen', {})).json.url
  assert.equal(watch, 'https://rakazo.example.test/novnc/session/view/1766700000000.SCREENPASS/embed.html?view_only=true', 'on the address the owner set')
  assert.equal(s.rakazo.calls.findLast(c => c.path === 'computer/screenUrl')!.input.viewOnly, true, 'Rakazo itself refuses touches')
  const { leaseId } = (await s.api('agent/computer/take', {})).json
  assert.deepEqual([(await s.api('agent/computer')).json.control, (await s.api('agent/computer')).json.leaseId], ['owner', leaseId])
  assert.match((await s.api('agent/computer/screen', { leaseId })).json.url, /\/session\/control\//)
  assert.equal((await s.api('agent/computer/keep', { leaseId, used: true })).status, 200)
  assert.equal((await s.api('agent/computer/give', { leaseId })).status, 200)
  assert.equal((await s.api('agent/computer/keep', { leaseId })).status, 422, 'control has ended')
  assert.equal((await s.api('agent/computer/screen', { leaseId })).status, 422)
  s.rakazo.computer.other = true
  assert.equal((await s.api('agent/computer')).json.control, 'other')
  assert.equal((await s.api('agent/computer/take', {})).status, 422)
  assert.ok(!s.logged.some(l => l.includes('SCREENPASS')))
})

test('a screen anywhere but behind a pass is not passed on', async t => {
  const s = await lab(t)
  await s.live(); s.rakazo.computer.state = 'running'
  for (const path of ['/app/bot', '/novnc/session/KIND/1.x/../../app', '/novnc/session/control/1.x/embed.html', '//other.example.test/novnc/session/KIND/1.x/embed.html'])
  { s.rakazo.computer.screenPath = path; assert.equal((await s.api('agent/computer/screen', {})).status, 503, path) }
})

test('a request for help is answered once, and stays open when the screen is only closed', async t => {
  const s = await lab(t)
  await s.live(); s.rakazo.computer.state = 'running'
  const { r } = s.rakazo.takeover('Please solve the puzzle')
  await s.until('asked', async () => (await s.view()).mood === 'needs_you')
  const block = async () => (await s.view()).messages.at(-1).blocks[0]
  assert.deepEqual(await block(), { kind: 'unsupported', type: 'computer', label: 'Please solve the puzzle', waiting: true }, 'as older apps know it')
  assert.equal((await s.api('attention')).json.agent.attention.kind, 'question')
  const { leaseId } = (await s.api('agent/computer/take', {})).json
  assert.equal((await s.api('agent/computer/give', { leaseId })).status, 200)
  assert.equal((await s.view()).mood, 'needs_you')
  assert.equal((await s.api('agent/computer/give', { answer: { reason: 'done', runId: r.id } })).status, 200)
  assert.deepEqual([(await s.view()).mood, (await block()).waiting], ['idle', undefined])
  assert.deepEqual(s.rakazo.applied.map(a => a.reason), ['done'])
  assert.equal((await s.api('agent/computer/give', { answer: { reason: 'skipped', runId: r.id } })).status, 422, 'too late')
})

test('driving: named while he uses his screen, while he waits, and a little longer', async t => {
  const s = await lab(t, { linger: 300 })
  const phone = s.watch('agent')
  assert.equal((await s.live()).driving, null)
  const quiet = s.rakazo.run(); s.rakazo.emit('agent.tool.called', { name: 'recall_memory' }, quiet.id)
  await delay(60); assert.equal((await s.view()).driving, null, 'other tools need no screen')
  s.rakazo.end(quiet)
  const r = s.rakazo.run(); s.rakazo.emit('agent.tool.called', { name: 'browser_navigate' }, r.id)
  await s.until('driving', () => phone.some(f => f.driving === r.id))
  await delay(450); assert.equal((await s.view()).driving, r.id, 'as long as he works')
  s.rakazo.emit('agent.tool.called', { name: 'browser_act' }, r.id)
  s.rakazo.text('bot', 'Which plan?', r.id); s.rakazo.end(r)
  await s.until('idle', async () => (await s.view()).mood === 'idle')
  assert.equal((await s.view()).driving, r.id, 'his question is about what is there')
  await s.until('over', () => phone.at(-1).driving === null && phone.at(-1).mood === 'idle')
  const { r: asked } = s.rakazo.ask({ text: 'Monthly or yearly?', actions: [{ id: 'm', label: 'Monthly' }] })
  s.rakazo.emit('agent.tool.called', { name: 'computer_act' }, asked.id)
  await s.until('waiting', async () => (await s.view()).driving === asked.id)
  await delay(450); assert.equal((await s.view()).driving, asked.id, 'and while he waits for the owner')
  assert.equal((await s.api('agent/clear', {})).status, 200)
  assert.equal((await s.view()).driving, null)
})

test('prose during a Rakazo choice goes to the thread once, not through the button endpoint', async t => {
  const s = await lab(t)
  await s.live()
  const { m } = s.rakazo.ask({ text: 'Which city?', actions: [{ id: 'c1', label: 'Berlin' }, { id: 'c2', label: 'Seoul' }] })
  await s.until('waits', async () => (await s.view()).messages.some((x: any) => x.id === m.id && x.blocks[0].state === 'pending'))
  const reply = { id: 'b6d1c0de-0002', text: 'Neither. Try Taipei instead.' }
  for (let i = 0; i < 2; i++) assert.equal((await s.api('agent/send', reply)).status, 200)
  assert.equal((await s.texts()).filter((x: string) => x === reply.text).length, 1)
  assert.equal(s.rakazo.applied.length, 0)
})

test('a choice is recorded once', async t => {
  const s = await lab(t)
  await s.live()
  const { r, m } = s.rakazo.ask({ text: 'Which city?', actions: [{ id: 'c1', label: 'Berlin' }, { id: 'c2', label: 'Seoul' }] })
  const card = async () => (await s.view()).messages.find((x: any) => x.id === m.id)?.blocks[0]
  await s.until('waits', async () => (await card())?.state === 'pending')
  const answer = { messageId: m.id, runId: r.id, answer: 'c2' }
  const first = (await s.api('agent/answer', answer)).json
  assert.equal(first.accepted, true)
  assert.deepEqual([first.message.blocks[0].state, first.message.blocks[0].answer], ['answered', 'Seoul'])
  const second = (await s.api('agent/answer', { ...answer, answer: 'c1' })).json
  assert.deepEqual([second.accepted, second.message.blocks[0].answer], [false, 'Seoul'])
  assert.equal(s.rakazo.applied.length, 1)
})

test('an approval applies to one action: expired, changed, answered elsewhere or standing answers run nothing', async t => {
  const s = await lab(t)
  await s.live()
  const block = { text: 'Allow Destination write → Note?', approvalEffectId: 'effect_1', detail: 'Collection: notes\nTitle: Result\n\nThe body.',
    actions: [{ id: 'allow', label: 'Allow once' }, { id: 'always', label: 'Always allow this tool' }, { id: 'deny', label: 'Deny' }] }
  const { r, m } = s.rakazo.ask(block)
  const card = async () => (await s.view()).messages.find((x: any) => x.id === m.id)?.blocks[0]
  await s.until('waits', async () => (await card())?.state === 'pending')
  assert.deepEqual(await card(), { kind: 'approval', runId: r.id, effectId: 'effect_1', title: 'Allow Destination write → Note?',
    facts: [{ label: 'Collection', value: 'notes' }, { label: 'Title', value: 'Result' }], body: 'The body.', approveLabel: 'Allow once', denyLabel: 'Deny', state: 'pending', standing: { scope: 'tool' } })
  const answer = (over: object = {}) => s.api('agent/answer', { messageId: m.id, runId: r.id, effectId: 'effect_1', answer: 'allow', ...over })
  for (const wrong of [{ answer: 'always_any_site' }, { answer: 'always', effectId: 'effect_0' }, { effectId: 'effect_0' }, { effectId: undefined }]) assert.equal((await answer(wrong)).json.accepted, false)
  // It changed in Rakazo after the phone drew it.
  m.blocks = [{ ...m.blocks[0], approvalEffectId: 'effect_2' }]
  const changed = (await answer({ answer: 'always' })).json
  assert.deepEqual([changed.accepted, changed.message.blocks[0].effectId, changed.message.blocks[0].state], [false, 'effect_2', 'pending'])
  // It was refused on another device, and another one expired.
  m.blocks = [{ ...m.blocks[0], status: 'answered', answer: 'deny' }]; r.status = 'running'
  assert.deepEqual((await answer({ effectId: 'effect_2' })).json.message.blocks[0].state, 'denied')
  const old = s.rakazo.ask({ ...block, approvalEffectId: 'effect_3' })
  old.m.blocks = [{ ...old.m.blocks[0], status: 'answered', answer: 'deny', expired: true }]; old.r.status = 'cancelled'
  const expired = (await s.api('agent/answer', { messageId: old.m.id, runId: old.r.id, effectId: 'effect_3', answer: 'allow' })).json
  assert.deepEqual([expired.accepted, expired.message.blocks[0].state], [false, 'expired'])
  assert.equal(s.rakazo.applied.length, 0)
})

test('always allow is offered for ordinary tools and never for a payment', async t => {
  const s = await lab(t)
  await s.live()
  const deny = { id: 'deny', label: 'Deny' }, allow = { id: 'allow', label: 'Allow once' }
  let n = 0
  const offer = async (over: object, label = 'Always allow this tool') => {
    const id = 'standing_' + ++n
    const { r, m } = s.rakazo.ask({ text: 'Allow Tasks add item → Pay the rent?', approvalEffectId: id, actions: [allow, { id: 'always', label }, deny], ...over })
    const block = await s.until('waits ' + id, async () => (await s.view()).messages.find((x: any) => x.id === m.id)?.blocks[0])
    const { json } = await s.api('agent/answer', { messageId: m.id, runId: r.id, effectId: id, answer: 'always' })
    const after = json.message.blocks[0]
    if (!json.accepted) await s.api('agent/answer', { messageId: m.id, runId: r.id, effectId: id, answer: 'deny' })
    return { standing: block.standing, accepted: json.accepted, after }
  }
  // What the tool is given may mention money; only its name counts.
  const tool = await offer({})
  assert.deepEqual([tool.standing, tool.accepted, tool.after.state, tool.after.always, tool.after.standing], [{ scope: 'tool' }, true, 'approved', true, { scope: 'tool' }])
  assert.equal(s.rakazo.applied.at(-1)?.answer, 'always')
  const site = { text: 'Fetch news.example.test?', site: 'news.example.test' }
  assert.deepEqual((await offer({ ...site, anySite: true }, 'Always allow news.example.test')).after.standing, { scope: 'site', site: 'news.example.test' })
  assert.deepEqual((await offer({ text: 'Allow Tasks → 2 actions?', detail: 'Tasks\nadd item\nmove item' }, 'Always allow these tools')).after.standing, { scope: 'tools' })
  const never: [string, object, string?][] = [
    ['a paid web request', site, 'Always allow news.example.test'],
    ['a purchase', { text: 'Pay on shop.example.test?', receipt: { items: [], amount: '$2.00', amountSource: 'page' } }],
    ['a tool that pays', { text: 'Allow Bank create_payment → Ana?' }],
    ['a tool that pays, in another spelling', { text: 'Allow Shop placeOrder → 2 apples?' }],
    ['one of several tools pays', { text: 'Allow Shop → 2 actions?', detail: 'Shop\nlist items\npurchase item' }, 'Always allow these tools'],
    ['a message to send', { outgoingDraft: { source: 'Mail', keys: { body: 'b' }, values: { kind: 'email', to: 'ana@example.test', body: 'Hi' } } }],
    ['email recipients', { emailEnvelope: { to: ['ana@example.test'], cc: [] }, emailRecipients: ['ana@example.test'] }, 'Allow recipients for this bot'],
    ['an answer this build does not know', {}, 'Always allow everything'],
  ]
  for (const [what, over, label] of never) {
    const got = await offer(over, label)
    assert.deepEqual([got.standing, got.accepted, got.after.state], [undefined, false, 'pending'], what)
  }
  assert.equal(s.rakazo.applied.filter((a: any) => a.answer === 'always').length, 3)
})

test('browser steps are shown in words, and as Rakazo wrote them when one is not understood', async t => {
  const s = await lab(t)
  await s.live()
  let n = 0
  const show = async (detail: string, text = 'Allow Browser act?') => {
    const { m } = s.rakazo.ask({ text, detail, approvalEffectId: 'browser_' + ++n, actions: [{ id: 'allow', label: 'Allow once' }, { id: 'always', label: 'Always allow this tool' }, { id: 'deny', label: 'Deny' }] })
    return s.until('waits ' + n, async () => (await s.view()).messages.find((x: any) => x.id === m.id)?.blocks[0])
  }
  const acts = (...a: object[]) => 'Actions: ' + JSON.stringify(a)
  const fill = { kind: 'fill', ref: 'e11', text: 'news@example.test' }, click = { kind: 'click', ref: 'e6' }
  const b = await show('Checker timed out.\n' + acts(fill, click))
  assert.deepEqual([b.title, b.facts, b.body, b.effectId, b.standing], ['Allow these steps in his browser?',
    [{ label: 'Fill in', value: 'news@example.test' }, { label: 'Click', value: 'A control on his screen (e6)' }],
    'The automatic check took too long, so this needs your answer.', 'browser_1', { scope: 'tool' }])
  const long = 'x'.repeat(2500) + '\nend'
  assert.deepEqual((await show(acts({ ...fill, text: long }))).facts, [{ label: 'Fill in', value: long }], 'never shortened')
  assert.equal((await show('It posts publicly.\n' + acts(click))).body, 'It posts publicly.')
  assert.deepEqual((await show(acts({ kind: 'upload', ref: 'e1', paths: ['/a.pdf', '/b.pdf'] }, { kind: 'fill_secret', ref: 'e2', secret: 'Shop', field: 'password' }, { kind: 'fill_code', ref: 'e3' }))).facts.map((f: any) => f.value),
    ['/a.pdf\n/b.pdf', 'password from the saved login “Shop”', 'A one-time code'])
  const raw: [string, string][] = [
    ['an unknown kind', acts(fill, { kind: 'drag', ref: 'e6' })], ['an unknown key', acts(fill, { ...click, twice: true })],
    ['a card', acts({ kind: 'fill_card', card: 'Visa', field: 'number' })], ['cut off', acts(fill, click).slice(0, -5) + '…'],
    ['a hidden character', acts(fill).replace('news', 'ne\\u{200b}ws')], ['something after it', acts(click) + '\nPage: x'],
  ]
  for (const [what, detail] of raw) {
    const got = await show(detail)
    assert.equal(got.title, 'Allow Browser act?', what)
    assert.equal([...got.facts.map((f: any) => f.label + ': ' + f.value), ...(got.body ? [got.body] : [])].join('\n'), detail, what)
  }
  assert.equal((await show('Checker timed out.\nCommand: ls', 'Allow Shell?')).body, 'The automatic check took too long, so this needs your answer.\nCommand: ls')
})

test('a card says always allowed only if Rakazo recorded it', async t => {
  const card = (id: string, answer: string, over: object = {}) => ({ text: 'Allow Tasks add item?', approvalEffectId: id, status: 'answered', answer, actions: [{ id: 'allow', label: 'Allow once' }, { id: 'always', label: 'Always allow this tool' }, { id: 'deny', label: 'Deny' }], ...over })
  const s = await lab(t, { before: r => { r.ask(card('e1', 'allow')); r.ask(card('e2', 'always')); r.ask(card('e3', 'deny')) } })
  assert.deepEqual((await s.live()).messages.map((m: any) => [m.blocks[0].state, m.blocks[0].always, m.blocks[0].standing]),
    [['approved', undefined, undefined], ['approved', true, { scope: 'tool' }], ['denied', undefined, undefined]])
})

test('a message to send shows who gets it and what it says', async t => {
  const s = await lab(t, { before: r => { r.ask({ text: 'Mail', approvalEffectId: 'e', outgoingDraft: { source: 'Mail', keys: { body: 'b' }, values: { kind: 'email', to: 'ana@example.test', subject: 'Quote', body: 'Hi Ana' } }, actions: [{ id: 'allow', label: 'Send' }, { id: 'deny', label: 'Discard' }] }) } })
  const b = (await s.live()).messages[0].blocks[0]
  assert.deepEqual([b.facts, b.body, b.approveLabel, b.denyLabel], [[{ label: 'To', value: 'ana@example.test' }, { label: 'Subject', value: 'Quote' }], 'Hi Ana', 'Send', 'Discard'])
})

test('content the app cannot draw is named and the rest of the message stays', async t => {
  const s = await lab(t, { before: r => {
    r.say('bot', [{ kind: 'text', text: 'Here it is.' }, { kind: 'chart', spec: { title: 'Rain' } }, { kind: 'brand_new', x: 1 }, { kind: 'text', text: 'Done.' }])
    r.ask({ text: 'Example sign-in', input: 'secret', credential: { name: 'x' } })
  } })
  const v = await s.live()
  assert.deepEqual(v.messages[0].blocks, [{ kind: 'text', text: 'Here it is.' }, { kind: 'unsupported', type: 'chart', label: 'Rain' }, { kind: 'unsupported', type: 'brand_new', label: '' }, { kind: 'text', text: 'Done.' }])
  assert.deepEqual(v.messages[1].blocks, [{ kind: 'unsupported', type: 'secret', label: 'Example sign-in', waiting: true }])
  assert.equal(v.mood, 'needs_you')
  assert.equal(v.openUrl, 'https://rakazo.example.test/app/bot_1')
})

test('steps show what he wrote about them, never the names of his tools', async t => {
  const s = await lab(t, { before: r => {
    r.say('bot', [{ kind: 'steps', steps: [{ label: 'Recall memory', count: 1 }, { label: 'Shell', count: 2, note: 'The family calendar is clear.' }] }, { kind: 'text', text: 'Sunday works.' }])
    r.say('bot', [{ kind: 'steps', steps: [{ label: 'Remember', count: 1 }] }])
  } })
  const v = await s.live()
  assert.deepEqual(v.messages.map((m: any) => m.blocks), [[{ kind: 'steps', notes: ['The family calendar is clear.'] }, { kind: 'text', text: 'Sunday works.' }]])
  assert.ok(!JSON.stringify(v).includes('Recall memory'))
})

test('attention: he speaks first, asks and fails; reading clears it here and in Rakazo but not a waiting card', async t => {
  const s = await lab(t), list = s.watch('attention')
  await s.live()
  const wants = (kind: string | undefined) => s.until('attention ' + kind, () => { const a = list.at(-1)?.agent?.attention; return (a?.kind === kind) && { a, ok: true } })
  const routine = s.rakazo.run('routine'); s.rakazo.text('bot', 'A seat opened up.', routine.id)
  await delay(60)
  assert.equal(list.at(-1).agent.attention, null, 'he is still at it')
  s.rakazo.end(routine)
  assert.deepEqual((await wants('done')).a, { kind: 'done', at: Date.parse(s.rakazo.messages[0].createdAt), text: 'A seat opened up.', unprompted: true })
  assert.deepEqual(list.at(-1).items, [], 'the list older apps read is untouched')
  await s.api('agent/seen', { seq: 0 })
  await wants(undefined)
  assert.equal(s.rakazo.unread, false)
  // An ordinary reply is not unprompted.
  await s.api('agent/send', { id: 'b6d1c0de-0002', text: 'Book it' })
  const reply = s.rakazo.run('user'); s.rakazo.text('bot', 'Booked.', s.rakazo.messages.at(-1)!.runId); s.rakazo.end(reply)
  assert.equal((await wants('done')).a.unprompted, false)
  const { r } = s.rakazo.ask({ text: 'Pay 12 euros?', approvalEffectId: 'pay', actions: [{ id: 'allow', label: 'Pay' }, { id: 'deny', label: 'No' }] }, 'routine')
  assert.equal((await wants('question')).a.text, 'Pay 12 euros?')
  await s.api('agent/seen', { seq: 9 })
  await s.until('read', () => !s.rakazo.unread)
  assert.equal((await s.api('attention')).json.agent.attention.kind, 'question')
  s.rakazo.end(r, 'failed', 'The model is out of credit')
  await wants('failed')
  await s.api('agent/seen', { seq: 9 })
  await wants(undefined)
  await s.restart(); await s.live()
  assert.equal((await s.api('attention')).json.agent.attention, null, 'a failure seen once stays seen')
})

test('the page shows each value or says it is unavailable, and an old approval is still found', async t => {
  const s = await lab(t, { before: r => {
    r.pageSize = 2
    r.ask({ text: 'Old one?', approvalEffectId: 'old', actions: [{ id: 'allow', label: 'Yes' }, { id: 'deny', label: 'No' }] })
    for (let i = 0; i < 4; i++) r.text('user', 'later ' + i)
  } })
  await s.live()
  let { json } = await s.api('agent/page')
  assert.equal(json.waiting[0].blocks[0].title, 'Old one?')
  assert.deepEqual(json.checkIns.value.map((c: any) => c.name), ['Noon', 'Evening'])
  assert.deepEqual(json.work.value, [{ title: 'Get a quote', notes: 'Waiting for a reply', parked: false }])
  assert.deepEqual(json.notes.value.map((n: any) => n.title), ['places'])
  assert.deepEqual([json.files.value, json.approvals.value, json.hours.value, json.computer], [{ count: 1, more: false }, 'ask', { from: '09:00', to: '21:30' }, 'suspended'])
  s.rakazo.broken.add('memory/list'); s.rakazo.instructions = 'Be brief.'
  json = (await s.api('agent/page')).json
  assert.deepEqual([json.notes, json.hours, json.work.ok], [{ ok: false }, { ok: false }, true])
  const answered = (await s.api('agent/answer', { messageId: json.waiting[0].id, runId: json.waiting[0].runId, effectId: 'old', answer: 'deny' })).json
  assert.equal(answered.accepted, true)
  assert.equal((await s.api('agent/page')).json.waiting.length, 0)
})

test('interruption hours come from one kind of sentence only', () => {
  assert.deepEqual(interruptionHours('Proactive messages only between 9:00 and 21:30 local time'), { from: '09:00', to: '21:30' })
  assert.equal(interruptionHours('The shop is open between 09:00 and 21:30'), null)
  assert.equal(interruptionHours('Do not interrupt between 25:00 and 26:00'), null)
})

test('artwork is served from the private folder, or not at all', async t => {
  const s = await lab(t)
  assert.equal((await s.api('agent/artwork')).status, 404)
  assert.equal((await s.live()).artwork, null)
  const dir = join(s.files, 'agent-artwork'); await mkdir(dir)
  const pose = { frames: [[0, 0, 200]], loop: true, still: 0 }
  await writeFile(join(dir, 'sheet.png'), Buffer.from([1, 2, 3]))
  await writeFile(join(dir, 'artwork.json'), JSON.stringify({ sheet: '../agent-session.json', cell: { width: 8, height: 8 }, poses: { idle: pose } }))
  assert.equal(readArtwork(s.files), null, 'never a file outside the folder')
  await writeFile(join(dir, 'artwork.json'), JSON.stringify({ sheet: 'sheet.png', cell: { width: 8, height: 8 }, poses: { idle: pose } }))
  const { json } = await s.api('agent/artwork')
  assert.deepEqual(json.poses, { idle: pose })
  assert.equal(json.version, (await s.api('agent')).json.agent.artwork)
  assert.ok(!('file' in json))
})

test('sign-in keeps the session and never the password', async t => {
  const s = await lab(t, { configured: false })
  await assert.rejects(rakazoSignIn(s.rakazo.url, 'https://rakazo.example.test', 'owner@example.test', 'wrong'), /sign-in 401/)
  writeToken(s.files, await rakazoSignIn(s.rakazo.url, 'https://rakazo.example.test', 'owner@example.test', PASSWORD))
  assert.equal(readToken(s.files), TOKEN)
  assert.equal(readSettings(s.files), null)
  for (const f of await readdir(s.files)) assert.ok(!(await readFile(join(s.files, f), 'utf8')).includes(PASSWORD))
  assert.throws(() => writeSettings(s.files, { apiUrl: 'http://192.168.1.4:3100', webUrl: 'https://x.example.test', spaceId: 's', botId: 'b' }), 'the session never leaves this Mac')
})

test('the cards are added after the owner\'s own words, once, and only replaced by a newer version', () => {
  const own = 'Be brief.\n\n# Family\nTwo children.', full = (withCards(own) as { text: string }).text
  assert.ok(full.startsWith(own + '\n\n# Cards in Pi Studio'))
  assert.deepEqual(withCards(full), { text: null, noRoom: false })
  const older = own + '\n\n' + cardsSection('full', CARDS_VERSION - 1), newer = own + '\n\n' + cardsSection('short', CARDS_VERSION + 1)
  assert.equal((withCards(older) as { text: string }).text, full)
  assert.equal(withCards(newer).text, null, 'a newer daemon knows better')
  // His words after the section stay, and two sections become one.
  assert.equal((withCards(older + '\nAnd cats.\n' + cardsSection('short', 0)) as { text: string }).text, own + '\nAnd cats.\n\n' + cardsSection())
  assert.ok(cardsSection().length < 11_000, 'fits beside the owner\'s text: ' + cardsSection().length)
  // His own cards stay when the general ones no longer fit.
  const tight = (withCards('x'.repeat(19_900 - cardsSection('own').length)) as { text: string }).text
  assert.ok(tight.includes('- Places:') && !tight.includes('- Rank:') && tight.length <= 20_000)
  const nearly = (withCards('x'.repeat(19_950 - cardsSection('most').length)) as { text: string }).text
  assert.ok(nearly.includes('- Rank:') && !nearly.includes('- TextDiff:'), 'not all of them at once')
  assert.ok(!(withCards('x'.repeat(17_000)) as { text: string }).text.includes('- Places:'))
  assert.deepEqual(withCards('x'.repeat(19_900)), { text: null, noRoom: true })
})

test('what he is taught: only his final reply carries a card, and a card is never permission', () => {
  const text = cardsSection()
  for (const must of ['never in message_user', 'A card is never permission', 'Never put a password', '"type":"choice"', '- Shortlist:', 'never from memory', 'It never pays', 'put the date in it', ...AGENT_COMPONENTS.map(name => `- ${name}: `)]) assert.ok(text.includes(must), must)
  for (const never of ['confirm.approve', 'archive_chat', 'design_board', '- brief', '- move', 'callAgentFunction']) assert.ok(!text.includes(never), never)
  for (const m of text.matchAll(/```(?:pi-ui|a2ui)\n(.*)\n```/g)) assert.doesNotThrow(() => JSON.parse(m[1]))
})

test('the daemon keeps him able to use cards and never overwrites an edit', async t => {
  const s = await lab(t)
  await s.live()
  await s.until('taught', () => s.rakazo.instructions.includes('# Cards in Pi Studio'))
  assert.ok(s.rakazo.instructions.startsWith('Be brief.\n'))
  assert.deepEqual((await s.api('agent/page')).json.hours.value, { from: '09:00', to: '21:30' })
  const updates = () => s.rakazo.calls.filter(c => c.path === 'bots/update').length
  assert.equal(updates(), 1)
  await s.restart(); await s.live(); await delay(80)
  assert.equal(updates(), 1, 'nothing to do the second time')
  // The owner saves something at the same moment.
  const racing = await lab(t, { before: r => { r.broken.add('bots/update') } })
  await racing.live(); await delay(60)
  assert.ok(!racing.rakazo.instructions.includes('Cards in Pi Studio'))
  assert.equal((await racing.view()).link, 'live', 'he works without it')
})

test('an answer to a card arrives once, reads as a receipt and is never shown as source', async t => {
  const s = await lab(t), list = s.watch('attention')
  await s.live()
  const run = s.rakazo.run('routine'), fence = '```'
  s.rakazo.text('bot', `Two places fit.\n\n${fence}a2ui\n{"version":"1.0","createSurface":{"surfaceId":"stay1","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Shortlist","title":"Where","submit":{"event":{"name":"shortlist.submit","context":{}}}}]}}\n${fence}`, run.id)
  s.rakazo.end(run)
  await s.until('needs an answer', () => list.at(-1)?.agent?.attention?.kind === 'answer')
  assert.deepEqual([list.at(-1).agent.attention.text, list.at(-1).agent.preview], ['Two places fit.', 'Two places fit.'])
  const answer = { id: 'c0ffee00-0001', name: 'shortlist.submit', surfaceId: 'stay1', sourceComponentId: 'root', context: { id: 'a', limit: 150 }, summary: 'Pine Lodge' }
  for (let i = 0; i < 2; i++) assert.equal((await s.api('agent/card', answer)).status, 200)
  const said = s.rakazo.messages.filter(m => m.role === 'user')
  assert.equal(said.length, 1)
  assert.match(said[0].blocks[0].text, /^A2UI action: \{"version":"1.0"/)
  assert.deepEqual((await s.view()).messages.at(-1).blocks, [{ kind: 'receipt', card: answer }])
  assert.equal((await s.api('agent')).json.agent.preview, 'Pine Lodge')
  const changed = { ...answer, id: 'c0ffee00-0002', supersedes: answer.id, summary: 'Old Mill' }
  await s.api('agent/card', changed)
  assert.deepEqual((await s.view()).messages.at(-1).blocks[0].card, changed)
  // A report about a card is for him, not for the owner.
  assert.equal((await s.api('agent/card/failed', { id: 'c0ffee00-0003', surfaceId: 'stay1', errors: ['root is missing'] })).status, 200)
  assert.equal((await s.view()).messages.length, 3)
  assert.match(s.rakazo.messages.at(-1)!.blocks[0].text, /^A2UI error: .*stay1/)
  assert.equal((await s.api('agent/card', { ...answer, id: 'c0ffee00-0004', context: { x: 'y'.repeat(17_000) } })).status, 400)
  assert.equal(readAnswer('A2UI action: is a phrase'), null, 'his own words stay his own')
})

test('every action the app wires for his own cards is in what he is told', () => {
  const kotlin = readFileSync(new URL('../../protocol/src/main/kotlin/app/pi/protocol/a2ui/PiChatCatalog.kt', import.meta.url), 'utf8'), text = cardsSection('own')
  for (const [, name, actions] of kotlin.matchAll(/Spec\("(\w+)".*?actions = listOf\(([^)]*)\)/g)) if (AGENT_COMPONENTS.includes(name))
    for (const [, action] of actions.matchAll(/"([\w.]+)"/g)) assert.ok(text.includes(action), action)
})

// ---------------------------------------------------------------- openspec agent-mail-and-model

const OPUS = 'anthropic/claude-opus-5-6', SOL = 'openai-codex/gpt-6.2-sol'
const modelLab = async (t: TestContext, before = (_: FakeRakazo) => {}) => {
  const s = await lab(t, { before: r => { r.startOnSend = true; r.text('bot', 'earlier'); before(r) } })
  await s.live()
  return { ...s, model: async () => (await s.view()).model, say: (id: string, text: string, model?: string) => s.api('agent/send', { id, text, ...(model ? { model } : {}) }),
    onMac: () => s.until('back on the Mac', async () => s.rakazo.model === null && (await s.view()).model?.now === null) }
}

test('what the owner can choose: the accounts\' own models or his list, and nothing when the Mac\'s model is not the main one', async t => {
  const s = await modelLab(t)
  assert.deepEqual(await s.until('models', s.model), { here: 'Qwen 4', now: null, once: false,
    choices: [{ id: OPUS, name: 'Opus 5.6', by: 'Anthropic' }, { id: SOL, name: 'GPT-6.2 Sol', by: 'OpenAI' }] })
  // An account that is not connected and a model nobody knows are left out.
  await writeFile(join(s.files, 'agent-models.json'), JSON.stringify([OPUS, 'openai-codex/gpt-6.2-astra', 'xai/grok-9', 'anthropic/gone']), { mode: 0o600 })
  await s.restart(); await s.live()
  assert.deepEqual((await s.until('models', s.model)).choices.map((c: any) => c.name), ['Opus 5.6', 'GPT-6.2 Astra'])
  s.rakazo.main = { provider: 'anthropic', modelId: 'claude-opus-5-6' }
  await s.restart(); await s.live(); await s.until('asked', () => s.rakazo.calls.filter(c => c.path === 'models/list').length === 3); await delay(50)
  assert.equal(await s.model(), null)
})

test('a cloud model answers one message and the Mac\'s the next', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  assert.deepEqual((await s.say('cloudmsg1', 'think hard', OPUS)).json, { seq: 1 })
  const run = s.rakazo.runs.at(-1)!
  assert.equal(run.model, 'claude-opus-5-6')
  assert.deepEqual([(await s.model()).now.name, (await s.model()).once], ['Opus 5.6', true])
  await delay(80)
  assert.equal(s.rakazo.model?.id, 'claude-opus-5-6', 'as long as he writes')
  s.rakazo.text('bot', 'done', run.id); s.rakazo.end(run)
  await s.onMac()
  await s.say('localmsg1', 'and now?')
  assert.equal(s.rakazo.runs.at(-1)!.model, null)
  // Sending the first one again, as a phone does that missed the answer, starts nothing and leaves nothing on.
  s.rakazo.end(s.rakazo.runs.at(-1)!); await s.until('idle', async () => (await s.view()).mood === 'idle')
  const runs = s.rakazo.runs.length
  await s.say('cloudmsg1', 'think hard', OPUS)
  await s.onMac()
  assert.equal(s.rakazo.runs.length, runs)
})

test('an approval in between keeps the cloud model; a stopped or failed reply ends it', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  await s.say('cloudmsg1', 'send it', OPUS)
  const run = s.rakazo.runs.at(-1)!
  s.rakazo.say('bot', [{ kind: 'ask', status: 'pending', text: 'Send?', approvalEffectId: 'e1', actions: [{ id: 'allow', label: 'Send' }, { id: 'deny', label: 'No' }] }], run.id)
  run.status = 'waiting_input'; s.rakazo.emit('run.waiting_input', {}, run.id)
  await s.until('asks', async () => (await s.view()).mood === 'needs_you'); await delay(60)
  assert.equal(s.rakazo.model?.id, 'claude-opus-5-6')
  await s.api('agent/stop', {})
  await s.onMac()
  await s.say('cloudmsg2', 'again', SOL)
  s.rakazo.end(s.rakazo.runs.at(-1)!, 'failed', 'No credit')
  await s.onMac()
})

test('a daemon that stops during a cloud reply switches back after its restart, and not before the reply ended', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  await s.say('cloudmsg1', 'think hard', OPUS)
  await s.restart(); await s.live(); await delay(80)
  assert.equal(s.rakazo.model?.id, 'claude-opus-5-6')
  assert.equal((await s.until('models', s.model)).once, true)
  s.rakazo.end(s.rakazo.runs.at(-1)!)
  await s.onMac()
  assert.equal((await stat(join(s.files, 'agent-model-once.json'))).mode & 0o777, 0o600)
})

test('a model that cannot be set sends nothing, and one that cannot be switched back is tried again', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  s.rakazo.refusedModel = 'claude-opus-5-6'
  const before = s.rakazo.messages.length
  assert.deepEqual([(await s.say('cloudmsg1', 'secret plan', OPUS)).status, (await s.say('cloudmsg2', 'secret plan', 'xai/grok-9')).status], [422, 422])
  assert.equal(s.rakazo.messages.length, before)
  await s.onMac()
  s.rakazo.refusedModel = ''
  await s.say('cloudmsg3', 'think', OPUS)
  s.rakazo.broken.add('bots/update'); s.rakazo.end(s.rakazo.runs.at(-1)!)
  await s.until('tried', () => s.logged.some(l => l.includes('still on the cloud model')))
  assert.equal((await s.model()).now.name, 'Opus 5.6', 'the phone still says so')
  s.rakazo.broken.clear(); s.rakazo.text('bot', 'anything')
  await s.onMac()
})

test('an answer that was lost: the message is sent once and its reply still ends the cloud', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  s.rakazo.dropAfterSend = true
  assert.equal((await s.say('cloudmsg1', 'think hard', OPUS)).status, 503)
  assert.equal(s.rakazo.model?.id, 'claude-opus-5-6', 'it may be at work')
  assert.equal((await s.say('cloudmsg1', 'think hard', OPUS)).status, 200)
  assert.equal(s.rakazo.messages.filter(m => m.role === 'user').length, 1)
  s.rakazo.end(s.rakazo.runs.at(-1)!)
  await s.onMac()
})

test('while he works a message joins his reply and changes no model', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  await s.say('localmsg1', 'look at my notes')
  assert.equal((await s.say('cloudmsg1', 'and be quick', OPUS)).json.joined, true, 'the phone can say so')
  assert.equal(s.rakazo.model, null)
  assert.ok(!s.rakazo.calls.some(c => c.path === 'bots/update' && c.input.modelId))
})

test('staying in the cloud lasts until the owner switches back, and a choice made in Rakazo is shown and left alone', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  assert.equal((await s.api('agent/model', { model: OPUS })).status, 200)
  for (const id of ['staymsg01', 'staymsg02']) { await s.say(id, 'hello'); assert.equal(s.rakazo.runs.at(-1)!.model, 'claude-opus-5-6'); s.rakazo.end(s.rakazo.runs.at(-1)!); await s.until('idle', async () => (await s.view()).mood === 'idle') }
  assert.deepEqual([(await s.model()).now.name, (await s.model()).once], ['Opus 5.6', false])
  await s.api('agent/model', { model: null })
  await s.onMac()
  // During one cloud reply somebody picks another model in Rakazo.
  await s.say('cloudmsg1', 'think', OPUS)
  s.rakazo.model = { provider: 'xai', id: 'grok-9' }; s.rakazo.end(s.rakazo.runs.at(-1)!)
  await s.until('named', async () => { const m = await s.model(); return m?.now?.id === 'xai/grok-9' && !m.once })
  assert.equal(s.rakazo.model?.id, 'grok-9')
  assert.equal((await s.api('agent/model', { model: 'xai/grok-9' })).status, 422)
})

test('the checker is a cloud model for a cloud reply and the Mac\'s for the Mac\'s', async t => {
  const s = await modelLab(t); await s.until('models', s.model)
  const checker = (id: string | null) => s.until('checker ' + id, () => (s.rakazo.checker?.modelId ?? null) === id)
  await s.say('cloudmsg1', 'think', OPUS)
  assert.equal(s.rakazo.runs.at(-1)!.checker, 'claude-haiku-5-5', 'before he starts')
  s.rakazo.end(s.rakazo.runs.at(-1)!); await s.onMac(); await checker(null)
  await s.say('localmsg1', 'and now?'); assert.equal(s.rakazo.runs.at(-1)!.checker, null)
  s.rakazo.end(s.rakazo.runs.at(-1)!); await s.until('idle', async () => (await s.view()).mood === 'idle')
  // Until the owner switches back, from one provider to another, and over a restart.
  await s.api('agent/model', { model: OPUS }); await checker('claude-haiku-5-5')
  await s.api('agent/model', { model: SOL }); assert.deepEqual(s.rakazo.checker, { provider: 'openai-codex', modelId: 'gpt-6-luna' })
  await s.restart(); await s.live(); await s.until('models', s.model)
  await s.api('agent/model', { model: null }); await checker(null)
  // What could not be set does not hold up the message, and what could not be set back is tried again.
  s.rakazo.broken.add('models/setRole')
  assert.equal((await s.say('cloudmsg2', 'think', OPUS)).status, 200)
  s.rakazo.broken.clear(); s.rakazo.text('bot', 'hm'); await checker('claude-haiku-5-5')
  s.rakazo.broken.add('models/setRole'); s.rakazo.end(s.rakazo.runs.at(-1)!); await s.onMac()
  assert.equal(s.rakazo.checker?.modelId, 'claude-haiku-5-5')
  s.rakazo.broken.clear(); s.rakazo.text('bot', 'anything'); await checker(null)
})

test('the checker follows a model chosen before the daemon started, and one chosen in Rakazo stays', async t => {
  const s = await modelLab(t, r => { r.model = { provider: 'anthropic', id: 'claude-opus-5-6' } }); await s.until('models', s.model)
  await s.until('follows', () => s.rakazo.checker?.modelId === 'claude-haiku-5-5')
  s.rakazo.checker = { provider: 'xai', modelId: 'grok-9' }
  await s.api('agent/model', { model: SOL }); await s.api('agent/model', { model: null }); await delay(50)
  assert.deepEqual(s.rakazo.checker, { provider: 'xai', modelId: 'grok-9' })
})

test('a card the Mac\'s model closed in the wrong order, without its last line or without its actions is made drawable', () => {
  const f = '```', item = '{"id":"m1","ask":"Pick a \\"day\\" }]","from":"Dana"}'
  const head = `{"version":"1.0","createSurface":{"surfaceId":"m","catalogId":"pi.chat/v1","components":[{"id":"root","component":"MailReview","total":4,"items":[${item}],"left":[{"label":"Shops","count":1}]`
  const read = (text: string) => JSON.parse(/```a2ui\n(.*)\n```/.exec(mendCards(text))![1]).createSurface
  // As it wrote them on 2026-12-26.
  for (const end of [`}}]}\n${f}`, `}}]}${f}`, `}]}}${f}`, `}],"dataModel":{}}}${f}`, `\n${f}`, `}]}}\n${f}\n\nWant a draft?`]) {
    const s = read(`Two need you.\n\n${f}a2ui\n${head}${end}`)
    assert.equal(s.components[0].items[0].ask, 'Pick a "day" }]', end)
    assert.deepEqual([s.components.length, s.components[0].left.length, s.components[0].act.event.name], [1, 1, 'mail.act'], end)
  }
  assert.ok(mendCards(`Two need you.\n\n${f}a2ui\n${head}}}]}\n${f}\n\nWant a draft?`).endsWith(`\n${f}\n\nWant a draft?`), 'his words stay')
  // Everything else is left exactly as it is: sound cards, text, other fences, and what brackets alone cannot repair.
  const sound = `Here.\n\n${f}a2ui\n{"version":"1.0", "createSurface":{"surfaceId":"p","components":[{"id":"root","component":"Proof","title":"x"}]}}\n${f}\n`
  for (const same of [sound, 'plain', `${f}pi-ui\n{"type":"choice"}}\n${f}`, `${f}a2ui\n{"version":"1.0","createSurface":{"components":[{"id" "root"}]}}\n${f}`, `${f}a2ui\n{"a":"cut off in a word`]) assert.equal(mendCards(same), same)
  for (const { fence } of JSON.parse(readFileSync(new URL('../../protocol/src/test/resources/a2ui-golden/gallery.json', import.meta.url), 'utf8'))) { const text = `${f}a2ui\n${fence}\n${f}`; assert.equal(mendCards(text), text) }
})

test('a table with more rows than the app draws becomes several, and nothing is lost',()=>{
  const table=(n:number,more={})=>'Before.\n\n```pi-ui\n'+JSON.stringify({type:'comparison',title:'Bills',columns:['Amount'],rows:Array.from({length:n},(_,i)=>['r'+i,'$1']),...more})+'\n```\n\nAfter.'
  assert.equal(mendCards(table(40)),table(40))
  const out=mendCards(table(53,{note:'All of January'})), cards=[...out.matchAll(/```pi-ui\n(.*)\n```/g)].map(m=>JSON.parse(m[1]))
  assert.deepEqual(cards.map(c=>[c.title,c.rows.length,c.note]),[['Bills (1 of 2)',27,undefined],['Bills (2 of 2)',26,'All of January']])
  assert.deepEqual(cards.flatMap(c=>c.rows.map((r:string[])=>r[0])),Array.from({length:53},(_,i)=>'r'+i))
  assert.match(out,/^Before\.\n\n```[\s\S]*```\n\nAfter\.$/)
  for(const odd of ['```pi-ui\n{broken\n```','```pi-ui\n{"type":"steps","items":[]}\n```'])assert.equal(mendCards(odd),odd)
})

test('the actions of his cards are those that the app knows, and are put where it looks for them',async()=>{
  const catalog=await readFile(new URL('../../protocol/src/main/kotlin/app/pi/protocol/a2ui/PiChatCatalog.kt',import.meta.url),'utf8')
  for(const [name,actions] of Object.entries(CARD_ACTIONS))assert.deepEqual([...new RegExp(`Spec\\("${name}"[^\\n]*?actions = listOf\\(([^)]*)`).exec(catalog)![1].matchAll(/"([\w.]+)"/g)].map(m=>m[1]),actions,name)
  const act=(name:string,context={})=>({event:{name,context}})
  const card=(root:object)=>'```a2ui\n'+JSON.stringify({version:'1.0',createSurface:{surfaceId:'x',catalogId:'pi.chat/v1',components:[{id:'root',...root}]}})+'\n```'
  const mended=(root:object)=>{ const {id:_id,...rest}=JSON.parse(mendCards(card(root)).split('\n')[1]).createSurface.components[0]; return rest }
  assert.deepEqual(mended({component:'DayOut',title:'T',day:{use:act('day.use'),swap:act('day.swap',{a:1})}}),{component:'DayOut',title:'T',use:act('day.use'),swap:act('day.swap',{a:1})})
  // The whole name as the key, a group with something else in it, and an action that is there already.
  assert.deepEqual(mended({component:'Trip','trip.fix':act('trip.fix')}),{component:'Trip',fix:act('trip.fix')})
  assert.deepEqual(mended({component:'Watch',watch:{start:act('watch.start'),note:'x'}}),{component:'Watch',watch:{note:'x'},start:act('watch.start')})
  assert.deepEqual(mended({component:'DayOut',use:act('day.use',{mine:1}),day:{use:act('day.use')}}),{component:'DayOut',use:act('day.use',{mine:1})})
  // What is right, unknown or of another kind stays word for word.
  for(const root of [{component:'DayOut',use:act('day.use')},{component:'DayOut',day:{use:act('mail.act')}},{component:'Column',go:{use:act('day.use')}}])assert.equal(mendCards(card(root)),card(root))
})
