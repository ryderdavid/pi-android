// Voice for the assistant's chat (openspec run-assistant-on-pi D13), against a fake ElevenLabs and a fake 1Password Connect.
import assert from 'node:assert/strict'
import { createServer, type IncomingMessage, type ServerResponse } from 'node:http'
import { chmod, mkdir, mkdtemp, readdir, readFile, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { test } from 'node:test'
import Fastify from 'fastify'
import { parts, registerVoice, spoken } from '../src/voice.ts'
import { studio } from './studio-harness.ts'

const KEY = 'sk_test_voice_key_0001', TOKEN = 'connect-token'
const until = async (done: () => unknown, ms = 5000) => { for (const end = Date.now() + ms; Date.now() < end; await delay(10)) if (done()) return; throw Error('timed out') }

async function fake(t: any, handle: (req: IncomingMessage, res: ServerResponse, body: Buffer) => unknown) {
  const server = createServer((req, res) => { const got: Buffer[] = []; req.on('data', d => got.push(d)); req.on('end', () => void handle(req, res, Buffer.concat(got))) })
  await new Promise<void>(r => server.listen(0, '127.0.0.1', r))
  t.after(() => { server.closeAllConnections(); server.close() })
  return 'http://127.0.0.1:' + (server.address() as any).port
}
const json = (res: ServerResponse, status: number, body: unknown) => { res.writeHead(status, { 'content-type': 'application/json' }); res.end(JSON.stringify(body)) }

async function lab(t: any, { over = {} as object, at = undefined as string | undefined } = {}) {
  const dir = at ?? await mkdtemp(join(tmpdir(), 'voice-'))
  if (!at) t.after(() => rm(dir, { recursive: true, force: true }))
  await mkdir(dir, { recursive: true, mode: 0o700 })
  const asked: { url: string, key: unknown, body: Buffer, cut: boolean }[] = [], vault = { reads: 0, key: KEY, up: true }
  let answer: (res: ServerResponse, n: number) => unknown = res => { res.writeHead(200); res.end(Buffer.alloc(4, 1)) }
  const connect = await fake(t, (req, res) => {
    vault.reads++
    if (!vault.up) return json(res, 500, {})
    if (req.headers.authorization !== 'Bearer ' + TOKEN) return json(res, 401, {})
    if (req.url === '/v1/vaults') return json(res, 200, [{ id: 'v0', name: 'Other' }, { id: 'v1', name: 'Lab' }])
    if (req.url === '/v1/vaults/v1/items') return json(res, 200, [{ id: 'i1', title: 'Voice' }])
    if (req.url === '/v1/vaults/v1/items/i1') return json(res, 200, { id: 'i1', fields: [{ id: 'f0', label: 'user' }, { id: 'f1', label: 'key', value: vault.key }] })
    json(res, 404, {})
  })
  const service = await fake(t, (req, res, body) => {
    const one = { url: req.url!, key: req.headers['xi-api-key'], body, cut: false }
    asked.push(one)
    res.on('close', () => { one.cut = !res.writableFinished })
    if (req.headers['xi-api-key'] !== vault.key) return json(res, 401, { detail: { type: 'authentication_error', code: 'invalid_api_key' } })
    return answer(res, asked.length)
  })
  await writeFile(join(dir, 'token'), TOKEN + '\n', { mode: 0o600 })
  const write = (more: object = {}) => writeFile(join(dir, 'voice.json'), JSON.stringify({ connect, tokenFile: join(dir, 'token'), vault: 'Lab', item: 'Voice', field: 'key',
    voiceId: 'voice1', monthlyCharacters: 1000, monthlySeconds: 60, baseUrl: service, ...over, ...more }), { mode: 0o600 })
  await write()
  const use = async () => JSON.parse(await readFile(join(dir, 'voice-usage.json'), 'utf8'))
  return { dir, asked, vault, write, use, answers: (next: typeof answer) => { answer = next } }
}
async function serve(t: any, dir: string) {
  const app = Fastify({ bodyLimit: 65536 })
  registerVoice(app, dir)
  const base = await app.listen({ host: '127.0.0.1', port: 0 })
  t.after(() => app.close())
  const speak = (text: string, signal?: AbortSignal) => fetch(base + '/api/v1/voice/speak', { method: 'POST', signal, headers: { 'content-type': 'application/json' }, body: JSON.stringify({ text }) })
  const hear = (sound: Buffer) => fetch(base + '/api/v1/voice/hear', { method: 'POST', headers: { 'content-type': 'application/octet-stream' }, body: new Uint8Array(sound) })
  const available = async () => (await (await fetch(base + '/api/v1/voice')).json() as any).available
  return { speak, hear, available }
}
const refused = async (r: Response) => [r.status, (await r.json() as any).error]

test('an answer is read as words: no card, code, table or link sign by sign', () => {
  assert.equal(spoken([
    '## Your **trip**', '', 'The train leaves at *9:10*, see [the timetable](https://rail.example/x?y=1) or https://rail.example/abc.', '',
    '```a2ui', '{"version":"1.0","createSurface":{"surfaceId":"s"}}', '```', '',
    '| Day | Price |', '|---|---:|', '| Mon | 20 |', '',
    'Run `npm test` in snake_case_dir [1] 🎉', '```ts', 'const a = 1', '```', '- [x] pack', '- buy <b>bread</b>',
  ].join('\n')), [
    'Your trip.', 'The train leaves at 9:10, see the timetable or a link.', 'There is a card in the chat.', 'There is a table in the chat.',
    'Run npm test in snake_case_dir', 'There is code in the chat.', 'pack.', 'buy bread.',
  ].join('\n'))
  assert.equal(spoken(Array.from({ length: 9 }, (_, n) => `${n + 1}. item ${n + 1}`).join('\n')), 'item 1.\nitem 2.\nitem 3.\nAnd 6 more in the chat.')
  assert.equal(spoken('```a2ui\n{}\n```\n\n```a2ui\n{}\n```'), 'There is a card in the chat.', 'said once')
  assert.equal(spoken('看这里：\n```a2ui\n{"half'), '看这里：\n聊天里有一张卡片。', 'an unfinished card')
  assert.equal(spoken('$$\nx^2\n$$\nSo 2 * 3 * 4 is 24, and a < b.'), 'There is a formula in the chat.\nSo 2 * 3 * 4 is 24, and a < b.')
  assert.equal(spoken('[laughs] Fine.'), 'laughs Fine.', 'no stage directions')
  assert.equal(spoken(' \n---\n'), '')
})

test('long answers are split where a sentence ends', () => {
  const text = 'This is a sentence. '.repeat(100).trim(), split = parts(text)
  assert.ok(split.length > 1 && split.every(p => p.length <= 800 && p.endsWith('sentence.')))
  assert.equal(split.join(' '), text)
  const hard = parts('😀'.repeat(900))
  assert.ok(hard.every(p => p.length <= 800 && !/^[\udc00-\udfff]|[\ud800-\udbff]$/.test(p)))
  assert.deepEqual(parts(''), [])
})

test('sound arrives while it is made, and the key is read once and never told', async t => {
  const own = await lab(t), phone = await serve(t, own.dir)
  assert.equal(await phone.available(), true)
  assert.equal(own.vault.reads, 0, 'the key is fetched when it is first needed')
  let finish = () => {}
  own.answers(res => { res.writeHead(200); res.write(Buffer.from([1, 2, 3, 4])); finish = () => res.end(Buffer.from([5, 6])) })
  const r = await phone.speak('Hello **there**.')
  assert.equal(r.status, 200)
  const reader = r.body!.getReader()
  assert.deepEqual([...(await reader.read()).value!], [1, 2, 3, 4], 'before the rest exists')
  finish()
  assert.deepEqual([...(await reader.read()).value!], [5, 6])
  assert.equal((await reader.read()).done, true)
  assert.equal(own.asked[0].url, '/v1/text-to-speech/voice1/stream?output_format=pcm_24000')
  assert.deepEqual(JSON.parse(String(own.asked[0].body)), { text: 'Hello there.', model_id: 'eleven_flash_v2_5' })
  assert.equal(own.asked[0].key, KEY)
  assert.equal((await own.use()).characters, 12)
  own.answers(res => res.end(Buffer.alloc(2)))
  await (await phone.speak('Again.')).arrayBuffer()
  assert.equal(own.vault.reads, 3, 'one reading: vault, item, key')
  assert.ok(![...r.headers].join().includes(KEY))
  assert.equal((await phone.speak('---')).status, 204, 'nothing to say')
})

test('a long answer is asked for in parts, joined without half samples', async t => {
  const own = await lab(t, { over: { monthlyCharacters: 5000 } }), phone = await serve(t, own.dir)
  own.answers((res, n) => res.end(Buffer.alloc(3, n)))
  const sound = Buffer.from(await (await phone.speak('This is a sentence. '.repeat(100))).arrayBuffer())
  assert.deepEqual([...sound], [1, 1, 1, 0, 2, 2, 2, 0, 3, 3, 3, 0])
  assert.equal(own.asked.length, 3)
})

test('stopping on the phone stops the service at once, and the rest is not paid for', async t => {
  const own = await lab(t, { over: { monthlyCharacters: 5000 } }), phone = await serve(t, own.dir)
  own.answers(res => { res.writeHead(200); res.write(Buffer.alloc(4)) })
  const stop = new AbortController(), r = await phone.speak('This is a sentence. '.repeat(100), stop.signal)
  await r.body!.getReader().read()
  stop.abort()
  await until(() => own.asked[0].cut)
  await delay(100)
  assert.equal(own.asked.length, 1)
  assert.ok((await own.use()).characters <= 800)
})

test('a recording becomes text, and nothing of it is kept or logged', async t => {
  const own = await lab(t), phone = await serve(t, own.dir), lines: string[] = []
  for (const name of ['log', 'warn', 'error'] as const) t.mock.method(console, name, (...a: unknown[]) => lines.push(a.join(' ')))
  own.answers(res => json(res, 200, { language_code: 'en', text: ' Buy milk. ', words: [] }))
  const sound = Buffer.alloc(16000 * 2 * 1.5, 'loud')
  const r = await phone.hear(sound)
  assert.deepEqual(await r.json(), { text: 'Buy milk.' })
  const sent = own.asked[0].body.toString('latin1')
  assert.equal(own.asked[0].url, '/v1/speech-to-text')
  for (const part of ['name="model_id"\r\n\r\nscribe_v3\r\n', 'name="file_format"\r\n\r\npcm_s16le_16\r\n', 'name="tag_audio_events"\r\n\r\nfalse\r\n', sound.toString('latin1')]) assert.ok(sent.includes(part))
  assert.equal((await own.use()).seconds, 2)
  assert.deepEqual((await readdir(own.dir)).sort(), ['token', 'voice-usage.json', 'voice.json'], 'no recording')
  own.answers(res => json(res, 500, { detail: { message: 'Buy milk.' } }))
  assert.deepEqual(await refused(await phone.hear(sound)), [503, 'unreachable'])
  assert.deepEqual(lines, ['voice: unreachable (500)'])
  assert.deepEqual(await (await phone.hear(Buffer.alloc(100))).json(), { text: '' }, 'a tap, not speech')
  // Too long: refused, or cut off while it is still being sent.
  assert.equal(await phone.hear(Buffer.alloc(126 * 32000)).then(r => r.status, () => 413), 413)
  assert.equal(own.asked.length, 2)
})

test('the month has a limit, counted before the request and across restarts', async t => {
  const own = await lab(t, { over: { monthlyCharacters: 10, monthlySeconds: 2 } }), phone = await serve(t, own.dir)
  own.answers(async res => { assert.equal((await own.use()).characters, 8, 'saved before the sound'); res.end() })
  await (await phone.speak('12345678')).arrayBuffer()
  const again = await serve(t, own.dir)
  assert.deepEqual(await refused(await again.speak('1234')), [429, 'limit'])
  own.answers(res => json(res, 200, { text: 'a' }))
  assert.equal((await again.hear(Buffer.alloc(64000))).status, 200)
  assert.deepEqual(await refused(await again.hear(Buffer.alloc(64000))), [429, 'limit'])
  assert.equal(own.asked.length, 2, 'refused here, not there')
  // A new month begins at zero. A count that cannot be read allows nothing.
  await writeFile(join(own.dir, 'voice-usage.json'), JSON.stringify({ month: '2020-01', characters: 10, seconds: 2 }))
  own.answers(res => res.end())
  assert.equal((await again.speak('1234')).status, 200)
  await writeFile(join(own.dir, 'voice-usage.json'), 'broken')
  assert.deepEqual(await refused(await again.speak('1')), [429, 'limit'])
})

test('what went wrong is told in few plain reasons', async t => {
  const own = await lab(t), phone = await serve(t, own.dir)
  t.mock.method(console, 'warn', () => {})
  const says = async (status: number, code: string) => { own.answers(res => json(res, status, { detail: { code } })); return refused(await phone.speak('Hello.')) }
  assert.deepEqual(await says(429, 'concurrent_limit_exceeded'), [503, 'busy'])
  assert.deepEqual(await says(402, 'insufficient_credits'), [429, 'limit'])
  assert.deepEqual(await says(401, 'quota_exceeded'), [429, 'limit'])
  assert.deepEqual(await says(404, 'voice_not_found'), [503, 'key'])
  assert.deepEqual(await says(503, ''), [503, 'unreachable'])
  assert.equal((await own.use()).characters, 0, 'what was refused is not counted')
  // The key was changed in the password manager: the refused one is forgotten, the next try reads the new one.
  own.answers(res => res.end())
  own.vault.key = 'sk_test_voice_key_0002'
  assert.deepEqual(await refused(await phone.speak('Hello.')), [503, 'key'])
  await (await phone.speak('Hello.')).arrayBuffer()
  assert.equal(own.asked.at(-1)!.key, 'sk_test_voice_key_0002')

  own.vault.up = false
  await own.write({ field: 'f1' })
  assert.deepEqual(await refused(await phone.speak('Hello.')), [503, 'unreachable'])
  own.vault.up = true
  assert.equal((await phone.speak('Hello.')).status, 200, 'a field by its id, after a failure')
  await own.write({ item: 'Gone' })
  assert.deepEqual(await refused(await phone.speak('Hello.')), [503, 'key'])
  await own.write(); await chmod(join(own.dir, 'token'), 0o644); await own.write({ item: 'i1' })
  assert.deepEqual(await refused(await (await serve(t, own.dir)).speak('Hello.')), [503, 'key'], 'a token others can read')
})

test('without its file there is no voice, and a wrong file is no voice either', async t => {
  const own = await lab(t), phone = await serve(t, own.dir)
  t.mock.method(console, 'warn', () => {})
  await chmod(join(own.dir, 'voice.json'), 0o644)
  assert.equal(await phone.available(), false)
  await chmod(join(own.dir, 'voice.json'), 0o600)
  await own.write({ baseUrl: 'http://192.0.2.1' })
  assert.equal(await phone.available(), false, 'the key goes to ElevenLabs or stays on this Mac')
  await rm(join(own.dir, 'voice.json'))
  assert.equal(await phone.available(), false)
  assert.deepEqual(await refused(await phone.speak('Hello.')), [404, 'off'])
  assert.deepEqual(await refused(await phone.hear(Buffer.alloc(64000))), [404, 'off'])
  assert.equal(own.asked.length + own.vault.reads, 0)
})

test('the daemon serves it', async t => {
  const pi = await studio(t)
  assert.deepEqual((await pi.api('voice')).json, { available: false })
  await lab(t, { at: join(pi.agentDir, 'agent-link') })
  assert.deepEqual((await pi.api('voice')).json, { available: true })
})
