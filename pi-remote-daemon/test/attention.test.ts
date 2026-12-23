import assert from 'node:assert/strict'
import { mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { AttentionTracker, attentionFile, chatId, clearAttention, judgeReply, putAttention, readAttention } from '../src/attention.ts'
import { studio } from './studio-harness.ts'

const f = '```'
const agent = (data: object) => ({ t: 'evt', name: 'agent', data })
const said = (text: string, stopReason = 'stop') => agent({ type: 'message_end', message: { role: 'assistant', stopReason, content: [{ type: 'text', text }] } })
const item = (id: string, at: number) => ({ id, kind: 'done' as const, at, name: null, text: '', workspaceId: 'repo:x', sessionFile: '/x' })

test('a reply that ends in a question or a card needs an answer; offers and rhetorical questions do not', () => {
  assert.deepEqual(judgeReply('## Done\n\nAll **tests** pass.'), { kind: 'done', text: 'Done' })
  assert.deepEqual(judgeReply('Two ways to do it.\n\nWhich one do you want?'), { kind: 'answer', text: 'Which one do you want?' })
  assert.equal(judgeReply('**要继续吗？**').kind, 'answer')
  assert.equal(judgeReply('Why did it fail? The clock was wrong.').kind, 'done')
  assert.equal(judgeReply(`Pick one.\n\n${f}pi-ui\n{"type":"choice","options":[]}\n${f}`).kind, 'answer')
  assert.equal(judgeReply(`Here.\n\n${f}pi-ui\n{"type":"comparison"}\n${f}`).kind, 'done')
  assert.equal(judgeReply(`Here.\n\n${f}bash\necho done?\n${f}`).kind, 'done')
  const surface = (name: string) => `Ready.\n\n${f}a2ui\n{"action":{"event":{"name":"${name}","context":{}}}}\n${f}`
  assert.deepEqual(judgeReply(surface('confirm.approve')), { kind: 'answer', text: 'Ready.' })
  assert.equal(judgeReply(surface('progress.proceed')).kind, 'done')
  assert.equal(judgeReply(surface('chat.archive')).kind, 'done')
  // A card cut off before its closing fence is still not prose.
  assert.equal(judgeReply(`Ready.\n\n${f}a2ui\n{"x":"?"}`).text, 'Ready.')
})

test('questions wait until answered, withdrawn or closed; turns count once settled', async () => {
  const log: string[] = []
  const t = new AttentionTracker({ changed: () => log.push('changed'), started: () => log.push('started'), finished: (kind, text) => log.push(kind + ':' + text) }, 40)
  t.host({ t: 'req', id: 'a', method: 'ui.confirm', params: { title: 'Send it?' } })
  t.host({ t: 'req', id: 'login', method: 'auth.prompt', params: {} })
  assert.equal(t.asking?.title, 'Send it?')
  t.client({ cmd: 'ui.respond', args: { id: 'a', value: true } })
  assert.equal(t.asking as unknown, null)
  t.host({ t: 'evt', name: 'ui.surface', data: { surfaceId: 's', blocked: 'Pick a branch' } })
  t.host({ t: 'evt', name: 'ui.surface', data: { surfaceId: 's', blocked: 'Pick a branch' } })
  assert.equal(t.asking?.title, 'Pick a branch')
  t.host({ t: 'evt', name: 'ui.close', data: { surfaceId: 's' } })
  assert.equal(t.asking as unknown, null)
  assert.deepEqual(log.splice(0), ['changed', 'changed', 'changed', 'changed'])

  // The next turn starts at once: only the last one is reported.
  t.host(agent({ type: 'agent_start' })); t.host(said('one')); t.host(agent({ type: 'agent_settled' }))
  t.host(agent({ type: 'agent_start' })); t.host(said('two')); t.host(agent({ type: 'agent_settled' }))
  await delay(90)
  assert.deepEqual(log.splice(0), ['started', 'started', 'done:two'])
  t.host(agent({ type: 'agent_start' })); t.host(said('', 'aborted')); t.host(agent({ type: 'agent_settled' }))
  await delay(90)
  assert.deepEqual(log.splice(0), ['started'])
  // A process that ends right after a turn still reports it, once.
  t.host(agent({ type: 'agent_start' })); t.host(said('last')); t.host(agent({ type: 'agent_settled' }))
  t.dispose()
  await delay(90)
  assert.deepEqual(log, ['started', 'done:last'])
})

test('the record keeps newer replies, survives damage and knows a chat by its file', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-attention-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  putAttention(dir, item('a', 10)); putAttention(dir, item('b', 20)); putAttention(dir, item('a', 30))
  assert.deepEqual(readAttention(dir).map(i => [i.id, i.at]), [['a', 30], ['b', 20]])
  clearAttention(dir, 'a', 10)
  assert.equal(readAttention(dir).length, 2)
  clearAttention(dir, 'a', 30)
  assert.deepEqual(readAttention(dir).map(i => i.id), ['b'])
  await writeFile(attentionFile(dir), '{')
  assert.deepEqual(readAttention(dir), [])
  putAttention(dir, item('c', 1))
  assert.equal(readAttention(dir).length, 1)
  assert.equal(chatId('/s/2026-12-23T10-00-00-000Z_01a2a000-0000-7000-8000-00000000000a.jsonl'), '01a2a000-0000-7000-8000-00000000000a')
  assert.equal(chatId(null), undefined)
})

test('a real host: replies, failures, dialogs, seen and answered', async t => {
  const s = await studio(t)
  await mkdir(join(s.agentDir, 'extensions'), { recursive: true })
  await writeFile(join(s.agentDir, 'extensions', 'ask.ts'), `export default (pi: any) => pi.registerCommand('ask', { handler: async (_a: any, ctx: any) => { await ctx.ui.confirm('Send the invoice?', 'To Ana') } })`)
  const w = await s.watch()
  const a = await s.open('repo:demo'), b = await s.open('repo:other')
  await a.turn('Tidy the notes')
  const [done] = await w.until(l => l.length === 1)
  assert.equal(done.kind, 'done'); assert.equal(done.name, 'Tidy the notes'); assert.equal(done.workspaceId, 'repo:demo')

  s.says('Shall I delete the old ones?')
  await b.turn('Look at the archive')
  const both = await w.until(l => l.length === 2)
  assert.equal(both[0].kind, 'answer'); assert.match(both[0].text, /delete the old ones\?$/)

  // Seen up to a moment before the reply keeps it; seen now clears only that chat.
  await s.api('attention/seen', { id: done.id, at: done.at - 1 })
  assert.equal((await s.api('attention')).json.items.length, 2)
  await s.api('attention/seen', { id: done.id, at: done.at })
  await w.until(l => l.length === 1 && l[0].id === both[0].id)

  // Answering starts a turn, which clears the chat before the next result is known.
  s.says(null); s.slow(600)
  const next = b.turn('Yes')
  await w.until(l => l.length === 0)
  await next; s.slow(0)
  await w.until(l => l[0]?.kind === 'done')

  s.fails(true)
  await a.turn('And again')
  const failed = (await w.until(l => l.some(i => i.kind === 'failed'))).find(i => i.kind === 'failed')
  assert.equal(failed.id, done.id); assert.match(failed.text, /no such model/)
  s.fails(false)

  a.send('chat.send', { message: '/ask' })
  const dialog = await a.wait(x => x.t === 'req' as any)
  const asked = await w.until(l => l.some(i => i.kind === 'question'))
  assert.equal(asked.find(i => i.kind === 'question').text, 'Send the invoice?')
  assert.equal(asked.filter(i => i.id === done.id).length, 1, 'one entry per chat')
  // Another client attaches from here on, as the app does when it opens this chat: it is asked too.
  const { headSeq } = (await s.api(`sessions/${a.id}/history?messages=0`)).json
  const again = await s.attach(a.id, headSeq)
  assert.deepEqual((await again.wait(x => x.t === 'req')).params, (dialog as any).params)
  assert.equal(again.frames.filter(x => x.t === 'req')[0].id, dialog.id)
  again.send('ui.respond', { id: dialog.id, value: true })
  await w.until(l => !l.some(i => i.kind === 'question'))
  // Answered: whoever attaches next is not asked.
  const later = await s.attach(a.id, (await s.api(`sessions/${a.id}/history?messages=0`)).json.headSeq)
  await delay(300)
  assert.equal(later.frames.filter(x => x.t === 'req').length, 0)
})
