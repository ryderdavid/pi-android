// The screen of the assistant's computer (openspec run-assistant-on-pi D4, D5): passes, control and the viewer.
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
  assert.equal(summary.chat.workspaceId, 'assistant')
  assert.equal(summary.chat.sessionId, (await lab.openAssistant()).id)
  assert.equal((await lab.api('agent/view')).status, 404, 'Rakazo is left alone')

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

  await writeFile(join(pc.root, 'assistant/control.json'), JSON.stringify({ until: Date.now() + 60_000 }))
  new AssistantScreen(FAKE, pc.root)
  assert.equal(await held(pc.root), 0)
  await until(async () => (await pc.ran()).includes('release'))
})
