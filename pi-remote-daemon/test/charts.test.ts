// openspec graphics-library 3: charts from ready parts, pages from the designer, and how both get into an answer.
import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'
import { mkdtemp, readFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { CHARTS, chartPage, registerChart, specFault } from '../src/chart-tool.ts'
import { Library, graphicIn, graphicKey } from '../src/graphics-library.ts'
import { edited, faultsOf, growing, inTime, LIMITS, readJson, readPage, registerDesigner, wordsOf } from '../src/page-designer.ts'
import { PLAIN, seePage, shut } from '../src/page-look.ts'
import { Pages } from '../src/page-place.ts'

const chrome = existsSync('/Applications/Google Chrome.app'), none = async () => null
const hours = { x: { hours: true, from: 18, count: 6 }, span: { from: 19, to: 22, text: 'best' }, rows: [{ group: 'Sky', first: true }, { name: 'Cloud', unit: '%', cells: [0, 5, 20, null, 40, 100], limits: [10, 30, 60], unsure: [0, 0, 1, 0, 0, 0] }, { name: 'Light', strip: [{ to: 19, tone: 'day', text: 'dusk' }, { to: 24, tone: 'dark', text: ['no moon', 'dark'] }] }, { name: 'Dew gap', unit: '°F', cells: [12, 9, 7, 5, 3, 1], limits: [10, 6, 3] }], key: [['good', 'good'], ['hatch', 'sources disagree']] }
const curve = { x: { from: 0, to: 12, ticks: [[0, 'Start'], [6, '6 mo'], [12, '1 yr']] }, rows: [{ height: 210, y: { from: 0, to: 2000, ticks: [0, [1000, '$1,000'], [2000, '$2,000']] }, marks: [{ line: [[0, 0], [12, 1900]], tone: 'b' }, { line: [[0, 500], [12, 990]], tone: 'a' }, { point: [4.3, 675], text: ['Break-even', '4½ months'], drop: 1 }, { at: [9, 1450], text: 'Café', tone: 'b' }, { at: [9, 870], text: 'Home', tone: 'a' }] }] }
const bars = { x: { from: 0, to: 50, ticks: [[0, '0'], [25, '25 h'], [50, '50 h']] }, rows: [{ name: 'Home charger', above: 1, note: '4 to 10 hours', range: [4, 10] }, { name: 'Beside', note: '$671', bar: [{ to: 20, tone: 'soft' }] }, { name: 'Full', note: '$1,007', bar: [{ to: 50, tone: 'accent' }] }, { name: 'Buy', above: 1, bar: [{ to: 30, tone: 'soft', text: 'gone' }, { from: 30, to: 45, tone: 'accent', text: 'car' }] }] }
const words = { title: 'Clear until ten <b>', under: 'Here & now', from: 'A rule of thumb.' }

test('a spec is checked before anything is drawn, in words that help', () => {
  for (const good of [hours, curve, bars]) assert.equal(specFault(good), null)
  const bad: [object | null, RegExp][] = [[null, /x and rows/], [{ x: { count: 20 }, rows: [{}] }, /1 to 15/], [{ x: {}, rows: [{ group: 'a' }] }, /from and to/], [{ ...hours, rows: [{ name: 'Cloud', cells: [1, 2] }] }, /Cloud has 2 cells for 6 columns/], [{ ...hours, rows: [{ name: 'Sky', cells: ['a', 1, 1, 1, 1, 1] }] }, /Words belong in a strip/],
    [{ ...hours, rows: [{ name: 'W', cells: [1, 1, 1, 1, 1, 1], limits: [1, 2] }] }, /three numbers/], [{ ...bars, rows: [{ name: 'S', strip: [] }] }, /needs columns/], [{ ...curve, rows: [{ marks: [] }] }, /y with from and to/], [{ ...bars, rows: [{ name: 'x' }] }, /has none of/], [{ ...bars, rows: [{ range: [5, 2] }] }, /least, most/], [{ ...hours, rows: [{ name: 'Visits', unit: 'thousands', cells: [1, 1, 1, 1, 1, 1] }] }, /at most 5 letters/], [{ ...bars, rows: Array(5).fill({ name: 'x', above: 1, bar: [{ to: 1, tone: 'a' }] }) }, /too tall/]]
  for (const [spec, why] of bad) assert.match(specFault(spec) ?? 'no fault', why)
})

test('the chart is a page that holds only its spec, and nothing in it can end the script', () => {
  const html = chartPage(words, { ...hours, x: { ...hours.x, name: '</script><b>' } })
  assert.equal((html.match(/<\/script>/g) ?? []).length, 1); assert.ok(html.includes('Clear until ten &lt;b>')); assert.ok(html.includes('Here &amp; now'))
  assert.ok(html.length < 40 * 1024)
})

test('every part and tone in the guide is in chart.js and its colours', async () => {
  const at = new URL('../../app/src/main/assets/page/', import.meta.url), js = await readFile(new URL('chart.js', at), 'utf8'), css = await readFile(new URL('chart.css', at), 'utf8')
  for (const part of ['cells', 'limits', 'unsure', 'strip', 'group', 'above', 'note', 'bar', 'height', 'marks', 'area', 'line', 'band', 'limit', 'point', 'drop', 'span', 'range', 'key']) { assert.ok(CHARTS.includes(`"${part}"`) || part === 'limit', part); assert.match(js, new RegExp(`\\.${part}\\b`), part) }
  for (const tone of CHARTS.match(/- tone: ([^.]*)\./)![1].split(/[ ,]+/).filter(w => /^(good|fair|poor|bad|accent|soft|quiet|a|b|c|day|dark|moon)$/.test(w))) assert.match(js, new RegExp(`\\b${tone}:'--`), tone)
  for (const name of ['good', 'fair', 'poor', 'bad', 'day', 'night', 'moon', 'mid']) assert.equal((css.match(new RegExp(`--${name}:`, 'g')) ?? []).length, 2, name + ' in light and in dark')
})

test('three kinds of charts stand without a fault, on a narrow phone and in light too', { skip: !chrome && 'needs Chrome' }, async t => {
  t.after(shut)
  const light = { dark: false, width: 391, vars: '--ground:#f4eeda;--page:#fcf6e5;--text:#1e3238;--soft:#52686f;--accent:#2f6680' }
  for (const [name, spec] of Object.entries({ hours, curve, bars })) for (const look of [PLAIN, light, { ...PLAIN, width: 320 }]) {
    const seen = await seePage(chartPage({ ...words, title: 'Clear until ten' }, spec), look, none); assert.deepEqual(seen.faults, [], `${name} ${look.width}`); assert.ok(seen.high > 120 && seen.images[0].length > 4000)
  }
  // The measure finds what it is there for.
  const broken = await seePage('<svg viewBox="0 0 391 60" width="391"><text x="10" y="30">Gusts here</text><text x="40" y="32">forty</text></svg><script>nothing()</script>', PLAIN, none)
  assert.ok(broken.faults.some(f => f.startsWith('script error')) && broken.faults.some(f => f.startsWith('words on words')), broken.faults.join())
})

test('a made page takes its place, and the short answer stands before it once', () => {
  const pages = new Pages(), call = (name: string, answer = 'Clear and dark from seven until midnight, but gusty.') => ({ type: 'toolCall', id: '1', name, arguments: { answer } }), say = (text: string) => ({ type: 'text', text }), msg = (...content: any[]) => ({ role: 'assistant', content })
  pages.keep('night', '<div>x</div>\n'); pages.begin()
  assert.deepEqual(pages.place(msg(call('chart')))!.content.map((c: any) => c.type), ['text', 'toolCall'])
  assert.equal(pages.place(msg(call('chart'))), null, 'made a second time: said already')
  const last = pages.place(msg(say('\n[[page:night]]\n<!--more-->\nThe rest [1].')))!.content[0].text
  assert.equal(last, '```page\n<div>x</div>\n```\n<!--more-->\nThe rest [1].')
  assert.equal(graphicIn([{ message: { role: 'user', content: 'How is the night?' } }, { message: msg(say(last)) }], graphicKey('<div>x</div>'))!.question, 'How is the night?', 'his thumb finds it')
  assert.equal(pages.place(msg(say('[[page:other]]\nWords.')))!.content[0].text, 'Words.', 'a page that was never made leaves nothing behind')
  pages.begin(); assert.ok(pages.place(msg(call('page')))); pages.begin(); assert.equal(pages.place(msg(say('A long enough answer that he can read at once, written by itself.'), call('chart'))), null)
  assert.equal(pages.place(msg(call('read'))), null); assert.equal(pages.place({ role: 'user', content: [say('[[page:night]]')] }), null)
})

test('corrections change passages, and only those that are clear', () => {
  assert.deepEqual(edited('<a>1</a><b>1</b><i>1</i>', [{ old: '<a>1', new: '<a>2' }, { old: '1', new: '9' }, { old: 'zz', new: '' }, { old: '', new: 'x' }, null]), { html: '<a>2</a><b>1</b><i>1</i>', done: 1 })
  assert.deepEqual(edited('a$b', [{ old: 'a$b', new: '$&$1' }]), { html: '$&$1', done: 1 }); assert.deepEqual(edited('x', undefined), { html: 'x', done: 0 })
  assert.equal(readPage('Here:\n```page\n<p>1</p>\n```\nDone'), '<p>1</p>'); assert.deepEqual(readJson('So: {"a":1} end'), { a: 1 }); assert.equal(readJson('none'), null)
})

test('nothing waits without end', async () => {
  assert.equal(await inTime(new Promise<null>(() => {}), 10), null); assert.equal(await inTime(Promise.resolve('a'), 200), 'a')
})

test('a page can be shown while it is written: whole elements, never its script', () => {
  const page = '```page\n<style>.a{color:red}</style>\n<div class="art"><svg viewBox="0 0 391 240"><rect width="9" height="9"/><text x="1">Fan</text></svg></div><div class="body"><h3>Most air</h3></div>\n<script>document.title="x"</script>\n```'
  assert.equal(growing('Here it'), null); assert.equal(growing('```page\n<style>.a{col'), null, 'nothing to see yet'); assert.equal(growing('```page\n<style>.a{color:red}</style>\n<div class="art"><svg viewBox="0 0 3'), null)
  const first = growing(page.slice(0, page.indexOf('/>') + 8))!; assert.match(first, /<rect width="9" height="9"\/>$/); assert.ok(!first.includes('<te'))
  let last = ''; for (let n = 1; n <= page.length; n++) { const now = growing(page.slice(0, n)); if (!now) { assert.equal(last, '', 'what stands does not vanish'); continue } assert.ok(now.startsWith(last.trimEnd()), now); assert.ok(!/<script|```|<[^>]*$/.test(now), now); last = now }
  assert.match(last, /Most air<\/h3><\/div>$/)
})

test('a page that is too tall or says too much is at fault', () => {
  const seen = (high: number) => ({ images: [], faults: [], high })
  assert.equal(wordsOf('<style>.a b{}</style><svg><title>one two</title><text>Fan</text><text>Core: 1 part</text></svg><script>let x</script>'), 4)
  assert.deepEqual(faultsOf('<p>short</p>', seen(390)), []); assert.match(faultsOf('<p>short</p>', seen(902))[0], /too tall: 902/); assert.match(faultsOf('<p>' + 'word '.repeat(60) + '</p>', seen(300))[0], /too many words: 60/)
})

test('a template that is seen in the corner is a fault, and a part that is used again from its place is none', { skip: !chrome && 'needs Chrome' }, async t => {
  t.after(shut)
  const page = (wheel: string) => `<svg viewBox="0 0 391 200" style="display:block;width:100%">${wheel}<use href="#w" x="120" y="100"/></svg>`, faults = async (w: string) => (await seePage(page(w), PLAIN, async () => null, false)).faults
  assert.match((await faults('<g id="w"><circle r="28" fill="red"/></g>')).join(), /seen in the corner: #w/)
  assert.deepEqual(await faults('<defs><g id="w"><circle r="28" fill="red"/></g></defs>'), []); assert.deepEqual(await faults('<g id="w"><circle cx="60" cy="40" r="28" fill="red"/></g>'), [])
})

test('the contrast guard sees a button\'s own colour', { skip: !chrome && 'needs Chrome' }, async t => {
  t.after(shut)
  // The guard writes its colour on the element itself. The page shows that by its height.
  const page = (style: string) => `<style>#b{${style}}</style><button id="b">Wrap</button><div id="m"></div><script>setTimeout(()=>{const c=document.getElementById('b').style.color;document.getElementById('m').style.height=c?'600px':'1px'},350)</script>`
  const height = async (style: string) => { const seen = await seePage(page(style), { ...PLAIN }, async () => null, false); return seen!.high }
  const fine = await height('background:#6fc0bf;color:#10201f'), hidden = await height('background:#6fc0bf;color:#7cc8c6')
  assert.ok(fine < 300, `dark on turquoise stays as it is: ${fine}`); assert.ok(hidden > 500, `turquoise on turquoise does not: ${hidden}`)
})

const wait = (ms: number) => new Promise(r => setTimeout(r, ms))
/** A model that writes [reply] in pieces. */
const writes = (reply: (c: any, id: string) => string | Promise<string>, asked: any[] = [], pause = 60) => ({ find: (provider: string, id: string) => ({ provider, id }), streamSimple: (m: any, c: any, o: any) => {
  const text = c.messages[0].content.filter((x: any) => x.type === 'text').map((x: any) => x.text).join('\n'); asked.push({ by: m.id, lane: o?.onPayload?.({ model: m.id })?.service_tier, text, images: c.messages[0].content.filter((x: any) => x.type === 'image').length })
  const whole = Promise.resolve(reply({ text }, m.id)); return { async *[Symbol.asyncIterator]() { const all = await whole; for (let i = 0; i < all.length; i += 40) { if (o?.signal?.aborted) return; yield { type: 'text_delta', delta: all.slice(i, i + 40) }; await wait(pause) } }, result: async () => ({ stopReason: 'stop', content: [{ type: 'text', text: await whole }] }) } } })
const order = { name: 'zipper', answer: 'Each head is wider than the gap it came through.', facts: 'Head 3 mm, gap 2 mm. Two rows of teeth, half a tooth apart.', see: 'the wide head', idea: 'a cutaway' }
const drawn = (label: string, more = '') => '```page\n<div class="art"><svg viewBox="0 0 391 200"><rect width="391" height="200" fill="var(--well)"/><circle cx="90" cy="90" r="40" fill="var(--metal)"/><circle cx="210" cy="90" r="40" fill="var(--metal)"/><text x="20" y="180" fill="var(--text)">' + label + '</text>' + more + '</svg></div><div class="body"><h3>It holds</h3></div>\n```'

test('he watches the page being drawn, and what collides is put right in it', { skip: !chrome && 'needs Chrome' }, async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-designer-')); t.after(async () => { await shut(); await rm(dir, { recursive: true, force: true }) })
  const library = new Library(dir), tools: any = {}, pages = new Pages(), asked: any[] = [], sent: any[] = [], old = (html: string, q: string) => ({ html, question: q, answer: '', form: 'drawn' as const })
  await library.rate(graphicKey('<p>lock</p>'), 'liked', 'It works', () => old('<p>lock</p>', 'A lock?')); await library.rate(graphicKey('<p>hills</p>'), 'disliked', 'Glitz', () => old('<p>hills</p>', 'A night?'))
  const ctx = { sessionManager: { getBranch: () => [{ message: { role: 'user', content: 'How does a zipper hold?' } }] }, modelRegistry: writes(({ text }) => text.includes('Put these right') ? '{"edits":[{"old":"<text x=\\"22\\" y=\\"182\\"","new":"<text x=\\"220\\" y=\\"182\\""}]}' : drawn('Wide head', '<text x="22" y="182" fill="var(--text)">Narrow gap</text>'), asked) }
  registerDesigner({ registerTool: (x: any) => { tools[x.name] = x } }, pages, library, none)
  const out = await tools.page.execute('1', order, undefined, (u: any) => sent.push(u.details), ctx)
  const steps = sent.map(d => d.step), growth = sent.filter(d => d.step === 'drawing' && d.html).map(d => d.html)
  assert.equal(sent[0].html, undefined, 'the card waits from the start'); assert.ok(growth.length >= 2, 'it grows: ' + growth.length); for (let i = 1; i < growth.length; i++) assert.ok(growth[i].startsWith(growth[i - 1]))
  assert.deepEqual([...new Set(steps)], ['drawing', 'checking', 'again']); assert.deepEqual(out.details.faults, []); assert.match(out.details.html, /x="220"/)
  assert.match(pages.place({ role: 'assistant', content: [{ type: 'text', text: '[[page:zipper]]' }] })!.content[0].text, /x="220"/)
  assert.match(asked[0].text, /HE LIKED\. Question: A lock\? His words: It works/); assert.match(asked[0].text, /HE DID NOT LIKE\. Question: A night\? His words: Glitz/); assert.equal(asked[0].images, 2); assert.match(asked[0].text, /Head 3 mm/)
  assert.deepEqual(asked.map(a => [a.by, a.lane]), [['gpt-6.3-astra', 'priority'], ['claude-sonnet-5-6', undefined]], 'only the drawing goes through the fast lane'); assert.ok(asked.every(a => !a.text.includes('undefined')))
})

test('when nothing of the first designer can be seen, another one draws', { skip: !chrome && 'needs Chrome' }, async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-designer-')), first = LIMITS.first; LIMITS.first = 400; t.after(async () => { LIMITS.first = first; await shut(); await rm(dir, { recursive: true, force: true }) })
  const tools: any = {}, pages = new Pages(); registerDesigner({ registerTool: (x: any) => { tools[x.name] = x } }, pages, new Library(dir), none)
  const run = (reply: any) => { const asked: any[] = []; return tools.page.execute('1', order, undefined, () => {}, { sessionManager: { getBranch: () => [] }, modelRegistry: writes(reply, asked, 20) }).then((out: any) => ({ out, asked })) }
  const late = await run((_: any, id: string) => id === 'gpt-6.3-astra' ? new Promise<string>(() => {}) : drawn('Second')); assert.match(late.out.details.html, /Second/); assert.equal(late.out.details.drawn, 'google/gemini-4-neon'); assert.equal(late.asked.length, 2)
  await assert.rejects(run(() => 'I would rather not.'), /No page came/)
})

test('without Chrome a chart is still made, and says that it was not seen', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'pi-chart-')); t.after(() => rm(dir, { recursive: true, force: true })); const tools: any = {}, pages = new Pages()
  registerChart({ registerTool: (x: any) => { tools[x.name] = x } }, pages, { look: async () => { throw Error('away') } } as any)
  await assert.rejects(tools.chart.execute('1', { ...words, name: 'n', answer: 'x', spec: '{' }), /not valid JSON/); await assert.rejects(tools.chart.execute('1', { ...words, name: 'n', answer: 'x', spec: '{"x":{"count":2},"rows":[{"name":"a","cells":[1]}]}' }), /1 cells for 2 columns/)
})
