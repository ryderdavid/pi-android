// The screen of the assistant's computer (openspec run-assistant-on-pi D4, D5): passes, control and the viewer.
import { shim } from '../src/screen-page.ts'
import assert from 'node:assert/strict'
import { mkdtemp, readFile, rm, writeFile, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import { WebSocket, WebSocketServer } from 'ws'
import { AssistantScreen, ScreenRefused } from '../src/assistant-screen.ts'
import { studio } from './studio-harness.ts'

const FAKE = join(import.meta.dirname, 'fixtures/fake-screen.mjs')
const COMPUTER = "export default pi => pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))"
const TIMES = { pauses: [0, 50, 50], steadyMs: 60_000, readyMs: 15_000, lockMs: 100 }
const until = async (done: () => unknown | Promise<unknown>, what = '', ms = 10_000) => { for (const end = Date.now() + ms; Date.now() < end; await delay(25)) { const v = await done(); if (v) return v as any } throw Error('timed out ' + what) }

async function computer(t: any) {
  const root = await mkdtemp(join(tmpdir(), 'screen-')), log = join(root, 'log')
  const server = new WebSocketServer({ port: 0, host: '127.0.0.1' }), asked: string[] = []
  server.on('connection', (socket, req) => { asked.push(req.url!); socket.send('hello'); socket.on('message', d => socket.send('echo ' + d)) })
  await new Promise(r => server.on('listening', r))
  process.env.SCREEN_LOG = log; process.env.SCREEN_PORT = String((server.address() as any).port)
  await writeFile(log, '')
  t.after(async () => { for (const c of server.clients) c.terminate(); server.close(); await rm(root, { recursive: true, force: true }) })
  return { root, asked, ran: async () => (await readFile(log, 'utf8')).trim().split('\n').filter(Boolean) }
}
const held = async (dir: string) => JSON.parse(await readFile(join(dir, 'assistant/control.json'), 'utf8')).until

test('the phone watches, takes over, types and gives back, with nothing but the passes it was given', async t => {
  const pc = await computer(t)
  const lab = await studio(t, { assistant: { times: TIMES, extension: COMPUTER, screen: FAKE } } as any)
  const summary = (await lab.api('agent')).json.agent
  assert.equal(summary.id, 'assistant')
  assert.equal(summary.chat, undefined, 'he is no chat to open')
  const view = await until(async () => (await lab.api('agent/view')).json, 'his screen')
  assert.deepEqual([view.id, view.screen], ['assistant', true])

  assert.equal((await lab.api('agent/computer')).json.state, 'running')
  const { url } = (await lab.api('agent/computer/screen', {})).json
  // The exact form the app accepts (AgentScreenPage.base).
  const base = /^(http:\/\/[^/?#]+\/novnc\/session\/view\/[^/?#]+\/)embed\.html\?view_only=true$/.exec(url)?.[1]
  assert.ok(base, url)
  assert.ok(!url.includes('computer-view-name'), 'what the computer calls its screen stays here')
  const page = await fetch(url)
  assert.equal(page.status, 200)
  assert.match(await page.text(), /rakazoScreen/)
  assert.match(page.headers.get('content-security-policy')!, /sandbox allow-scripts/)
  assert.equal((await fetch(base + 'core/rfb.js')).headers.get('access-control-allow-origin'), '*')
  for (const bad of [base + 'secret.txt', base + '../../../../api/v1/health', base.replace('/view/', '/control/') + 'embed.html', base.slice(0, -2) + '/embed.html'])
    assert.ok([401, 404].includes((await fetch(bad)).status), bad)

  const connect = async (at: string) => {
    const socket = new WebSocket(at.replace('http', 'ws') + 'websockify', ['binary']), got: string[] = []
    let closed = 0
    socket.on('message', d => got.push(String(d))); socket.on('close', c => { closed = c }); socket.on('error', () => {})
    return { socket, got, closed: () => closed }
  }
  const watching = await connect(base)
  await until(() => watching.got.includes('hello'), 'picture')
  assert.equal(pc.asked[0], '/websockify?token=computer-view-name')
  watching.socket.send('x')
  await until(() => watching.got.includes('echo x'))

  const { leaseId } = (await lab.api('agent/computer/take', {})).json
  assert.ok(await held(lab.assistantDir) > Date.now() + 60_000, 'the assistant waits')
  const driving = (await lab.api('agent/computer/screen', { leaseId })).json.url as string
  assert.match(driving, /\/control\/.*view_only=false$/)
  const hands = await connect(driving.replace(/embed\.html.*/, ''))
  await until(() => hands.got.includes('hello'))
  const name = (await pc.ran()).find(l => l.startsWith('control '))!.split(' ')[1]
  assert.equal(pc.asked[1], '/websockify?token=' + name)
  assert.equal((await lab.api('agent/computer/keep', { leaseId, used: true })).status, 200)
  assert.equal((await lab.api('agent/computer/keep', { leaseId: 'other' })).status, 422)
  assert.equal((await lab.api('agent/computer/give', { leaseId })).status, 200)
  await until(() => hands.closed() === 4001, 'control cut')
  assert.equal(await held(lab.assistantDir), 0)
  assert.ok((await pc.ran()).includes('release ' + name))
  assert.equal((await fetch(driving)).status, 404)
  assert.equal(watching.closed(), 0, 'watching goes on')
  assert.equal((await lab.api('agent/computer/screen', { leaseId })).status, 422)
})

test('closing his screen leaves his request for help open; Done and Skip answer it', async t => {
  await computer(t)
  const HELP = `export default pi => {
    pi.on('session_start', (_e, ctx) => ctx.ui.setStatus('computer', 'own computer'))
    pi.registerTool({ name: 'ask_for_help', label: 'h', description: 'h', parameters: { type: 'object', properties: {} },
      execute: async (_id, _p, signal, _u, ctx) => ({ content: [{ type: 'text', text: 'heard ' + await ctx.ui.select('Help on his screen: the puzzle', ["I'm done", 'Skip'], { signal }) }], details: {} }) })
  }`
  const lab = await studio(t, { assistant: { times: TIMES, extension: HELP, screen: FAKE } } as any)
  lab.scripts(r => { const last = r.messages.at(-1); return last.role === 'tool' ? { text: JSON.stringify(last.content) } : { tool: { name: 'ask_for_help', args: {} } } })
  const view = async () => (await lab.api('agent/view')).json
  await until(async () => (await view())?.link === 'live', 'live')
  for (const [reason, heard, at] of [['done', "heard I'm done", 1], ['skipped', 'heard Skip', 2]] as const) {
    assert.equal((await lab.api('agent/send', { id: 'help-message-' + at, text: 'Go ' + at })).status, 200)
    const [card] = await until(async () => { const v = await view(); return v.waiting.length ? v.waiting : null }, 'asks')
    assert.equal((await view()).driving !== null, true, 'his screen is offered while he waits')
    let { leaseId } = (await lab.api('agent/computer/take', {})).json
    assert.equal((await lab.api('agent/computer/give', { leaseId })).status, 200)
    assert.equal((await view()).waiting.length, 1, 'only closed')
    leaseId = (await lab.api('agent/computer/take', {})).json.leaseId
    assert.equal((await lab.api('agent/computer/give', { leaseId, answer: { reason, runId: 'another' } })).status, 422)
    assert.equal((await view()).waiting.length, 1, 'an answer to something else')
    leaseId = (await lab.api('agent/computer/take', {})).json.leaseId
    assert.equal((await lab.api('agent/computer/give', { leaseId, answer: { reason, runId: card.runId } })).status, 200)
    await until(async () => JSON.stringify((await view()).messages).includes(heard) && (await view()).mood !== 'working', heard)
    assert.equal((await view()).waiting.length, 0)
    assert.equal((await view()).driving, null, 'no trailing preview after the turn')
  }
})

test('control ends by itself when the phone is gone, moves to a second device, and is cleaned up after a killed daemon', async t => {
  const pc = await computer(t)
  const screen = new AssistantScreen(FAKE, pc.root, 400)
  const first = await screen.take()
  await delay(250); screen.keep(first); await delay(250); screen.keep(first)
  const second = await screen.take()
  assert.throws(() => screen.keep(first), ScreenRefused)
  await until(async () => await held(pc.root) === 0, 'ended')
  assert.throws(() => screen.keep(second), ScreenRefused)
  assert.equal((await pc.ran()).filter(l => l.startsWith('release ')).length, 2)
  // A give that comes too late is refused and changes nothing.
  await assert.rejects(screen.give(second), ScreenRefused)

  // During an update two daemons know the same control: he keeps it through the newer one, which also ends it.
  const newer = new AssistantScreen(FAKE, pc.root, 400), releases = async () => (await pc.ran()).filter(l => l.startsWith('release ')).length
  const third = await screen.take(), before = await releases()
  assert.equal((await newer.status()).leaseId, third); newer.keep(third) // The phone asks the newer one before it looks after him.
  await screen.keep(third)
  newer.recover()
  for (let i = 0; i < 4; i++) { await delay(200); newer.keep(third) }
  await screen.close()
  assert.equal((await newer.status()).leaseId, third); assert.equal(await releases(), before, 'the older one left it alone')
  await newer.give(third)
  assert.equal(await releases(), before + 1); assert.equal(await held(pc.root), 0)
  assert.throws(() => screen.keep(third), ScreenRefused)

  await writeFile(join(pc.root, 'assistant/control.json'), JSON.stringify({ until: Date.now() + 60_000 }))
  const next = new AssistantScreen(FAKE, pc.root)
  assert.notEqual(await held(pc.root), 0, 'the daemon before it may still have the owner on his screen')
  next.recover()
  assert.equal(await held(pc.root), 0)
  await until(async () => (await pc.ran()).includes('release'))
})

test('the page is called his screen, whoever wrote it', () => {
  const page = shim('<html><head><title>Rakazo computer</title></head><body></body></html>', true)
  assert.match(page, /<title>His screen<\/title>/); assert.doesNotMatch(page, /Rakazo computer/)
})
