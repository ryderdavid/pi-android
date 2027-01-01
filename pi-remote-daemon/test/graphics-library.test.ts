// openspec graphics-library 1: what he liked and did not like is kept with its graphic.
import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, readdir, rm, stat, writeFile, mkdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Library, cardsIn, examples, graphicIn, graphicKey, judgedCards, readLook, registerLibrary, type Entry } from '../src/graphics-library.ts'

const F = '```', page = '<div class="art">one</div>\n<script>const a=`x`</script>', other = '<p>two</p>'
const say = (text: string) => ({ type: 'message', message: { role: 'assistant', content: [{ type: 'text', text }] } }), ask = (text: string) => ({ type: 'message', message: { role: 'user', content: [{ type: 'text', text }] } })
const chat = [ask('An earlier one?'), say(`${F}page\n${other}\n${F}`), ask('How long is the night?'), { type: 'custom_message', customType: 'research-route', details: { kind: 'values' } }, say('Eleven hours.'), { type: 'message', message: { role: 'toolResult', content: [] } },
  say(`${F}page\n${page}\n${F}\n<!--more-->\nThe rest [1].`)]
const folder = async (t: any) => { const d = await mkdtemp(join(tmpdir(), 'pi-library-')); t.after(() => rm(d, { recursive: true, force: true })); return d }
const look = { vars: '--ground:#1d2130;--line:rgba(1,2,3,0.5)', dark: true, width: 391 }

test('a graphic is found in the chat by what is in it, with its own question', () => {
  assert.equal(graphicKey(page), graphicKey('\n' + page + '\n')); assert.match(graphicKey(page), /^[0-9a-f]{24}$/)
  // The same value stands in the app's GraphicVerdictsTest.
  assert.equal(graphicKey(other), '95482e1757145624cdab7d94')
  assert.deepEqual(graphicIn(chat, graphicKey(page)), { html: page, question: 'How long is the night?', answer: 'Eleven hours.', form: 'values' })
  assert.deepEqual(graphicIn(chat, graphicKey(other)), { html: other, question: 'An earlier one?', answer: '', form: null })
  assert.equal(graphicIn(chat, graphicKey('<p>three</p>')), null)
})

test('a verdict is kept, changed, explained and taken back', async t => {
  const dir = await folder(t), lib = new Library(join(dir, 'lib')), key = graphicKey(page), find = () => graphicIn(chat, key)
  assert.equal(await lib.get(key), null)
  assert.equal((await lib.rate(key, 'liked', undefined, find, 1))!.words, '')
  assert.equal((await lib.rate(key, 'liked', ' The sky is the chart ', find, 2))!.words, 'The sky is the chart')
  assert.equal((await lib.rate(key, 'liked', undefined, () => null, 3))!.words, 'The sky is the chart', 'the same verdict keeps his words, also when the chat is gone')
  assert.equal((await lib.rate(key, 'disliked', undefined, find, 4))!.words, '', 'words for the other verdict do not stay')
  assert.deepEqual([(await lib.all())[0].question, await lib.html(key)], ['How long is the night?', page])
  assert.equal((await stat(join(dir, 'lib', key))).mode & 0o77, 0, 'only his')
  await lib.takeBack(key); assert.equal(await lib.get(key), null); assert.deepEqual(await readdir(join(dir, 'lib')), [])
  assert.equal(await lib.rate(graphicKey('<p>three</p>'), 'liked', undefined, () => null), null, 'nothing is kept that is not in a chat')
  // Two taps at once: the last one counts.
  await Promise.all([lib.rate(key, 'liked', undefined, find, 5), lib.rate(key, 'disliked', undefined, find, 6)]); assert.equal((await lib.get(key))!.verdict, 'disliked')
})

test('examples come from both sides, the same form first, then the newest', () => {
  const e = (key: string, verdict: Entry['verdict'], form: Entry['form'], at: number): Entry => ({ key, verdict, form, at, words: '', question: '', answer: '' })
  const all = [e('a', 'liked', 'drawn', 9), e('b', 'liked', 'values', 1), e('c', 'liked', 'drawn', 5), e('d', 'disliked', 'values', 2), e('e', 'disliked', null, 8), e('f', 'disliked', 'values', 3)]
  assert.deepEqual(examples(all, 'values', 2).map(x => x.key), ['b', 'a', 'f', 'd']); assert.deepEqual(examples(all, null, 1).map(x => x.key), ['a', 'e']); assert.deepEqual(examples([], 'drawn'), [])
})

test('a picture is drawn once for each look, and a fixed one never', async t => {
  const lib = new Library(await folder(t)), key = graphicKey(page), entry = (await lib.rate(key, 'liked', undefined, () => graphicIn(chat, key)))!; let drawn = 0
  const draw = async () => { drawn++; return Buffer.from('p' + drawn) }
  assert.equal(String(await lib.picture(entry, look, draw)), 'p1'); assert.equal(String(await lib.picture(entry, look, draw)), 'p1'); assert.equal(String(await lib.picture(entry, { ...look, dark: false }, draw)), 'p2')
  assert.equal(await lib.picture({ ...entry, fixed: true }, look, draw), null); await writeFile(join(lib.dir, key, 'picture.jpg'), 'own'); assert.equal(String(await lib.picture({ ...entry, fixed: true }, look, draw)), 'own'); assert.equal(drawn, 2)
  assert.equal(await lib.picture({ ...entry, key: graphicKey(other) }, look, draw), null)
})

test('the look of his phone is only colours and a width', async t => {
  assert.deepEqual(readLook(look), look)
  for (const bad of [null, {}, { ...look, vars: '--a:url(https://x)' }, { ...look, vars: '--a:red}</style>' }, { ...look, width: 5 }, { ...look, dark: 1 }]) assert.equal(readLook(bad), null)
  const lib = new Library(await folder(t)); assert.equal(await lib.look(), null); await lib.keepLook(look); assert.deepEqual(await lib.look(), look)
})

test('the app asks and tells by name', async t => {
  const lib = new Library(await folder(t)), on: any = {}, got: any[] = []; let hear: any
  registerLibrary({ on: (n: string, f: any) => { on[n] = f }, events: { on: (_: string, f: any) => { hear = f }, emit: (_: string, d: any) => got.push(d) } }, lib)
  const call = async (name: string, args: object) => { const n = got.length, req: any = { name, callId: 'c' + n, args }; hear(req); if (!req.claimed) return 'not mine'; while (got.length === n) await new Promise(r => setTimeout(r, 2)); return got[n].error ?? got[n].value }
  const key = graphicKey(page)
  assert.match(await call('graphicRate', { key, verdict: 'liked' }), /not in the chat/)
  on.session_start({}, { sessionManager: { getBranch: () => chat } })
  assert.deepEqual(await call('graphicLoad', { key, look }), { verdict: 'none', words: '' }); assert.deepEqual(await lib.look(), look)
  assert.deepEqual(await call('graphicRate', { key, verdict: 'disliked', words: 'Too much text' }), { verdict: 'disliked', words: 'Too much text' })
  assert.deepEqual(await call('graphicLoad', { key }), { verdict: 'disliked', words: 'Too much text' })
  assert.deepEqual(await call('graphicRate', { key, verdict: 'none' }), { verdict: 'none', words: '' }); assert.equal((await lib.all()).length, 0)
  for (const bad of [{ key: '../x', verdict: 'liked' }, { key, verdict: 'great' }, { key, verdict: 'liked', words: 5 }]) assert.equal(typeof await call('graphicRate', bad), 'string')
  assert.equal(await call('pagePicture', { file: 'x.jpg' }), 'not mine')
})

test('a page can be judged as soon as it is drawn, before the answer that shows it is complete', () => {
  const html = '<svg><rect/></svg>', lines: any[] = [{ message: { role: 'user', content: 'How does a zipper hold?' } }, { message: { role: 'assistant', content: [{ type: 'text', text: 'Each head is wider.' }, { type: 'toolCall', name: 'page' }] } }, { message: { role: 'toolResult', toolName: 'page', content: [], details: { page: 'zipper', html } } }]
  const g = graphicIn(lines, graphicKey(html)); assert.equal(g?.html, html); assert.equal(g?.question, 'How does a zipper hold?'); assert.equal(g?.answer, 'Each head is wider.')
  assert.equal(graphicIn(lines, graphicKey('<p>other</p>')), null)
})

test('the cards of every chat can be judged, but not those that ask or report', async t => {
  const table = '{"type":"comparison","title":"Who draws","columns":["Astra"],"rows":[["Finished","32 s"]]}', ask = '{"type":"choice","title":"Go on?","options":[{"label":"Yes"}]}', canvas = '{"version":"1.0","createSurface":{"surfaceId":"solar1","components":[{"id":"root","component":"Canvas","title":"Solar"}]}}', plan = '{"version":"1.0","createSurface":{"surfaceId":"plan1","components":[{"id":"root","component":"PlanReview"}]}}'
  const fence = (lang: string, body: string) => '```' + lang + '\n' + body + '\n```', text = ['Astra starts early.', fence('pi-ui', table), fence('pi-ui', ask), fence('a2ui', canvas), fence('a2ui', plan), fence('mermaid', 'graph TD\n  a-->b')].join('\n\n')
  assert.deepEqual(cardsIn(text).map(c => c.card), ['comparison', 'drawing', 'flow'])
  const lines: any[] = [{ message: { role: 'user', content: 'Is Astra the best?' } }, { message: { role: 'assistant', content: [{ type: 'text', text }] } }], g = graphicIn(lines, graphicKey(table))!
  assert.equal(g.card, 'comparison'); assert.equal(g.html, table); assert.equal(g.question, 'Is Astra the best?'); assert.equal(g.answer, 'Astra starts early.'); assert.equal(graphicIn(lines, graphicKey('a2ui:solar1'))?.card, 'drawing'); assert.equal(graphicIn(lines, graphicKey(ask)), null)
  const dir = await folder(t), lib = new Library(join(dir, 'lib')); assert.equal(judgedCards(await lib.all()), '', 'nothing is said before he has judged one')
  await lib.rate(graphicKey(table), 'liked', 'One look and I know', () => g, 5); await lib.rate(graphicKey('a2ui:solar1'), 'disliked', undefined, () => graphicIn(lines, graphicKey('a2ui:solar1')), 6)
  const told = judgedCards(await lib.all()); assert.match(told, /He liked:\n- comparison, for "Is Astra the best\?": "One look and I know"/); assert.match(told, /He did not like:\n- drawing, for "Is Astra the best\?"$/); assert.match(told, /no rule/)
  assert.deepEqual(examples(await lib.all(), null), [], 'the designer of pages learns from pages')
})
