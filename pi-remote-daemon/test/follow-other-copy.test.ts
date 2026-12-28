// A chat that another Pi process works in, open on the phone (openspec follow-other-copy).
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { existsSync, readFileSync } from 'node:fs'
import { readFile, writeFile } from 'node:fs/promises'
import { homedir } from 'node:os'
import { join } from 'node:path'
import test from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { piInstall } from '../src/pi-install.ts'
import { studio } from './studio-harness.ts'

type Studio = Awaited<ReturnType<typeof studio>>
async function use(s: Studio, extension: string) {
  const file = join(s.agentDir, 'settings.json')
  await writeFile(file, JSON.stringify({ ...JSON.parse(await readFile(file, 'utf8')), extensions: [extension] }))
}
const session = async (s: Studio, id: string) => (await s.api('sessions', undefined, 'GET', { 'x-pi-daemon': '1' })).json.sessions.find((x: any) => x.sessionId === id)

test('a followed turn reaches the phone, but is not a turn of its session', { timeout: 60000 }, async t => {
  const s = await studio(t)
  const extension = join(s.root, 'follow.mjs')
  await writeFile(extension, `export default pi => {
    let sink
    pi.on('session_start', () => pi.events.emit('chat-follow', { start: x => { sink = x; return { working: () => null, tools: () => [], view: () => null } } }))
    pi.registerCommand('other', { handler: async what => {
      if (what === 'starts') return sink.event({ type: 'agent_start' })
      sink.event({ type: 'message_end', message: { role: 'assistant', content: [{ type: 'text', text: 'Shall I?' }], stopReason: 'stop' } })
      sink.event({ type: 'agent_settled' })
    } })
  }`)
  await use(s, extension)
  const attention = await s.watch()
  const chat = await s.open('repo:demo')
  await chat.turn('hello')
  await attention.until(items => items.length === 1)
  const before = JSON.stringify(attention.lists.at(-1))
  await chat.call('chat.send', { message: '/other starts' })
  await chat.wait(f => f.name === 'agent' && f.data.type === 'agent_start' && f.data.followed)
  assert.equal((await session(s, chat.id)).running, false)
  await chat.call('chat.send', { message: '/other ends' })
  await chat.wait(f => f.name === 'agent' && f.data.type === 'agent_settled' && f.data.followed)
  await delay(700) // attentionSettleMs is 300 here
  assert.equal(JSON.stringify(attention.lists.at(-1)), before)
})

/** The package itself, where it is checked out. */
const PACKAGE = process.env.PI_TURN_LOCK ?? join(homedir(), 'Code/pi-studio-extensions/packages/pi-turn-lock')
const canFollow = existsSync(join(PACKAGE, 'src/follow.ts'))

test('the phone sees desktop Pi write, refuses to join in, and takes over with the same messages', { timeout: 120000, skip: canFollow ? false : 'pi-turn-lock is not here' }, async t => {
  const s = await studio(t)
  await use(s, join(PACKAGE, 'extensions/index.ts'))
  const chat = await s.open('repo:demo')
  await chat.turn('from the phone')
  const file: string = (await chat.call('session.snapshot')).data.sessionFile
  await delay(1800) // the lock outlives a run by a moment

  // Desktop Pi, without its terminal.
  const { dir } = piInstall(s.config)
  const cli = join(dir, JSON.parse(readFileSync(join(dir, 'package.json'), 'utf8')).bin.pi)
  const env = Object.fromEntries(Object.entries(process.env).filter(([k]) => !k.startsWith('PI_')))
  const desktop = spawn(process.execPath, [cli, '--mode', 'rpc', '--session', file], { cwd: join(s.code, 'demo'),
    env: { ...env, PI_CODING_AGENT_DIR: s.agentDir, PI_OFFLINE: '1', PI_SKIP_VERSION_CHECK: '1' }, stdio: ['pipe', 'pipe', 'ignore'] })
  t.after(() => desktop.kill())
  let out = ''
  desktop.stdout.on('data', c => out += c)
  const type = (message: string) => desktop.stdin.write(JSON.stringify({ id: 'x', type: 'prompt', message }) + '\n')

  s.scripts(request => JSON.stringify(request.messages.at(-1)).includes('from the desk') ? { text: 'Half of it', slowMs: 4000, tool: { name: 'bash', args: { command: 'echo desk-output' } } } : null)
  const from = chat.frames.length
  type('from the desk')
  const followed = () => chat.frames.slice(from).filter(f => f.name === 'agent' && f.data?.followed).map(f => f.data)
  await chat.wait(f => f.name === 'agent' && f.data?.followed && f.data.assistantMessageEvent?.delta === 'Half of it', from)
  assert.ok(!followed().some(e => e.type === 'message_end' && e.message.role === 'assistant'), 'while it is being written')
  assert.equal((await chat.call('session.snapshot')).data.isStreaming, true)
  assert.equal((await session(s, chat.id)).running, false)
  // Not a way in.
  assert.equal((await chat.call('chat.send', { message: 'me too', behavior: 'steer' })).data.disposition, 'handled')

  // Closing and opening the chat on the phone halfway: the page has what is finished, the rest comes.
  const snapshot = (await s.api(`sessions/${chat.id}/history?messages=0`)).json
  assert.equal(snapshot.state.isStreaming, true)
  const back = await s.attach(chat.id, snapshot.headSeq)
  await back.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled' && f.data.followed)
  const texts = (frames: any[]) => frames.filter(f => f.name === 'agent' && f.data?.type === 'message_end').map(f => f.data.message).filter(m => m.role === 'assistant').map(m => m.content.map((c: any) => c.text ?? c.name).join('|'))
  assert.deepEqual(texts(back.frames), ['Half of it|bash', 'done'])
  assert.ok(back.frames.some(f => f.data?.type === 'tool_execution_end' && JSON.stringify(f.data.result).includes('desk-output')))

  const ask = async (cmd: string, args: object) => {
    const n = back.frames.length
    back.send(cmd, args)
    for (const end = Date.now() + 10000; Date.now() < end; await delay(25)) { const f = back.frames.slice(n).find(x => x.t === 'res'); if (f) return f.data }
    throw Error('no answer: ' + cmd)
  }
  const roles = async () => (await ask('session.entries', { branchOnly: true, limit: 50 })).entries.filter((e: any) => e.type === 'message' && e.message.role !== 'system').map((e: any) => e.message.role).join()
  const all = 'user,assistant,user,assistant,toolResult,assistant'
  assert.equal(await roles(), all, 'read from the file')
  // The refused message brings the question once desktop Pi is idle.
  const question = await back.wait(f => f.t === 'req' && f.method === 'ui.confirm')
  assert.match(question.params.message, /Continue here instead\?/)
  await ask('ui.respond', { id: question.id, value: true })
  await back.wait(f => f.name === 'session.reloaded')
  assert.equal(await roles(), all)
  s.scripts(null)
  back.send('chat.send', { message: 'back on the phone' })
  await back.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled' && !f.data.followed)
  assert.equal(await roles(), all + ',user,assistant')
  assert.ok(!(await readFile(file, 'utf8')).includes('me too'), out.slice(-500))
})
