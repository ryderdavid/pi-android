// look.mjs <folder> [names]: every page of that run, as the app would hold it: at 412, 330 and in the dark; pressed, dragged, played
import { createRequire } from 'node:module'
import { readFileSync, writeFileSync, mkdirSync, readdirSync, existsSync, symlinkSync } from 'node:fs'
const { chromium } = createRequire('/Users/ryder/Code/pi-studio-extensions/packages/pi-design-boards/src/render.ts')('playwright-core')
const [dir, only = '.'] = process.argv.slice(2), here = process.cwd() + '/', out = here + 'out-' + dir + '/'; mkdirSync(out, { recursive: true }); try { symlinkSync(here + dir + '/pictures', out + 'pictures') } catch {}
const font = 'data:font/woff2;base64,' + readFileSync('/Volumes/WorkStore/Code/pi-android/design/boards/research-tab/assets/roboto.woff2').toString('base64')
const css = readFileSync('kit.css', 'utf8').replace('FONT', font), js = readFileSync('kit.js', 'utf8')
export const doc = (body, dark) => `<!doctype html><html class="${dark ? 'dark' : ''}"><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob: file:; font-src data:"><meta name="viewport" content="width=device-width,initial-scale=1"><style>${css}</style><script>${js}</script></head><body>${body}</body></html>`
const br = await chromium.launch({ channel: 'chrome' })
for (const f of readdirSync(dir).filter(f => f.endsWith('.md') && new RegExp(only).test(f))) {
  const n = f.slice(0, -3), t = readFileSync(`${dir}/${f}`, 'utf8'), m = /^```page\s*\n([\s\S]*?)^```/m.exec(t), meta = JSON.parse(readFileSync(`${dir}/${n}.json`, 'utf8'))
  if (!m) { console.log(n, '| no page |', Math.round(meta.seconds) + ' s |', t.slice(0, 90).replace(/\n/g, ' ')); continue }
  const errors = [], report = []
  for (const [w, dark] of [[412, 0], [330, 0], [412, 1]]) {
    const c = await br.newContext({ viewport: { width: w, height: 900 }, deviceScaleFactor: 2, hasTouch: true, isMobile: true }), p = await c.newPage()
    p.on('pageerror', e => errors.push(e.message)); p.on('console', x => x.type() === 'error' && errors.push(x.text().slice(0, 160)))
    writeFileSync(out + n + '.html', doc(m[1], dark)); await p.goto('file://' + out + n + '.html'); await p.waitForTimeout(700)
    const tag = w + (dark ? 'd' : ''); await p.screenshot({ path: `${out}${n}-${tag}.png`, fullPage: true })
    report.push(await p.evaluate(() => { const W = innerWidth, over = document.documentElement.scrollWidth - W, small = [...document.querySelectorAll('svg text,span,p,b,button,label')].filter(e => e.textContent.trim() && !e.children.length).map(e => { const r = e.getBoundingClientRect(), s = e.ownerSVGElement ? parseFloat(getComputedStyle(e).fontSize) * (e.getScreenCTM()?.a ?? 1) : parseFloat(getComputedStyle(e).fontSize); return { t: e.textContent.trim().slice(0, 24), s, r } }).filter(x => x.r.width)
      const hit = []; for (let i = 0; i < small.length; i++) for (let j = i + 1; j < small.length; j++) { const a = small[i].r, b = small[j].r, x = Math.min(a.right, b.right) - Math.max(a.left, b.left), y = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top); if (x > 4 && y > 5) hit.push(small[i].t + ' × ' + small[j].t) }
      return `${W}: high ${document.body.scrollHeight}${over > 1 ? ' WIDER ' + over : ''} least ${Math.min(...small.map(x => x.s)).toFixed(1)}px cut ${small.filter(x => x.r.right > W + 1 || x.r.left < -1).map(x => x.t).slice(0, 3).join(',') || 0}${hit.length ? ' OVER ' + hit.slice(0, 3).join('; ') : ''}` }))
    if (w === 412 && !dark) { let k = 0; const all = await p.locator('button,input[type=range]').count()
      for (let i = 0; i < Math.min(all, 9); i++) { const e = p.locator('button,input[type=range]').nth(i); if (!await e.isVisible()) continue
        if (await e.evaluate(x => x.tagName) === 'INPUT') await e.evaluate(x => { x.value = +x.min + (x.max - x.min) * .85; x.dispatchEvent(new Event('input', { bubbles: true })); x.dispatchEvent(new Event('change', { bubbles: true })) }); else await e.evaluate(x => x.click())
        await p.waitForTimeout(i ? 700 : 1500); if (k < 4) await p.screenshot({ path: `${out}${n}-do${k++}.png`, fullPage: true }) }
      const a = await p.locator('.art').first().boundingBox().catch(() => null); if (a) { await p.mouse.move(a.x + a.width * .3, a.y + a.height * .5); await p.mouse.down(); await p.mouse.move(a.x + a.width * .72, a.y + a.height * .5, { steps: 6 }); await p.mouse.up(); await p.waitForTimeout(200); await p.screenshot({ path: `${out}${n}-drag.png`, fullPage: true }) } }
    await c.close() }
  console.log(n, `| ${meta.model.id} ${Math.round(meta.seconds)} s | ${m[1].length} characters |`, errors.length ? 'ERRORS ' + [...new Set(errors)].slice(0, 3).join(' / ') : 'no errors', '|', report.join(' | ')) }
await br.close()
