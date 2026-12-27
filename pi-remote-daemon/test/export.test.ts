// Export and import of a Mac chat (openspec export-import-mac-chats).
import assert from 'node:assert/strict'
import { readdir, writeFile, mkdir } from 'node:fs/promises'
import { join } from 'node:path'
import test from 'node:test'
import { studio } from './studio-harness.ts'

const hidden = async (dir: string) => (await readdir(dir, { recursive: true })).filter(f => f.includes('.export-'))

test('a chat is exported as Pi writes it, imported into the open project, and leaves nothing behind', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const chat = await s.open('repo:demo')
  assert.equal((await fetch(`${s.base}/api/v1/sessions/${chat.id}/export?format=html`, { headers: { authorization: s.headers.authorization } })).status, 422, 'an empty chat')
  await chat.turn('remember the word kestrel')
  const get = (query: string, id = chat.id, auth: object = { authorization: s.headers.authorization }) =>
    fetch(`${s.base}/api/v1/sessions/${id}/export?${query}`, { headers: { ...auth } })
  assert.equal((await get('format=html', chat.id, {})).status, 401)
  assert.equal((await get('format=pdf')).status, 400)
  assert.equal((await get('format=html', 'sess_none')).status, 404)
  const html = await get('format=html&theme=dark')
  assert.equal(html.status, 200)
  assert.match(await html.text(), /^<!DOCTYPE html>/i)
  const file = await (await get('format=jsonl')).text()
  const lines = file.trim().split('\n').map(l => JSON.parse(l))
  assert.equal(lines[0].type, 'session')
  assert.match(file, /kestrel/)
  assert.deepEqual(await hidden(s.agentDir), [])

  // The way back, as the phone does it: a file from another device, whose folder does not exist here.
  lines[0].cwd = '/nowhere/on/this/mac'
  const other = await s.open('repo:demo')
  await mkdir(join(s.agentDir, 'sent'))
  const sent = join(s.agentDir, 'sent', 'from-phone.jsonl')
  await writeFile(sent, lines.map(l => JSON.stringify(l)).join('\n') + '\n')
  assert.equal((await other.call('session.import', { path: sent })).error?.code, 'cwd_missing')
  const cwd = (await other.call('session.snapshot')).data.cwd
  const done = await other.call('session.import', { path: sent, cwd })
  assert.equal(done.ok, true, JSON.stringify(done.error))
  const now = (await other.call('session.snapshot', { messages: true })).data
  assert.equal(now.cwd, cwd)
  assert.match(JSON.stringify(now.messages), /kestrel/)
})
