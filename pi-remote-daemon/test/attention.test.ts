import assert from 'node:assert/strict'
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { setTimeout as delay } from 'node:timers/promises'
import { AttentionTracker, attentionFile, chatId, clearAttention, holdAttention, judgeReply, putAttention, readAttention, withHold } from '../src/attention.ts'
import { studio } from './studio-harness.ts'

const f = '```'
const agent = (data: object) => ({ t: 'evt', name: 'agent', data })
const said = (text: string, stopReason = 'stop') => agent({ type: 'message_end', message: { role: 'assistant', stopReason, content: [{ type: 'text', text }] } })
const item = (id: string, at: number) => ({ id, kind: 'done' as const, at, name: null, text: '', workspaceId: 'repo:x', sessionFile: '/x' })

test('a reply that ends in a question or a card needs an answer; offers and rhetorical questions do not', () => {
  assert.deepEqual(judgeReply('<!--more-->\nThe rest.'), { kind: 'done', text: 'The rest.' })
  assert.deepEqual(judgeReply('## Done\n\nAll **tests** pass.'), { kind: 'done', text: 'Done' })
  assert.deepEqual(judgeReply('Two ways to do it.\n\nWhich one do you want?'), { kind: 'answer', text: 'Which one do you want?' })
  assert.equal(judgeReply('**要继续吗？**').kind, 'answer')
  assert.equal(judgeReply('Why did it fail? The clock was wrong.').kind, 'done')
  assert.equal(judgeReply(`Pick one.\n\n${f}pi-ui\n{"type":"choice","options":[]}\n${f}`).kind, 'answer')
  assert.deepEqual(judgeReply(`All tests pass.\n\n${f}pi-ui\n{"type":"choice","title":"Push this to main?","options":[{"label":"Yes"},{"label":"No"}]}\n${f}`), { kind: 'answer', text: 'Push this to main?' })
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

test('a wait outlives looking and other turns, and an older daemon keeps the rest of the record', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-hold-'))
  t.after(() => rm(dir, { recursive: true, force: true }))
  const wait = (count: number) => ({ count, text: `${count} to check` }), now = () => readAttention(dir)[0]
  holdAttention(dir, item('a', 10), wait(4))
  assert.deepEqual([now().kind, now().text, now().at, now().hold], ['answer', '4 to check', 10, wait(4)])
  clearAttention(dir, 'a')
  holdAttention(dir, item('a', 99), wait(3))
  assert.deepEqual([now().at, now().hold], [10, wait(3)], 'the same occurrence, with fewer left')
  putAttention(dir, withHold({ ...item('a', 20), kind: 'failed', text: 'no such model' }, wait(3)))
  assert.equal(now().kind, 'failed')
  clearAttention(dir, 'a', 20)
  assert.deepEqual([now().kind, now().text, now().at], ['answer', '3 to check', 20], 'the failure was seen, the wait goes on')
  putAttention(dir, withHold(item('a', 30), wait(3)))
  assert.equal(now().text, '3 to check')
  holdAttention(dir, item('a', 40), null)
  assert.deepEqual(readAttention(dir), [])
  // What the previous release does with the file: its schema knows no hold.
  putAttention(dir, item('b', 1)); holdAttention(dir, item('a', 2), wait(2))
  const older = JSON.parse(await readFile(attentionFile(dir), 'utf8'))
  assert.ok(older.items.every((i: any) => ['answer', 'failed', 'done'].includes(i.kind)))
})

test('a real package holds its chat until it lets go', async t => {
  const s = await studio(t)
  await mkdir(join(s.agentDir, 'extensions'), { recursive: true })
  await writeFile(join(s.agentDir, 'extensions', 'hold.ts'), `export default (pi: any) => {
    pi.registerCommand('hold', { handler: async (a: any) => pi.events.emit('attention:hold', { id: 'x', count: Number(a), text: 'Check the release' }) })
    pi.registerCommand('let-go', { handler: async () => pi.events.emit('attention:release', { id: 'x' }) })
    pi.registerCommand('cards', { handler: async (_a: any, ctx: any) => { let c: any; pi.events.emit('signoff:client', { reply: (r: any) => (c = r) }); await ctx.ui.confirm(JSON.stringify(c), '') } })
  }`)
  const w = await s.watch()
  const a = await s.open('repo:demo')
  await a.turn('Install it')
  await w.until(l => l[0]?.kind === 'done')
  a.send('chat.send', { message: '/hold 4' })
  const [first] = await w.until(l => l[0]?.hold?.count === 4)
  assert.equal(first.kind, 'answer')
  await s.api('attention/seen', { id: first.id, at: first.at })
  await a.turn('Something else')
  await w.until(l => l[0]?.hold?.count === 4 && l[0].at > first.at)
  a.send('chat.send', { message: '/hold 1' })
  await w.until(l => l[0]?.hold?.count === 1)
  a.send('chat.send', { message: '/let-go' })
  await w.until(l => l.length === 0)
  a.send('chat.send', { message: '/cards' })
  assert.equal(((await a.wait(x => x.t === 'req' as any)) as any).params.title, '{"cards":["SignOff"]}')
})
