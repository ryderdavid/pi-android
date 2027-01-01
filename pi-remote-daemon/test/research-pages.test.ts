// openspec research-pages: the router, the plates with their judge, and what a page may use.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, readFile, rm, writeFile, readdir } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { execFileSync } from 'node:child_process'
import { advice, routeOf, KINDS } from '../src/research-route.ts'
import { JUDGE, orderText, passes, readVerdict, type Seen } from '../src/plate-guide.ts'
import { makePlate, type PlateOrder, type Studio } from '../src/plates.ts'
import { PAINTING, Pictures, registerPlates } from '../src/plate-tools.ts'
import { answerOf, conclusion, hasPage } from '../src/research.ts'
import { lastAnswer, readable } from '../src/research-note.ts'
import { GUIDE, EXAMPLE, PAGES } from '../src/research-pages.ts'
import { CHARTS } from '../src/chart-tool.ts'
import { studio } from './studio-harness.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { researchPrompt } from '../src/research-prompt.mjs'

const F = '```'
const ok: Seen = { verdict: 'pass', faults: [{ what: 'a fold', weight: 'aside' }] }
const bad = (weight = 'wrong', verdict = 'again'): Seen => ({ verdict, faults: [{ what: 'the fin is on its back', weight, fix: 'Move it.' }] })
const order: PlateOrder = { kind: 'living', shows: 'A trout from the left', point: 'where the gills are', parts: ['gills'] }

/** A painter whose pictures are numbered, and a judge that says what [rounds] tells it, round by round. */
function scripted(rounds: Record<string, Seen>[], { sure = .9, limit = 99 } = {}) {
  const asked: { text: string, from: string[] }[] = [], steps: string[] = [], judged: string[][] = []; let n = 0
  const it: Studio = {
    async paint(text, images) { asked.push({ text, from: images.map(i => i.data) }); return { type: 'image', data: 'p' + ++n, mimeType: 'image/jpeg' } },
    async judge(content, ids) { judged.push(content.filter(c => c.type === 'image').map((c: any) => c.data)); const say = rounds[judged.length - 1] ?? {}, versions = Object.fromEntries(ids.map(id => [id, say[id] ?? bad()])); return readVerdict(JSON.stringify({ versions, best: ids.find(id => say[id]?.verdict === 'pass') ?? ids[0], anchors: { gills: [.2, .5] }, sure }), ids)! },
    allows: count => asked.length + count <= limit, say: s => { steps.push(s) },
  }
  return { it, asked, steps, judged }
}
const go = (s: { it: Studio }, o = order) => makePlate(o, s.it, new AbortController().signal)

test('three at once, and the one that passes is taken', async () => {
  const s = scripted([{ A: bad(), B: ok }]), r = await go(s)
  assert.ok(r.ok); assert.equal(r.plate.image.data, 'p2'); assert.deepEqual(r.plate.anchors, { gills: [.2, .5] }); assert.deepEqual(r.plate.asides, ['a fold'])
  assert.equal(s.asked.length, 3); assert.deepEqual(s.steps, ['painting', 'checking'])
  assert.match(s.asked[2].text, /simpler than you would/); assert.ok(s.asked[0].text.startsWith(orderText(order)))
})

test('a mistake goes back with the correction and its own picture, and the earlier one stays in the race', async () => {
  const s = scripted([{ A: bad() }, { C: ok }]), r = await go(s)
  assert.ok(r.ok); assert.deepEqual(s.asked[3].from, ['p1']); assert.match(s.asked[3].text, /on its back Move it\./)
  assert.deepEqual(s.asked[5].from, [], 'one of them begins anew'); assert.equal(s.judged[1][0], 'p1'); assert.deepEqual(s.steps, ['painting', 'checking', 'again', 'checking'])
})

test('three rounds without a pass, or a judge that is not sure: he sees nothing', async () => {
  const s = scripted([{}, {}, {}, { A: ok }]), r = await go(s)
  assert.ok(!r.ok && r.reason === 'refused' && /on its back/.test(r.why)); assert.equal(s.judged.length, 3)
  const unsure = await go(scripted([{ A: ok }], { sure: .4 })); assert.ok(!unsure.ok && unsure.reason === 'refused')
})

test('an aside never keeps a picture back, and grotesque always does', () => {
  assert.ok(passes({ verdict: 'pass', faults: Array(9).fill({ what: 'a hand', weight: 'aside' }) }))
  for (const w of ['wrong', 'unclear', 'taste', 'something new']) assert.ok(!passes({ verdict: 'pass', faults: [{ what: 'x', weight: w }] }), w)
  assert.match(JUDGE, /An aside never does, however many/); assert.match(JUDGE, /not fit to be opened at work/)
})

test('a state is one edit of the plate, two more if that fails, and a refused one is said', async () => {
  const states = [{ name: 'open', change: 'The mouth is open' }]
  const s = scripted([{ A: ok }, { A: bad() }, { B: ok }]), r = await go(s, { ...order, states })
  assert.ok(r.ok); assert.equal(s.asked.length, 6); assert.deepEqual(s.asked[3].from, ['p1']); assert.deepEqual(r.plate.states.map(x => [x.name, x.image?.data]), [['open', 'p5']])
  const none = await go(scripted([{ A: ok }]), { ...order, states }); assert.ok(none.ok); assert.match(none.plate.states[0].refused!, /on its back/)
})

test('the limit ends it before a picture is paid', async () => {
  const r = await go(scripted([], { limit: 2 })); assert.ok(!r.ok && r.reason === 'limit')
  const s = scripted([{ A: bad() }], { limit: 4 }), late = await go(s); assert.ok(!late.ok && late.reason === 'refused'); assert.equal(s.asked.length, 3)
})

test('a verdict that is none is not taken for one', () => {
  for (const t of ['', 'I like it', '{"versions":{"A":{"verdict":"great"}}}', '{"versions":{}}']) assert.equal(readVerdict(t, ['A']), null)
  const v = readVerdict(JSON.stringify({ versions: { A: bad(), B: ok }, best: 'A', anchors: { x: [2, 0], y: [.1, .2] }, sure: 1 }), ['A', 'B'])!
  assert.equal(v.best, 'B', 'one that passed goes before one that did not'); assert.deepEqual(v.anchors, {}, 'places of another picture are of no use')
})

test('the router is advice: slow, broken or strange answers say nothing', async () => {
  const says = (choice: string, ms = 0) => ({ findOfType: () => ({}), classify: async () => { await new Promise(r => setTimeout(r, ms)); return { stopReason: 'stop', answers: { kind: { choice } } } } })
  assert.equal(await routeOf('How does a trout breathe?', says('painted')), 'painted')
  assert.equal(await routeOf('How?', says('opera')), null); assert.equal(await routeOf('How?', says('drawn', 200), 'a/b', 20), null)
  assert.equal(await routeOf('How?', { findOfType: () => undefined, classify: async () => null }), null); assert.equal(await routeOf('  ', says('drawn')), null)
  for (const k of KINDS) if (k === 'words') assert.equal(advice(k), null, 'whether words are enough shows only after reading'); else assert.match(advice(k)!, /not from him/)
})

const jpg = async () => { const dir = await mkdtemp(join(tmpdir(), 'pi-pic-')), ppm = join(dir, 'a.bmp'); const w = 40, h = 30, row = w * 3 + (4 - w * 3 % 4) % 4, b = Buffer.alloc(54 + row * h); b.write('BM'); b.writeUInt32LE(b.length, 2); b.writeUInt32LE(54, 10); b.writeUInt32LE(40, 14); b.writeInt32LE(w, 18); b.writeInt32LE(h, 22); b.writeUInt16LE(1, 26); b.writeUInt16LE(24, 28); for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const o = 54 + y * row + x * 3, mid = x > 10 && x < 30 && y > 8 && y < 22; b[o] = mid ? 20 : 0xdb; b[o + 1] = mid ? 20 : 0xed; b[o + 2] = mid ? 200 : 0xf4 } await writeFile(ppm, b); execFileSync('/usr/bin/sips', ['-s', 'format', 'jpeg', ppm, '--out', join(dir, 'a.jpg')], { stdio: 'ignore' }); const out = await readFile(join(dir, 'a.jpg')); await rm(dir, { recursive: true }); return out }

test('the tools: order, go on, collect; the app gets the picture and nothing else', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-plates-')); t.after(() => rm(dir, { recursive: true, force: true }))
  const tools: Record<string, any> = {}, on: Record<string, any[]> = {}, bus: Record<string, any> = {}, sent: any[] = [], data = (await jpg()).toString('base64'); let verdict = 'pass', painted = 0
  registerPlates({ registerTool: (x: any) => { tools[x.name] = x }, on: (n: string, f: any) => { (on[n] ??= []).push(f) }, events: { on: (n: string, f: any) => { bus[n] = f }, emit: (n: string, d: any) => sent.push(d) } }, dir)
  const said: any[] = []
  const ctx = { sessionManager: { getBranch: () => [{ message: { role: 'assistant', content: [{ type: 'text', text: 'An answer to the question before this one, which is long enough to count as one.' }] } }, { message: { role: 'user', content: 'How does a trout breathe?' } }, ...said, { message: { role: 'toolResult', content: [{ type: 'text', text: 'https://pictures.example/trout.jpg' }] } }] }, modelRegistry: { findOfType: () => ({}), find: () => ({}),
    generateImages: async () => { painted++; return { stopReason: 'stop', output: [{ type: 'image', data, mimeType: 'image/png' }], usage: { cost: { total: .039 } } } },
    streamSimple: (_m: any, c: any) => ({ result: async () => { const ids = c.messages[0].content.filter((x: any) => /^Version/.test(x.text ?? '')).map((x: any) => x.text[8]); return { content: [{ type: 'text', text: JSON.stringify({ versions: Object.fromEntries(ids.map((i: string) => [i, { verdict, faults: verdict === 'pass' ? [] : [{ what: 'two tails', weight: 'wrong' }] }])), best: ids[0], anchors: { gills: [.3, .4] }, sure: .9 }) }] } } }) } }
  for (const f of on.before_agent_start) await f({ messageType: 'user' })
  const ordered = await tools.paint.execute('1', { name: 'trout', ...order, states: [{ name: 'Mouth open', change: 'open' }] }, undefined, undefined, ctx)
  assert.match(ordered.content[0].text, /short answer/); assert.equal(ordered.details.step, 'painting')
  // The answer that came with the call stands before it as text, unless he has read one already.
  const call = { type: 'toolCall', id: 'c1', name: 'plate', arguments: { name: 'trout', answer: 'It takes water in through the mouth and presses it out over its gills.' } }, think = { type: 'thinking', thinking: 'Now.' }
  const ends = (content: any[]) => on.message_end.map(f => f({ message: { role: 'assistant', content } }, ctx)).find(Boolean)?.message.content
  assert.deepEqual(ends([think, call]), [think, { type: 'text', text: call.arguments.answer }, call])
  assert.equal(ends([{ type: 'text', text: call.arguments.answer }, call]), undefined, 'written already')
  assert.deepEqual(ends([{ type: 'text', text: 'Let me look.' }, call])?.length, 3, 'words about the work are no answer')
  assert.equal(ends([{ type: 'toolCall', id: 'c2', name: 'web_search', arguments: { query: 'x' } }]), undefined)
  said.push({ message: { role: 'assistant', content: [{ type: 'text', text: call.arguments.answer }] } }); assert.equal(ends([call]), undefined, 'read a step ago')
  const steps: string[] = [], got = await tools.plate.execute('2', { name: 'trout' }, undefined, (u: any) => steps.push(u.details.step), ctx)
  assert.equal(got.details.step, 'ready', JSON.stringify(got.content[0]))
  const { file, width, height, ground } = got.details.picture; assert.match(file, /^trout-[0-9a-f]{8}\.jpg$/); assert.deepEqual([width, height], [40, 30]); assert.match(ground, /^#f[0-9a-f]e[0-9a-f]d[0-9a-f]$/)
  assert.match(got.content[0].text, new RegExp(`pictures/${file}`)); assert.match(got.details.states[0].file, /^trout-mouth-open-/); assert.equal(got.content[1].type, 'image')
  assert.equal(painted, 4, 'three, and one for the state'); assert.ok(Math.abs(await new Pictures(dir).today() - 4 * .039) < 1e-6)
  bus['a2ui:call']({ name: 'pagePicture', callId: 'c', args: { file } }); bus['a2ui:call']({ name: 'pagePicture', callId: 'd', args: { file: '../spent.json' } }); bus['a2ui:call']({ name: 'other', callId: 'e' })
  while (sent.length < 2) await new Promise(r => setTimeout(r, 10))
  assert.equal(sent.find(x => x.callId === 'c').value.type, 'image/jpeg'); assert.ok(sent.find(x => x.callId === 'd').error); assert.equal(sent.length, 2)
  // Refused: no picture is kept, and the app hears that there is none.
  verdict = 'again'; const before = (await readdir(dir)).length
  await tools.paint.execute('3', { name: 'pike', ...order }, undefined, undefined, ctx); const none = await tools.plate.execute('4', { name: 'pike' }, undefined, undefined, ctx)
  assert.equal(none.details.step, 'none'); assert.match(none.content[0].text, /two tails/); assert.equal((await readdir(dir)).length, before)
  await assert.rejects(tools.paint.execute('5', { name: 'eel', ...order }, undefined, undefined, ctx), /At most 2/)
  await assert.rejects(tools.photo.execute('6', { name: 'x', url: 'https://elsewhere.example/a.jpg' }, undefined, undefined, ctx), /that a tool returned/)
  await assert.rejects(tools.photo.execute('7', { name: 'x', url: 'https://127.0.0.1/a.jpg' }, undefined, undefined, ctx))
})

test('the money of a day counts for a day', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-spent-')); t.after(() => rm(dir, { recursive: true, force: true }))
  const p = new Pictures(dir), today = new Date('2027-01-05T10:00:00'), next = new Date('2027-01-06T10:00:00')
  await p.spend(1.2, today); await p.spend(.3, today); assert.equal(await p.today(today), 1.5); assert.equal(await p.today(next), 0)
  assert.equal(PAINTING.perDay, 6)
})

test('an answer in two parts is one answer for the list and for his notes', () => {
  const page = `${F}page\n<div class="plate"><img src="pictures/trout-0a1b2c3d.jpg"></div>\n<script>const a='${'`'}x${'`'}'</script>\n${F}\n\n<!--more-->\nThe rest [1].`
  const chat = [{ role: 'user', content: 'How does a trout breathe?' }, { role: 'assistant', content: [{ type: 'text', text: 'A trout breathes with its gills.' }, { type: 'toolCall' }] }, { role: 'toolResult', content: 'x' }, { role: 'assistant', content: [{ type: 'text', text: page }] }]
  const a = answerOf(chat)!; assert.ok(a.text.startsWith('A trout breathes')); assert.ok(hasPage(a.text)); assert.equal(conclusion(a.text), 'A trout breathes with its gills.')
  const last = lastAnswer(chat)!; assert.equal(last.question, 'How does a trout breathe?')
  assert.equal(readable(last.answer), 'A trout breathes with its gills.\n\n![[trout-0a1b2c3d.jpg]]\n\nThe rest [1].')
  assert.equal(answerOf([{ role: 'user', content: 'a' }, { role: 'assistant', content: 'Looking.' }, { role: 'assistant', content: 'Done.' }])!.text, 'Done.', 'other answers stay as they are')
})

test('what the instructions promise is in the kit of the app', async () => {
  const at = new URL('../../app/src/main/assets/page/', import.meta.url), css = await readFile(new URL('kit.css', at), 'utf8'), js = await readFile(new URL('kit.js', at), 'utf8')
  const has = GUIDE.slice(GUIDE.indexOf('What the page has'), GUIDE.indexOf('- No network'))
  for (const [, name] of has.matchAll(/ (--[a-z]+)/g)) for (const theme of [css.slice(0, css.indexOf(':root.dark')), css.slice(css.indexOf(':root.dark'))]) assert.ok(theme.includes(name + ':'), name)
  for (const m of ['--air', '--water', '--earth', '--stone', '--wood', '--plant', '--metal', '--skin', '--flesh', '--bone', '--glass', '--cloth']) assert.ok(css.includes(m + '2:'), m + '2')
  for (const [, name] of has.matchAll(/(?<![\w/])\.([a-z]+)\b(?= \(|,|\)|:| )/g)) if (!['jpg'].includes(name)) assert.match(css, new RegExp(`\\.${name}[ {,.:>[]`), '.' + name)
  for (const [, name] of GUIDE.matchAll(/\bpi\.([a-z]+)/g)) if (name === 'chart') assert.match(await readFile(new URL('chart.js', at), 'utf8'), /pi\.chart=/); else assert.match(js, new RegExp(`\\b${name}[(:,]`), 'pi.' + name)
  // Its own example keeps the rules.
  const inside = EXAMPLE.replace(/^```page\n/, '').replace(/\n```$/, ''); assert.ok(inside.indexOf('<style>') < inside.indexOf('class="art"') && inside.indexOf('class="body"') < inside.indexOf('<script>'))
  for (const [, id] of inside.matchAll(/\$\('([a-z]+)'\)/g)) assert.ok(inside.includes(`id="${id}"`), id)
})

test('the contrast guard reads what color-mix gives', async () => {
  const kit = await readFile(new URL('../../app/src/main/assets/page/kit.js', import.meta.url), 'utf8'), rgb = Function(/const rgb=c=>\{.*?return m\?.*?:null\}/s.exec(kit)![0] + ';return rgb')()
  // Read as no colour at all, such a ground was skipped, and dark words on it were made light.
  assert.deepEqual(rgb('color(srgb 1 0.5 0)'), [255, 127.5, 0, 1]); assert.deepEqual(rgb('color(srgb 0 0 0 / 0.25)'), [0, 0, 0, .25])
  assert.deepEqual(rgb('rgba(10, 20, 30, 0.5)'), [10, 20, 30, .5]); assert.deepEqual(rgb('rgb(1, 2, 3)'), [1, 2, 3, 1]); assert.equal(rgb('none'), null)
})

test('Research is told about pages and plates, and about nothing that it does not have', () => {
  const text: string = researchPrompt({ web: 'local' })
  assert.ok(text.includes(PAGES)); assert.equal((text.match(/```/g) ?? []).length % 2, 0); assert.match(text, /stands under the short answer/); assert.ok(text.includes(CHARTS)); assert.ok(!text.includes(GUIDE.slice(0, 200)), 'the guide is for the designer')
  for (const gone of ['instrument shows', 'Quietest from', 'shipping container']) assert.ok(!text.includes(gone), gone)
})

test('in a research chat the advice goes along unseen, and the tools are there; a project has neither', async t => {
  const s = await studio(t, { classifier: true })
  for (const [where, here] of [['knowledge', true], ['repo:demo', false]] as const) {
    const chat = await s.open(where); await chat.turn('hello'); const request = s.requests.at(-1), names = (request.tools ?? []).map((x: any) => x.function?.name)
    for (const tool of ['paint', 'plate', 'photo', 'chart', 'page']) assert.equal(names.includes(tool), here, where + ' ' + tool)
  }
})
