import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createHash, randomBytes } from 'node:crypto'
import { request as httpRequest } from 'node:http'
import { mkdir, mkdtemp, readFile, readdir, realpath, rm, stat } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { basename, dirname, join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'
import { attachmentName } from '../src/attachments.ts'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'

async function daemon(t: { after: (fn: () => unknown) => void }, maxAttachmentBytes = 4 * 1024 * 1024) {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-attach-')))
  for (const d of ['code', 'agent', 'knowledge']) await mkdir(join(root, d))
  const attachmentsRoot = join(root, 'attachments')
  const config = schema.parse({ codeRoot: join(root, 'code'), agentDir: join(root, 'agent'), knowledgeRoot: join(root, 'knowledge'), attachmentsRoot, maxAttachmentBytes, watchedProjects: [], bearerToken: randomBytes(32).toString('hex') })
  const app = await buildServer(config)
  const base = await app.listen({ host: '127.0.0.1', port: 0 })
  t.after(async () => { await app.close(); await rm(root, { recursive: true, force: true }) })
  const headers = { authorization: 'Bearer ' + config.bearerToken, 'content-type': 'application/octet-stream' }
  const upload = (name: string, body: Uint8Array, h: Record<string, string> = headers) =>
    fetch(base + '/api/v1/attachments?name=' + encodeURIComponent(name), { method: 'POST', headers: h, body: body as any })
  const stored = () => readdir(attachmentsRoot).catch(() => [] as string[])
  return { base, headers, upload, stored, attachmentsRoot }
}

test('an upload arrives whole, private, outside projects, and never replaces another', async t => {
  const { upload, base, headers, stored, attachmentsRoot } = await daemon(t)
  const bytes = randomBytes(3_000_000)
  const one = await (await upload('My report (1).pdf', bytes)).json() as any
  const two = await (await upload('My report (1).pdf', Buffer.from('other'))).json() as any
  assert.equal(basename(one.path), 'My report (1).pdf')
  assert.ok(one.path.startsWith(attachmentsRoot + '/'))
  assert.deepEqual([one.size, one.sha256], [bytes.length, createHash('sha256').update(bytes).digest('hex')])
  assert.ok((await readFile(one.path)).equals(bytes))
  assert.notEqual(one.path, two.path)
  assert.equal(await readFile(two.path, 'utf8'), 'other')
  assert.equal((await stat(one.path)).mode & 0o777, 0o600)
  assert.equal((await stat(dirname(one.path))).mode & 0o777, 0o700)
  const empty = await (await upload('empty.txt', new Uint8Array())).json() as any
  assert.equal(empty.size, 0)
  assert.equal((await stat(empty.path)).size, 0)
  assert.equal((await fetch(base + '/api/v1/attachments/' + one.id, { method: 'DELETE', headers: { authorization: headers.authorization } })).status, 204)
  assert.ok(!(await stored()).includes(one.id))
  for (const id of ['..', '..%2F..%2Fcode', two.id + 'x']) assert.ok([400, 404].includes((await fetch(base + '/api/v1/attachments/' + id, { method: 'DELETE', headers: { authorization: headers.authorization } })).status), id)
  assert.equal(await readFile(two.path, 'utf8'), 'other')
})

test('refuses no token, too large, and the wrong kind of body, and leaves nothing behind', async t => {
  const { upload, base, headers, stored } = await daemon(t, 1000)
  assert.equal((await upload('a', Buffer.from('x'), { ...headers, authorization: 'Bearer no' })).status, 401)
  assert.equal((await upload('a', randomBytes(1001))).status, 413)
  // Without a declared length the limit is met while reading.
  const chunked = await fetch(base + '/api/v1/attachments?name=a', { method: 'POST', headers, duplex: 'half', body: new ReadableStream({ start(c) { for (let i = 0; i < 5; i++) c.enqueue(randomBytes(400)); c.close() } }) } as any).then(r => r.status, () => 413)
  assert.equal(chunked, 413)
  assert.equal((await upload('a', Buffer.from('{}'), { ...headers, 'content-type': 'application/json' })).status, 415)
  assert.equal((await fetch(base + '/api/v1/attachments', { method: 'POST', headers, body: 'x' })).status, 400)
  assert.deepEqual(await stored(), [])
  // Every other route keeps its small JSON-only body.
  assert.equal((await fetch(base + '/api/v1/sessions', { method: 'POST', headers, body: 'x' })).status, 415)
})

test('an upload cut off half way leaves nothing', async t => {
  const { base, headers, stored } = await daemon(t)
  const url = new URL(base + '/api/v1/attachments?name=half.zip')
  const req = httpRequest(url, { method: 'POST', headers: { ...headers, 'content-length': '1000000' } })
  req.on('error', () => {})
  req.write(randomBytes(200_000))
  for (let i = 0; i < 50 && !(await stored()).length; i++) await delay(20)
  assert.equal((await stored()).length, 1)
  req.destroy()
  for (let i = 0; i < 100 && (await stored()).length; i++) await delay(20)
  assert.deepEqual(await stored(), [])
})

test('names are reduced to a safe file name', () => {
  assert.equal(attachmentName('../../etc/passwd'), 'passwd')
  assert.equal(attachmentName('C:\\x\\notes.txt'), 'notes.txt')
  assert.equal(attachmentName('.partial'), 'partial')
  assert.equal(attachmentName('a\u0000b\nc\u202Egpj.exe'), 'a_b_c_gpj.exe')
  for (const raw of ['..', '...', '/', ' ', '\u0007'.slice(1)]) assert.equal(attachmentName(raw), 'attachment', JSON.stringify(raw))
  const long = attachmentName('文'.repeat(300) + '.pdf')
  assert.ok(Buffer.byteLength(long) <= 180 && long.endsWith('文.pdf'))
  assert.equal(attachmentName('报告 final.zip'), '报告 final.zip')
})
