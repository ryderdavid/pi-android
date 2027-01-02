// openspec redraw-with-note 1: a graphic drawn again with his note, and its versions.
import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, readdir, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { chartPage } from '../src/chart-tool.ts'
import { chartIn, redraw } from '../src/graphic-redraw.ts'
import { Versions, readFor, registerVersions, type Job } from '../src/graphic-versions.ts'
import { Library, graphicKey, registerLibrary } from '../src/graphics-library.ts'
import { shut } from '../src/page-look.ts'

const F = '```', spec = { x: { names: ['Mon', 'Tue'], from: 0, count: 2 }, rows: [{ name: 'Gust', unit: 'mph', cells: [20, 31], limits: [10, 20, 30] }] }, page = chartPage({ title: 'Wind & rain <late>', under: 'Rodeo', from: 'NWS' }, spec), second = chartPage({ title: 'Only wind', under: 'Rodeo', from: 'NWS' }, spec)
const line = (role: string, text: string, more = {}) => ({ message: { role, content: [{ type: 'text', text }], ...more } })
const chat = [line('user', 'Before?'), line('toolResult', 'old facts', { toolName: 'web' }), line('assistant', 'Yes.'), line('user', 'How windy?'), line('toolResult', 'Gusts 20 and 31', { toolName: 'web' }), line('assistant', 'Windy.'), line('toolResult', 'Nothing measured wrong', { toolName: 'chart', details: { html: page } }), line('assistant', `${F}page\n${page}\n${F}`)]
const root = graphicKey(page), folder = async (t: any) => { const d = await mkdtemp(join(tmpdir(), 'pi-versions-')); t.after(() => rm(d, { recursive: true, force: true })); return d }
const until = async (ok: () => Promise<boolean>) => { for (let n = 0; n < 400; n++) { if (await ok()) return; await new Promise(r => setTimeout(r, 5)) } assert.fail('it did not happen') }

function mac(dir: string, draw: (job: Job, ctx: any, signal: AbortSignal) => Promise<string>) {
  const on: Record<string, any[]> = {}, hear: any[] = [], got = new Map<string, any>(); let n = 0
  const pi = { on: (e: string, f: any) => (on[e] ??= []).push(f), events: { on: (_: string, f: any) => hear.push(f), emit: (_: string, d: any) => got.set(d.callId, d) } }, lib = new Library(join(dir, 'lib')), versions = new Versions(join(dir, 'lib', 'versions'))
  registerLibrary(pi, lib, k => versions.found(k)); registerVersions(pi, versions, draw)
  const fire = (e: string, event: any = {}) => (on[e] ?? []).map(f => f(event, { sessionManager: { getBranch: () => chat } })).filter(Boolean); fire('session_start')
  const call = async (name: string, args: object) => { const callId = 'c' + n++; for (const f of hear) f({ name, callId, args }); await until(async () => got.has(callId)); const g = got.get(callId); return g.error ?? g.value }
  return { lib, call, fire }
}

test('a graphic is redrawn with his note, and both versions can be judged', async t => {
  const dir = await folder(t); let job: Job | undefined, give = () => {}
  const m = mac(dir, async j => { job = j; await new Promise<void>(r => { give = r }); return second })
  assert.deepEqual(await m.call('graphicVersions', { key: root }), { versions: [], state: 'idle' })
  await m.call('graphicRate', { key: root, verdict: 'disliked', words: 'Too busy' })
  assert.deepEqual(await m.call('graphicRedraw', { key: root, words: ' Too busy ' }), { versions: [], state: 'busy' })
  await until(async () => !!job); assert.deepEqual([job!.html, job!.words, job!.question, job!.answer, job!.read], [page, 'Too busy', 'How windy?', 'Windy.', 'Gusts 20 and 31'])
  give(); await until(async () => (await m.call('graphicVersions', { key: root })).state === 'idle')
  const key = graphicKey(second); assert.deepEqual(await m.call('graphicVersions', { key: root }), { versions: [{ key, words: 'Too busy' }], state: 'idle' })
  assert.deepEqual(await m.call('graphicPage', { key }), { html: second }); assert.match(await m.call('graphicPage', { key: '0'.repeat(24) }), /no such version/)
  // The first one stays in the library with his words, the second has a verdict of its own and the same question.
  assert.deepEqual(await m.call('graphicRate', { key, verdict: 'liked' }), { verdict: 'liked', words: '' })
  const all = await m.lib.all(); assert.deepEqual(all.map(e => [e.verdict, e.words, e.question]).sort(), [['disliked', 'Too busy', 'How windy?'], ['liked', '', 'How windy?']])
  // Research is told once.
  const told = m.fire('before_agent_start'); assert.match(told[0].message.content, /Only wind/); assert.deepEqual(m.fire('before_agent_start'), [])
  // The next one starts from the version he looked at.
  await m.call('graphicRedraw', { key: root, from: key, words: 'Bigger' }); await until(async () => job!.words === 'Bigger'); assert.equal(job!.html, second)
})

test('it can be stopped, and fails without harm', async t => {
  let fail = false
  const m = mac(await folder(t), async (_j, _c, signal) => { if (fail) throw Error('no'); await new Promise(r => signal.addEventListener('abort', r)); return second })
  await m.call('graphicRedraw', { key: root, words: 'x' }); assert.deepEqual(await m.call('graphicRedraw', { key: root, stop: true }), { versions: [], state: 'idle' })
  await new Promise(r => setTimeout(r, 30)); assert.deepEqual(await m.call('graphicVersions', { key: root }), { versions: [], state: 'idle' }, 'what was stopped leaves nothing')
  fail = true; await m.call('graphicRedraw', { key: root, words: 'x' }); await until(async () => (await m.call('graphicVersions', { key: root })).state === 'failed')
  for (const bad of [{ key: root }, { key: root, words: ' ' }, { key: '../x', words: 'x' }, { key: root, from: '../x', words: 'x' }, { key: 'a'.repeat(24), words: 'x' }]) assert.equal(typeof await m.call('graphicRedraw', bad), 'string')
})

test('a chart is changed as its spec, and one that is faulty goes back', async t => {
  t.after(() => shut()) // It is looked at in Chrome where there is one.
  assert.deepEqual(chartIn(page), { title: 'Wind & rain <late>', under: 'Rodeo', from: 'NWS', spec }); assert.equal(chartIn('<div>drawn</div>'), null)
  const lib = new Library(await folder(t)), asked: string[] = [], replies = ['no json', JSON.stringify({ title: 'T', under: 'U', from: 'F', spec: { x: { from: 0, count: 2 }, rows: [{ name: 'Gust', cells: [1] }] } }), JSON.stringify({ title: 'Only wind', under: 'Rodeo', from: 'NWS', spec })]
  const ctx = { model: {}, modelRegistry: { streamSimple: (_m: any, c: any) => ({ result: async () => { asked.push(c.messages[0].content[0].text); return { stopReason: 'stop', content: [{ type: 'text', text: replies[asked.length - 1] }] } } }) } }
  lib.look = async () => { throw Error('no Chrome here') }
  await assert.rejects(redraw({ html: page, words: 'Only wind', question: 'How windy?', answer: 'Windy.', form: null, read: 'Gusts' }, ctx, lib, async () => null, AbortSignal.abort()), /Stopped/)
  lib.look = async () => ({ dark: true, width: 391, vars: '--ground:#1d2130' })
  const out = await redraw({ html: page, words: 'Only wind', question: 'How windy?', answer: 'Windy.', form: null, read: 'Gusts' }, ctx, lib, async () => null, new AbortController().signal)
  assert.equal(chartIn(out)!.title, 'Only wind'); assert.match(asked[0], /"Only wind"/); assert.match(asked[2], /1 cells for 2 columns/)
  assert.equal(readFor(chat, root), 'Gusts 20 and 31')
})
