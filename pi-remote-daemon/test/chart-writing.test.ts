// openspec graphics-library D21: a chart is drawn while its values are still being written.
import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import { test } from 'node:test'
import { chromium } from 'playwright-core'
import { chartPage } from '../src/chart-tool.ts'

const chrome = existsSync('/Applications/Google Chrome.app'), KIT = new URL('../../app/src/main/assets/page/', import.meta.url)
/** As UnfinishedJson in the app: what is open is closed, and a last value that may go on is left out. */
export function unfinished(text: string): any {
  let at = 0
  const END = Symbol(), space = () => { while (/\s/.test(text[at] ?? '')) at++ }
  const str = () => { let out = ''; at++; while (at < text.length) { const c = text[at++]; if (c === '"') return out; if (c === '\\') { const e = text[at++]; out += e === 'n' ? '\n' : e === 'u' ? String.fromCharCode(parseInt(text.slice(at, at += 4), 16)) : e } else out += c } return END }
  const value = (): any => { space(); const c = text[at]; if (c === undefined) return END
    if (c === '{') { const o: any = {}; at++; for (;;) { space(); if (at >= text.length) return o; if (text[at] === '}') { at++; return o } if (text[at] === ',') { at++; continue } const k = str(); if (k === END) return o; space(); if (text[at] !== ':') return o; at++; const v = value(); if (v === END) return o; o[k as string] = v } }
    if (c === '[') { const a: any[] = []; at++; for (;;) { space(); if (at >= text.length) return a; if (text[at] === ']') { at++; return a } if (text[at] === ',') { at++; continue } const v = value(); if (v === END) return a; a.push(v) } }
    if (c === '"') return str()
    const m = /^(-?[\d.eE+-]+|true|false|null)/.exec(text.slice(at)); if (!m || at + m[0].length >= text.length) return END; at += m[0].length; return JSON.parse(m[0]) }
  const v = value(); return v === END ? null : v
}
const words = { title: 'The worst is over before sunrise', under: 'Phoenix, hour by hour', from: 'National Weather Service.' }
const curve = { x: { from: 20, to: 44, ticks: [[20, '8 PM'], [32, '8 AM'], [44, '8 PM']] }, rows: [{ group: 'Chance of rain', first: true }, { height: 170, y: { from: 0, to: 110, ticks: [0, [50, '50%'], [100, '100%']] }, marks: [{ area: [[20, 7], [22, 34], [24, 84], [25, 99], [27, 91], [30, 30], [33, 31], [38, 11], [44, 1]], tone: 'accent' }, { line: [[20, 7], [22, 34], [24, 84], [25, 99], [27, 91], [30, 30], [33, 31], [38, 11], [44, 1]], tone: 'accent' }, { point: [25, 99], text: ['99%'] }] }, { group: 'Temperature' }, { height: 130, y: { from: 45, to: 75, ticks: [[50, '50°F'], [70, '70°F']] }, marks: [{ line: [[20, 65], [26, 58], [31, 53], [39, 64], [44, 54]], tone: 'b' }, { point: [31, 53], text: ['53°'] }] }] }
const table = { x: { hours: true, from: 18, count: 9 }, span: { from: 19, to: 24, text: 'best' }, rows: [{ name: 'Cloud', unit: '%', cells: [0, 0, 0, 2, 3, 7, 25, 45, 90], limits: [10, 30, 60] }, { name: 'Gusts', unit: 'mph', cells: [25, 28, 29, 29, 29, 29, 30, 32, 35], limits: [12, 20, 35] }, { name: 'Moon', strip: [{ to: 21, tone: 'dark' }, { to: 27, tone: 'moon', text: 'up' }] }], key: [['good', 'good'], ['bad', 'bad']] }
const bars = { x: { from: 0, to: 60, ticks: [0, 30, 60] }, rows: [{ name: 'Buy', above: 1, note: '$52k', bar: [{ to: 36, tone: 'soft', text: '$36k gone' }, { from: 36, to: 52, tone: 'accent' }] }, { name: 'Lease', above: 1, note: '$41k', bar: [{ to: 41, tone: 'accent' }] }] }

test('a chart grows while it is written: nothing that stands vanishes, and the end is the chart as it is drawn at once', { skip: !chrome && 'needs Chrome' }, async t => {
  const browser = await chromium.launch({ channel: 'chrome', headless: true }); t.after(() => browser.close())
  const [css, chartCss, js, chartJs, grow] = await Promise.all(['kit.css', 'chart.css', 'kit.js', 'chart.js', 'grow.js'].map(f => readFile(new URL(f, KIT), 'utf8')))
  const open = async (body: string) => { const page = await browser.newPage({ viewport: { width: 391, height: 760 } }), errors: string[] = []; page.on('pageerror', e => errors.push(e.message)); await page.setContent(`<!doctype html><html class="light"><head><style>${css}</style><style>${chartCss}</style><script>${js}</script><script>${chartJs}</script><script>${grow}</script></head><body>${body}</body></html>`); await page.waitForTimeout(150); return { page, errors } }
  const shapes = `[...document.querySelectorAll('#c svg>*:not(defs)')].map(e=>{const c=e.cloneNode(true);c.removeAttribute('style');return c.outerHTML})`
  for (const [name, spec] of Object.entries({ curve, table, bars })) {
    const text = JSON.stringify(spec), half = (n: number) => { const s = unfinished(text.slice(0, n)); return s?.x && s.rows?.length ? chartPage(words as any, { ...s, unfinished: true }) : null }
    let from = 1; while (!half(from)) from++
    const { page, errors } = await open(half(from)!); let parts = 0, texts: string[] = []
    for (let n = from; n < text.length; n += 7) {
      const html = half(n); if (!html) continue
      assert.equal(await page.evaluate(h => (window as any).pi.grow(h, false), html), 'ok')
      const now = await page.evaluate(() => ({ n: document.querySelectorAll('#c svg>*:not(defs)').length, texts: [...document.querySelectorAll('#c svg text')].map(e => e.textContent!) }))
      // Words of a closed value stay. What counts as a part only grows, but for ticks that give way to others and cells that are joined.
      assert.ok(now.n >= parts - 3, `${name} at ${n}: ${parts} parts, then ${now.n}`); for (const x of texts.filter(x => /[a-z]{4}/i.test(x))) assert.ok(now.texts.includes(x), `${name} at ${n}: ${x} is gone`); parts = now.n; texts = now.texts
      // A line that is there stays the very same one, also when its colour comes after its values.
      assert.equal(await page.evaluate(() => { const w = window as any, now = [...document.querySelectorAll('#c path[fill=none]')].filter(e => !e.getAttribute('style')!.includes('--line')), ok = (w.lines ?? []).every((e: any) => now.includes(e)); w.lines = now; return ok }), true, `${name} at ${n}: a line was drawn anew`)
    }
    await page.evaluate(() => { (window as any).one = document.querySelector('#c svg') })
    const full = chartPage(words as any, spec); assert.equal(await page.evaluate(h => (window as any).pi.grow(h, true), full), 'ok'); await page.waitForTimeout(700)
    assert.equal(await page.evaluate(() => (window as any).one === document.querySelector('#c svg')), true, 'it is the same drawing'); assert.deepEqual(errors, [])
    // The page may be there before anything is written: the first values are seen at once in it.
    const warm = await open('<i id="pi-wait"></i>'); assert.equal(await warm.page.evaluate(h => (window as any).pi.grow(h, false), half(text.length >> 1) ?? half(text.length - 1)!), 'ok'); assert.ok(await warm.page.evaluate(() => document.querySelectorAll('#c svg>*').length) > 2); assert.equal(await warm.page.evaluate(() => document.getElementById('pi-wait')), null); assert.deepEqual(warm.errors, [])
    const at = await open(full); await at.page.waitForTimeout(150); assert.deepEqual(await page.evaluate(shapes), await at.page.evaluate(shapes), name)
    // Looked at again and put right: changed in its place, without being loaded again.
    const other = structuredClone(spec) as any; if (other.rows[1].marks) other.rows[1].marks[2].text = ['almost certain']; else other.rows[0].name = 'Sky'
    assert.equal(await page.evaluate(h => (window as any).pi.grow(h, true), chartPage(words as any, other)), 'ok'); assert.match(await page.evaluate(() => document.querySelector('#c')!.textContent!), /almost certain|Sky/)
  }
})
