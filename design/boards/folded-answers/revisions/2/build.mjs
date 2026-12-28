// Writes every screen of this board: node build.mjs. All content is invented.
import { writeFileSync, readFileSync } from 'node:fs'
const base = readFileSync('../assistant-primitives/a/theme.css', 'utf8').split('/* space */')[0]
const I = (d, c = '') => `<svg viewBox="0 0 24 24" aria-hidden="true" class="${c}">${d}</svg>`
const css = `
:root{--sum:15.5px;--gap:8px}
.scr{--sel:rgba(53,108,134,.13)}.scr.dark{--sel:rgba(108,180,212,.16)}
.feed{gap:16px;justify-content:flex-start}.full{position:static;min-height:100vh;overflow:visible}.full .feed{overflow:visible;justify-content:flex-start}.full .feed>:first-child{margin-top:0}
.ans{display:flex;flex-direction:column;gap:var(--gap)}
.sum,.rest{padding:0 4px;font-size:var(--sum);line-height:1.5}.sum b,.rest b{font-weight:600}
.rest{display:flex;flex-direction:column;gap:12px;padding-top:6px}.rest[hidden]{display:none}.rest ul{margin:0;padding-left:20px;display:flex;flex-direction:column;gap:6px}
.ml{align-self:flex-start;min-height:48px;margin:-9px 0 -13px;padding:0 4px;display:inline-flex;align-items:center;gap:5px;color:var(--accent);font-weight:700;font-size:var(--sum)}.ml svg{width:17px;height:17px;stroke-width:2.6}
.hl{width:100%;min-height:48px;margin:-4px 0 -8px;padding:4px;display:flex;align-items:center;gap:8px;font-weight:700;font-size:var(--sum);line-height:1.4;color:var(--text)}.hl span{flex:1}.hl svg{width:20px;height:20px;color:var(--accent);stroke-width:2.4}
.ln2{display:none}[aria-expanded=true] .a{display:none}[aria-expanded=true] .b{display:inline}.b{display:none}[aria-expanded=true] svg{transform:rotate(180deg)}
.warn{display:flex;gap:9px;padding:0 4px;font-size:var(--sum);line-height:1.5}.warn svg{color:var(--warn);margin-top:4px;width:17px;height:17px}.warn b{font-weight:600}
.cp{display:grid;grid-template-columns:82px repeat(3,1fr);padding:0 6px 8px}.cp>*{padding:8px 6px;font-size:14px;line-height:19px;border-top:1px solid var(--line)}.cp>:nth-child(-n+4){border-top:0;font-weight:600}.cp .l{color:var(--muted);font-size:13px}.cp .p{background:var(--sel)}.cp .t{border-radius:10px 10px 0 0}.cp .z{border-radius:0 0 10px 10px}
.bars{padding:2px 14px 14px;display:flex;flex-direction:column;gap:9px}.bars div{display:grid;grid-template-columns:62px 1fr 44px;gap:10px;align-items:center;font-size:13.5px}.bars i{display:block;height:12px;border-radius:6px;background:color-mix(in srgb,var(--accent) 45%,transparent)}.bars .on i{background:var(--accent)}.bars b{font-weight:600;text-align:right}
.yn{display:flex;gap:8px;padding:2px 12px 12px}.yn .go{flex:1}.q{padding:0 14px 10px;font-size:15.5px;line-height:22px;font-weight:600}
.wide{flex-direction:column}.wide .feed{padding:8px 20px 16px}.col{width:100%;max-width:680px;margin:auto auto 0;display:flex;flex-direction:column;gap:16px}.wide .cmp{width:calc(100% - 40px);max-width:680px;margin-left:auto;margin-right:auto}
`
const script = `<script>document.querySelectorAll('[aria-controls]').forEach(b=>b.onclick=()=>{const r=document.getElementById(b.getAttribute('aria-controls')),o=b.getAttribute('aria-expanded')!=='true',p=b.closest('.scr').querySelector('.feed'),y=b.getBoundingClientRect().top;b.setAttribute('aria-expanded',o);r.hidden=!o;if(b.classList.contains('ml')){r.after(b);if(!o)p.scrollTop+=b.getBoundingClientRect().top-y}})</script>`
const down = I('<path d="m6 9 6 6 6-6"/>')
const card = (icon, title, meta, body, id) => `<section class="k" data-id="${id}"><div class="kh">${icon}<b>${title}</b><span class="meta">${meta}</span></div>${body}</section>`
const train = I('<rect x="5" y="3" width="14" height="14" rx="3"/><path d="M5 11h14M8 21l2-4M16 21l-2-4"/>'), chart = I('<path d="M4 20V10M10 20V4M16 20v-8M21 20H3"/>'), ask = I('<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .8-1 1.7M12 17v.3"/>'), alert = I('<path d="M12 4 2.8 20h18.4zM12 10v4M12 17v.3"/>')
const trains = card(train, 'Trains to the lake', 'Sat, Jan 9', `<div class="cp">${[['', '8:05', '10:15', '1:40'], ['Price', '$74', '$83', '$79'], ['Travel', '3 h 50', '2 h 40', '3 h 5'], ['Changes', '2', 'None', '1'], ['Arrives', '11:55', '12:55', '4:45']].map((r, i, a) => r.map((c, j) => `<span class="${j ? '' : 'l'} ${j === 2 ? 'p' + (i ? '' : ' t') + (i === a.length - 1 ? ' z' : '') : ''}">${c}</span>`).join('')).join('')}</div>`, 'trains')
const power = card(chart, 'Power by month', 'kWh', `<div class="bars">${[['Sep', 412, 58], ['Oct', 388, 54], ['Nov', 455, 64], ['Dec', 640, 90]].map(([m, v, w]) => `<div class="${m === 'Dec' ? 'on' : ''}"><span>${m}</span><i style="width:${w}%"></i><b>${v}</b></div>`).join('')}</div>`, 'power')
const yes = card(ask, 'Question', '', `<p class="q">Hold two seats on the 10:15 until tonight?</p><div class="yn"><button class="go">Yes</button><button class="go line">No</button></div>`, 'question')
const T = {
  t: { short: '<b>Take the 10:15.</b> It costs $9 more than the cheapest and has no change, which matters with the skis.', line: 'Take the 10:15: $9 more, and no change with the skis',
    rest: `<p>I compared the three trains that get you there before dark on Saturday.</p><ul><li><b>8:05</b> is the cheapest at $74, but you change twice. The second change is only 6 minutes.</li><li><b>10:15</b> is direct and takes 2 hours 40. It reaches the lake at 12:55, before the ski rental’s lunch break.</li><li><b>1:40</b> costs $79 with one change, and you arrive when the lifts are closing.</li></ul><p>Prices are for one adult and were read this morning. The 10:15 has a luggage rack in the last car, so sit there if you can.</p>` },
  p: { short: '<b>December was 41% higher than November.</b> Most of it is the heater in the garage.', line: 'December was 41% higher, mostly the garage heater',
    rest: `<p>The house used 640 kWh in December, after 455 in November. The rise began on December 6, the day the garage heater was turned on.</p><p>Between 11 PM and 6 AM the house now draws about 0.9 kW more than before. If the heater ran only while you work there, January would come out near 470 kWh.</p>` },
}
let n = 0
const fold = (dir, k, open) => { const t = T[k], id = `r${++n}`
  return dir === 'link'
    ? `<p class="sum" data-id="summary-${k}">${t.short}</p>${open ? '' : ''}${open ? `<div class="rest" id="${id}" data-id="full-${k}">${t.rest}</div>` : ''}<button class="ml" data-id="more-${k}" aria-expanded="${!!open}" aria-controls="${id}"><span class="a">More</span><span class="b">Less</span>${down}</button>${open ? '' : `<div class="rest" id="${id}" hidden data-id="full-${k}">${t.rest}</div>`}`
    : `<button class="hl" data-id="more-${k}" aria-expanded="${!!open}" aria-controls="${id}"><span>${t.line}</span>${down}</button><div class="rest" id="${id}" ${open ? '' : 'hidden'} data-id="full-${k}">${t.rest}</div>` }
const me = t => `<div class="me">${t}</div>`
const ans = (...x) => `<div class="ans" data-id="answer">${x.join('')}</div>`
const top = `<header class="top"><div class="cap t">${I('<path d="M4 6h16M4 12h16M4 18h10"/>')}<span><b>Assistant</b><small>Here</small></span></div><div class="cap">${I('<circle cx="12" cy="5" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="12" cy="19" r="1"/>')}</div></header>`
const cmp = `<div class="cmp">Message…<i>${I('<path d="m5 12 7-7 7 7M12 19V5"/>')}</i></div>`
const chat = (body, c = 'dark') => `<main class="scr ${c}">${top}<div class="feed" data-id="chat">${body}</div>${cmp}</main>${script}`
const late = `<p class="warn" data-id="warning">${alert}<span><b>The return on Sunday is not confirmed.</b> The railway has announced track work after 6 PM.</span></p>`
for (const dir of ['link', 'headline']) {
  const w = (f, h) => writeFileSync(`${dir}/${f}.html`, h + '\n')
  writeFileSync(`${dir}/theme.css`, base + css)
  const q = me('Which train should we take on Saturday?'), full = `<p class="sum">${T.t.short}</p><div class="rest">${T.t.rest}</div>`
  w('today', chat(q + ans(full, trains), 'dark full'))
  w('folded', chat(q + ans(trains, fold(dir, 't'))))
  w('open', chat(q + ans(trains, fold(dir, 't', 1)), 'dark full'))
  w('stays', chat(q + ans(trains, fold(dir, 't'), late) + yes))
  w('stream', chat(q + ans(trains, fold(dir, 't')) + me('And why was the power bill so high?') + ans(power, fold(dir, 'p')) + me('Thanks. Is the garage heater off now?') + `<p class="prose" data-id="plain">Yes. It went off at 9:40 this morning.</p>`, 'full'))
  w('unfolded', chat(`<div class="col">${q}${ans(trains, fold(dir, 't'))}${me('And why was the power bill so high?')}${ans(power, fold(dir, 'p'))}</div>`, 'dark wide'))
}
