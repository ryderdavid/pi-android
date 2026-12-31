// openspec chat-cards: finding a chat by words, and what the Mac says of the chats on a card.
import assert from 'node:assert/strict'
import { mkdir, mkdtemp, rm, stat, utimes, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { chatId } from '../src/attention.ts'
import { lastWords } from '../src/chat-cards.ts'
import { chatFilesOf, findChats, passage, wordsOf } from '../src/chat-find.ts'
import { studio } from './studio-harness.ts'

const say = (role: string, ...text: string[]) => ({ type: 'message', id: 'x', parentId: null, message: { role, content: text.map(t => ({ type: 'text', text: t })) } })
async function chats(t: any, all: Record<string, object[]>) {
  const root = await mkdtemp(join(tmpdir(), 'pi-find-'))
  t.after(() => rm(root, { recursive: true, force: true }))
  await mkdir(join(root, '--app--'))
  let day = 1
  for (const [id, entries] of Object.entries(all)) {
    const file = join(root, '--app--', `2026-12-01T00-00-00-000Z_${id}.jsonl`)
    await writeFile(file, [{ type: 'session', id, cwd: '/app' }, ...entries].map(e => JSON.stringify(e)).join('\n') + '\n')
    await utimes(file, day, day++)
  }
  return { root, ids: async (query: string, limit = 9) => (await findChats({ roots: [root], words: wordsOf(query), limit })).map(c => c.id) }
}

test('the chat that holds most of the words comes first, then the one that is named so', async t => {
  const { root, ids } = await chats(t, {
    'aaaaaaaa-1': [say('user', 'The tide table is wrong on Sundays')],
    'bbbbbbbb-1': [say('user', 'Please look at this'), say('assistant', 'The tide table looks right to me.')],
    'cccccccc-1': [say('user', 'Hello'), { type: 'session_info', id: 'n', name: 'Harbour' }, { type: 'session_info', id: 'n', name: 'Tide table colours' }],
    'dddddddd-1': [say('user', 'Only the tide')],
    'eeeeeeee-1': [say('toolResult', 'tide table'), say('user', 'Something else')],
  })
  assert.deepEqual(await ids('Which chat has the tide table?'), ['cccccccc-1', 'aaaaaaaa-1', 'bbbbbbbb-1', 'dddddddd-1'], 'what a tool printed does not count')
  assert.deepEqual(await ids('tide sundays'), ['aaaaaaaa-1', 'cccccccc-1', 'dddddddd-1', 'bbbbbbbb-1'])
  assert.deepEqual(await ids('harbour'), [], 'an earlier name is no name')
  assert.deepEqual(await ids('zebra'), [])
  assert.deepEqual(await ids('', 2), ['eeeeeeee-1', 'dddddddd-1'], 'without words: the newest')
  const files = await chatFilesOf([root], ['bbbbbbbb-1', 'nothere-99'])
  assert.deepEqual([...files.keys()], ['bbbbbbbb-1'])
  assert.equal(chatId(files.get('bbbbbbbb-1')), 'bbbbbbbb-1')
  // One card looks for a chat that is gone, again and again, while another one asks for one that is there.
  const both = await Promise.all([...Array(40)].map((_, i) => chatFilesOf([root], i % 2 ? ['nothere-99'] : ['aaaaaaaa-1', 'bbbbbbbb-1'])))
  assert.deepEqual([...new Set(both.map(m => m.size))].sort(), [0, 2], 'nobody sees half a list')
})

test('words and passages', () => {
  assert.deepEqual(wordsOf('Which session has the tide-table.kt, about 潮?'), ['tide-table.kt', '潮'])
  assert.deepEqual(wordsOf('the and'), ['the', 'and'], 'nothing else to go by')
  const long = 'a '.repeat(300) + 'tide ' + 'b '.repeat(300)
  assert.match(passage(long, ['tide']), /^…[\s\S]*tide[\s\S]*…$/)
  assert.equal(passage('short tide', ['tide']), 'short tide')
})

test('the last thing Pi said, read again when the chat goes on', async t => {
  const { root } = await chats(t, { 'aaaaaaaa-1': [say('user', 'Hi'), say('assistant', 'First.'), say('assistant', '```a2ui\n{}\n```\nIt is **done**.\n\nMore of it.'), say('toolResult', 'x')] })
  const file = (await chatFilesOf([root], ['aaaaaaaa-1'])).get('aaaaaaaa-1')!
  assert.equal(await lastWords(file), 'It is done.')
  await writeFile(file, JSON.stringify(say('assistant', 'Shall I go on?')) + '\n', { flag: 'a' })
  assert.equal(await lastWords(file), 'Shall I go on?')
  assert.equal(await lastWords(file + 'x'), '')
})

test('real hosts: Pi finds a chat, and its card says how that chat is doing', { timeout: 90000 }, async t => {
  const s = await studio(t)
  const wanted = await s.open('repo:demo'); s.says('The tide table is mended.'); await wanted.turn('The tide table is wrong on Sundays')
  await wanted.call('session.name', { name: 'Tide table' })
  s.says(null)
  const id = chatId((await s.api('sessions')).json.sessions.find((x: any) => x.sessionId === wanted.id).sessionFile)!
  const asking = await s.open('repo:other')
  let answer = ''
  s.scripts((r: any) => {
    const last = r.messages.at(-1)
    if (last.role === 'tool') { answer = typeof last.content === 'string' ? last.content : last.content.map((c: any) => c.text).join(''); return { text: 'Here it is.' } }
    return JSON.stringify(last.content).includes('where was') ? { tool: { name: 'find_chat', args: { query: 'tide table' } } } : null
  })
  await asking.turn('where was the tide table?')
  s.scripts(null)
  const [first] = answer.split('\n').map(l => { try { return JSON.parse(l) } catch { return null } })
  assert.equal(first.id, id, answer); assert.equal(first.name, 'Tide table'); assert.equal(first.project, 'demo')
  assert.ok(!answer.includes('where was'), 'the chat that asks is left out')
  assert.ok(answer.includes(`"component":"Chats","ids":["${id}"]`), 'with its card')

  const load = async (...ids: string[]) => { const r = await asking.call('a2ui.call', { surfaceId: 's', callId: 'c' + Math.random(), name: 'chatsLoad', args: { ids } }); assert.equal(r.ok, true, JSON.stringify(r)); return r.data.agentFunctionResponse.value.chats }
  const [chat, gone] = await load(id, 'nothere-99')
  assert.deepEqual([chat.name, chat.workspaceId, chat.state, chat.note, chat.attention?.kind], ['Tide table', 'repo:demo', 'idle', 'done. The tide table is mended.', 'done'])
  assert.ok((await stat(chat.file)).isFile()); assert.ok(Number.isInteger(chat.activeAt),'the app reads whole numbers')
  assert.deepEqual(gone, { id: 'nothere-99', gone: true })

  s.slow(1500)
  const going = wanted.turn('and Mondays?')
  await wanted.wait(f => f.name === 'agent' && f.data?.type === 'agent_start', wanted.frames.length)
  assert.equal((await load(id))[0].state, 'working')
  await going
})
