// Writes every screen of this board: node build.mjs. All content is invented.
import { writeFileSync, readFileSync } from 'node:fs'
const base = readFileSync('../assistant-primitives/a/theme.css', 'utf8').split('/* space */')[0]
const I = (d, c = '') => `<svg viewBox="0 0 24 24" aria-hidden="true" class="${c}">${d}</svg>`
const cal = I('<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>')
const dots = I('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>')
const down = I('<path d="m6 9 6 6 6-6"/>', 'chev'), up = I('<path d="m6 15 6-6 6 6"/>', 'chev')
const css = `
.scr{--track:rgba(80,102,109,.17);--sel:rgba(53,108,134,.15);--moon:#B9A66C;--moonoff:rgba(80,102,109,.22)}
.scr.dark{--track:rgba(157,178,183,.2);--sel:rgba(108,180,212,.2);--moon:#E9DDB4;--moonoff:rgba(157,178,183,.24)}
:root{--cell:78px;--next:24px}
.feed{gap:10px}.more{align-self:flex-end;width:48px;height:48px;flex:none;display:grid;place-items:center;color:var(--muted);margin:-10px 0 -14px}.more svg{stroke-width:2.8}
.nx{padding:0 14px 12px}.nx small{display:block;font-size:13px;line-height:18px;color:var(--accent);font-weight:600}.nx b{display:block;font-size:var(--next);line-height:1.22;font-weight:700;letter-spacing:-.01em}.nx span{display:block;color:var(--muted);font-size:14px;line-height:20px}
.band{display:flex;gap:8px;align-items:center;margin:0 14px 10px;font-size:13px;line-height:18px;color:var(--muted)}
.strip{display:grid;grid-template-columns:repeat(7,1fr);margin:0 4px 4px}
.d{min-height:var(--cell);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;border-radius:12px;color:var(--muted);font-size:12px;line-height:15px}.d b{font-size:17px;line-height:20px;color:var(--text);font-weight:600}.d.on{background:var(--sel)}.d.now span{color:var(--accent);font-weight:700}.d.past{opacity:.62}
.moon{width:15px;height:15px;stroke:none}.pips{height:6px;display:flex;gap:3px}.pips i{width:6px;height:6px;border-radius:50%;background:var(--accent)}.pips i.un{background:none;box-shadow:inset 0 0 0 1.5px var(--accent)}.pips i.q{width:auto;height:auto;background:none;font-size:12px;line-height:6px;color:var(--warn);font-weight:700}
.dayh{display:flex;align-items:baseline;gap:8px;padding:12px 14px 0;border-top:1px solid var(--line)}.dayh b{flex:1;font-weight:600;font-size:15px}.dayh small{font-size:12.5px;color:var(--muted)}
.lt{width:100%;min-height:48px;padding-bottom:12px;margin-top:4px}.lt .chev{align-self:center;margin:0}.tr{position:relative;height:10px;border-radius:5px;background:var(--track);margin:8px 14px 0}.tr i{position:absolute;top:0;height:10px;min-width:10px;border-radius:5px;background:var(--accent)}.tr i.un{background:var(--card);box-shadow:inset 0 0 0 2px var(--accent)}.tr u{position:absolute;top:-3px;height:16px;width:2px;background:var(--text);border-radius:1px}
.hrs{display:flex;justify-content:space-between;margin:3px 14px 0;font-size:11.5px;line-height:15px;color:var(--muted)}
.e{width:100%;display:grid;grid-template-columns:66px 1fr 20px;gap:0 10px;padding:8px 12px 8px 14px;min-height:48px;align-items:start}.e time{font-weight:600;font-variant-numeric:tabular-nums;line-height:21px}.e b{font-weight:500;font-size:15px;line-height:21px;display:block}.e small{display:block;font-size:13px;line-height:18px;color:var(--muted)}.chev{color:var(--dimt);margin-top:3px}.e.off b,.e.off time{text-decoration:line-through;color:var(--muted)}
.e p{font-size:14px;line-height:20px;padding-top:5px}
.bdg{display:inline-block;border-radius:7px;padding:1px 7px;font-size:12px;line-height:18px;font-weight:600;background:var(--warnbg);color:var(--warn);vertical-align:1px}.bdg.m{background:var(--track);color:var(--muted)}.bdg.a{background:var(--sel);color:var(--text)}.bdg.k{background:color-mix(in srgb,var(--ok) 18%,transparent);color:var(--ok)}
.nr{padding:10px 14px 12px;display:flex;gap:9px;border-top:1px solid var(--line);font-size:13px;line-height:18px;color:var(--muted)}.nr svg{color:var(--warn);margin-top:1px}
.ln{width:100%;display:grid;grid-template-columns:34px 1fr;gap:0 12px;align-items:center;padding:7px 14px 7px 10px;min-height:calc(var(--cell) - 20px);border-top:1px solid var(--line)}.ln .dt{text-align:center;color:var(--muted);font-size:12px;line-height:15px}.ln .dt b{display:block;font-size:17px;line-height:20px;color:var(--text);font-weight:600}.ln .tr{margin:0}.ln .tx2{display:block;font-size:13.5px;line-height:18px;margin-top:5px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.ln .tx2.z{color:var(--muted)}.ln.now .dt{color:var(--accent);font-weight:700}.ln.past{opacity:.62}.ln s{color:var(--muted)}.tr.hat{background:repeating-linear-gradient(135deg,var(--track) 0 3px,transparent 3px 7px)}
.lh{display:grid;grid-template-columns:34px 1fr;gap:0 12px;padding:0 14px 4px 10px}.lh .hrs{margin:0;grid-column:2}.ln.sel{background:var(--sel)}.ins{background:var(--sel);padding-bottom:4px}.ins .e{padding-left:56px;grid-template-columns:62px 1fr 20px}
.ch{display:flex;align-items:center;gap:8px;margin:-2px 0 0;padding:0 2px 0 6px;font-size:13px;line-height:18px;color:var(--muted);min-height:48px}.ch span{flex:1}.ch .tb{margin-right:-4px}
.d.on,.ln.sel,.ins{--muted:var(--text);--accent2:var(--text)}.d.on.now span,.ln.sel.now .dt{color:var(--text)}
.small{--cell:52px}.small.as-lines{--cell:60px}.small .d{gap:2px}
.old{max-height:178px;overflow:hidden;position:relative;border-radius:16px}
.scrim{position:absolute;inset:0;background:rgba(20,30,34,.42)}.sheet{position:absolute;left:0;right:0;bottom:0;background:var(--page);border-radius:26px 26px 0 0;padding:10px 0 calc(var(--nb) + 10px)}.grab{width:36px;height:4px;border-radius:2px;background:var(--dimt);opacity:.45;margin:0 auto 14px}
.sheet h2{font-size:20px;line-height:26px;font-weight:600;padding:0 18px}.sheet .sub{padding:2px 18px 12px;color:var(--muted)}.sheet h3{font-size:15px;line-height:20px;font-weight:600;padding:18px 18px 6px}
.g{margin:0 14px;background:var(--card);border-radius:16px;box-shadow:inset 0 0 0 1px var(--line)}.v{display:flex;gap:10px;align-items:center;min-height:58px;padding:8px 6px 8px 14px}.v+.v{border-top:1px solid var(--line)}.v>span{flex:1;min-width:0}.v b{display:block;font-weight:500;font-size:15px;line-height:20px}.v small{display:block;font-size:13px;line-height:18px;color:var(--muted)}.v .bdg{margin-right:8px}
.full{position:static;min-height:100vh;overflow:visible;padding:calc(var(--st) + 10px) 14px calc(var(--nb) + 12px)}.full h1{font-size:22px;line-height:28px;font-weight:700;padding:0 4px}.full .lead{padding:4px 4px 14px;color:var(--muted)}
.bl{display:grid;grid-template-columns:1fr 1fr;gap:10px}.b{background:var(--card);border-radius:16px;box-shadow:inset 0 0 0 1px var(--line);padding:12px;display:flex;flex-direction:column;min-width:0}.b.w{grid-column:1/-1}.b .dm{min-height:62px;display:flex;flex-direction:column;justify-content:center;gap:6px;margin-bottom:10px}.b b.n{font-weight:600;font-size:14.5px}.b p{font-size:13px;line-height:18px;color:var(--muted)}.b .tr,.b .hrs{margin-left:0;margin-right:0}.b .cell{border-radius:10px;background:var(--sel);height:26px}.fig{font-size:28px;line-height:30px;font-weight:700}
.have{margin-top:14px;padding:0 4px;font-size:13px;line-height:19px;color:var(--muted)}
.wide .feed{padding:8px 20px 16px;justify-content:flex-end}.col{width:100%;max-width:680px;margin:0 auto;display:flex;flex-direction:column;gap:10px}.wide .cmp{width:calc(100% - 40px);max-width:680px;margin-left:auto;margin-right:auto}.wide .cols{display:grid;grid-template-columns:1fr 1fr;border-top:1px solid var(--line)}.wide .cols .dayh:not(.lt){border-top:0}.wide .cols>div+div{border-left:1px solid var(--line)}.scr.wide{flex-direction:column}
`
const days = [
  { n: 'Mon', d: 4, m: 14, past: 1, ev: [{ t: '9:00', s: 9, e: 10, n: 'Plumber' }] },
  { n: 'Tue', d: 5, m: 7, now: 1, ev: [{ t: '2:30 PM', s: 14.5, e: 15.25, n: 'Dentist', sub: 'Until 3:15 PM, second floor', x: 'Bring the insurance card. Parking is behind the building.' }, { t: '6:30 PM', s: 18.5, e: 20, n: 'Parent evening', un: 1, sub: 'School library' }] },
  { n: 'Wed', d: 6, m: 3, ev: [] },
  { n: 'Thu', d: 7, m: 0, ev: [{ t: '12:30 PM', s: 12.5, e: 13.5, n: 'Lunch with Priya', sub: 'Until 1:30 PM' }, { t: '4:00 PM', s: 16, e: 17, n: 'Piano lesson', off: 1, sub: 'Cancelled by the teacher' }] },
  { n: 'Fri', d: 8, m: 1, ev: [{ t: '5:00 PM', s: 17, e: 17, n: 'Pick up the repaired bike and the spare key from the shop', sub: 'They close at 5:30 PM' }] },
  { n: 'Sat', d: 9, m: 4, nr: 1, ev: [] }, { n: 'Sun', d: 10, m: 9, nr: 1, ev: [] },
]
const moon = (p, wax) => { const r = 9, k = p / 100, rx = Math.abs(1 - 2 * k) * r; return `<svg class="moon" viewBox="0 0 20 20" role="img" aria-label="Moon ${p}% lit"${wax ? ' style="transform:scaleX(-1)"' : ''}><circle cx="10" cy="10" r="9" fill="var(--moonoff)"/><path fill="var(--moon)" d="M10 1A9 9 0 0 0 10 19A${rx} 9 0 0 ${k >= .5 ? 0 : 1} 10 1Z"/></svg>` }
const at = h => ((h - 6) / 16 * 100).toFixed(1)
const track = (d, cls = '') => `<div class="tr ${d.nr ? 'hat' : ''} ${cls}">${d.ev.filter(e => !e.off).map(e => `<i class="${e.un ? 'un' : ''}" style="left:${at(e.s)}%;width:${((e.e - e.s) / 16 * 100).toFixed(1)}%"></i>`).join('')}${d.now ? `<u style="left:${at(11.33)}%"></u>` : ''}</div>`
const hrs = '<div class="hrs"><span>6 AM</span><span>10</span><span>2 PM</span><span>6</span><span>10 PM</span></div>'
const ev = (e, open) => `<button class="e ${e.off ? 'off' : ''}" data-id="event-${e.n.split(' ')[0].toLowerCase()}" aria-expanded="${!!open}"><time>${e.t}</time><span><b>${e.n}</b><small>${e.un ? '<i class="bdg">Not confirmed</i> ' : ''}${e.sub ?? ''}</small>${open ? `<p>${e.x}</p>` : ''}</span>${open ? up : e.x ? down : ''}</button>`
const head = `<div class="kh">${cal}<b>Your week</b><span class="meta">Jan 4–10</span></div>`
const next = '<div class="nx" data-id="next"><small>Next, in 3 h 10 min</small><b>Dentist</b><span>Today, 2:30 to 3:15 PM</span></div>'
const band = `<div class="band" data-id="all-week">${I('<path d="M4 12h16M4 12l3-3M4 12l3 3M20 12l-3-3M20 12l-3 3"/>')}Grandma visits, until Friday</div>`
const strip = (sel, plain) => `<div class="strip" data-id="days">${days.map(d => `<button class="d ${d.now ? 'now' : ''} ${d.past ? 'past' : ''} ${sel === d.d ? 'on' : ''}" data-id="day-${d.d}"><span>${d.n}</span><b>${d.d}</b>${plain ? '' : moon(d.m, d.d > 7)}<span class="pips">${d.nr ? '<i class="q">?</i>' : d.ev.filter(e => !e.off).map(e => `<i class="${e.un ? 'un' : ''}"></i>`).join('')}</span></button>`).join('')}</div>`
const name = d => (d.now ? 'Today, ' : '') + { Mon: 'Monday', Tue: 'Tuesday', Wed: 'Wednesday', Thu: 'Thursday', Fri: 'Friday' }[d.n] + ' ' + d.d
const day = (d, open) => `<div data-id="list-${d.d}"><div class="dayh"><b>${name(d)}</b><small>Moon ${d.m}%</small></div>${track(d)}${hrs}${d.ev.map((e, i) => ev(e, open === i)).join('')}</div>`
const later = ds => ds.map(d => `<button class="dayh lt" data-id="later-${d.d}"><b>${name(d)}</b><small>${d.ev.filter(e => !e.off).length} event</small>${down}</button>`).join('')
const notRead = `<div class="nr" data-id="not-read">${I('<circle cx="12" cy="12" r="9"/><path d="M12 8v5M12 16v.5"/>')}<span>Saturday and Sunday were not read from the calendar yet, so they may not be free.</span></div>`
const line = (d, o = {}) => `<button class="ln ${d.now ? 'now' : ''} ${d.past ? 'past' : ''} ${o.sel ? 'sel' : ''}" data-id="day-${d.d}"><span class="dt">${d.n}<b>${d.d}</b></span><span style="min-width:0">${track(d)}${o.sel ? '' : d.nr ? '<span class="tx2 z">Not read yet</span>' : d.ev.length ? `<span class="tx2">${d.ev.map(e => e.off ? `<s>${e.n}</s>` : e.un ? `${e.n}?` : e.n).join(' · ')}</span>` : '<span class="tx2 z">Nothing planned</span>'}</span></button>`
const lh = `<div class="lh">${hrs}</div>`
const card = {
  strip: { week: head + next + band + strip() + day(days[1]) + day(days[3]).replace(/<div class="tr[\s\S]*?<\/div><div class="hrs">[\s\S]*?<\/div>/, '') + later([days[4]]) + notRead,
    day: head + next + band + strip(5) + day(days[1], 0), small: head + next + strip(null, 1) + day(days[1]) + later([days[3], days[4]]),
    wide: head + next + band + strip() + `<div class="cols">${day(days[1], 0)}<div>${day(days[3])}${later([days[4]])}</div></div>` + notRead },
  lines: { week: head + next + band + lh + days.map(d => line(d)).join(''),
    day: head + next + band + lh + days.map(d => line(d, { sel: d.d === 5 }) + (d.d === 5 ? `<div class="ins">${d.ev.map((e, i) => ev(e, i === 0)).join('')}</div>` : '')).join(''),
    small: head + next + lh + days.map(d => line(d)).join(''),
    wide: head + next + band + lh + days.map(d => line(d, { sel: d.d === 5 }) + (d.d === 5 ? `<div class="ins">${d.ev.map((e, i) => ev(e, i === 0)).join('')}</div>` : '')).join('') },
}
const K = (html, c = '') => `<section class="k ${c}" data-id="week-agenda">${html}</section>`
const more = `<button class="more" data-id="card-menu" aria-label="Card options">${dots}</button>`
const top = `<header class="top"><div class="cap t">${I('<path d="M4 6h16M4 12h16M4 18h10"/>')}<span><b>Assistant</b><small>Here</small></span></div><div class="cap">${I('<circle cx="12" cy="5" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="12" cy="19" r="1"/>')}</div></header>`
const cmp = `<div class="cmp">Message…<i>${I('<path d="m5 12 7-7 7 7M12 19V5"/>')}</i></div>`
const chat = (body, c = '') => `<main class="scr ${c}">${top}<div class="feed" data-id="chat">${body}</div>${cmp}</main>`
const B = (n, p, dm, w) => `<div class="b ${w ? 'w' : ''}" data-id="block-${n.toLowerCase().replace(/ /g, '-')}"><div class="dm">${dm}</div><b class="n">${n}</b><p>${p}</p></div>`
const mini = '<div class="strip" style="margin:0">' + days.slice(1, 4).map((d, i) => `<span class="d ${i ? '' : 'on'}" style="min-height:48px;gap:1px"><span>${d.n}</span><b>${d.d}</b></span>`).join('') + '</div>'
const blocks = `<main class="scr full"><h1>The new building blocks</h1><p class="lead">The assistant puts them together. The app draws them, in your theme and text size.</p><div class="bl">${[
  B('Words', 'One of the app’s text sizes and tones, struck out if needed', '<span class="fig">Dentist</span><span style="color:var(--muted)">Second floor</span>'),
  B('Moment', 'A time in your format, or how long until then', '<b style="font-size:16px">2:30 PM</b><span style="color:var(--accent);font-weight:600">in 3 h 10 min</span>'),
  B('Time track', 'Hours with blocks, open-ended ones, and now', track(days[1]) + hrs, 1),
  B('Grid', 'Equal columns that wrap when they get too narrow', '<div style="display:grid;grid-template-columns:repeat(4,1fr);gap:6px">' + '<i class="cell"></i>'.repeat(8) + '</div>'),
  B('Drawing', 'Lines, arcs, circles and paths that follow the data', `<div style="display:flex;gap:9px">${[4, 30, 50, 78, 100].map(p => moon(p).replace('class="moon"', 'style="width:24px;height:24px;stroke:none"')).join('')}</div>`),
  B('Repeat', 'One part for each item: filtered, sorted, the first few', `<div style="display:grid;grid-template-columns:62px 1fr;font-size:14px"><b>12:30</b><span>Lunch</span><b>4:00</b><s>Piano</s></div>`),
  B('If', 'Shows a part only when something is true', '<span><i class="bdg">Not confirmed</i></span><span style="font-size:13px;color:var(--muted)">only when it is not</span>'),
  B('Press', 'A tap that selects or filters, inside the card', mini.replace('repeat(7', 'repeat(3').replace('margin:0', 'margin:0;grid-template-columns:repeat(3,1fr)')),
  B('Fold', 'Opens and closes a part in place', `<span style="display:flex;justify-content:space-between;align-items:center"><b>Dentist</b>${up}</span><span style="font-size:13px">Bring the insurance card.</span>`),
  B('Badge', 'A state in a word or two', '<span><i class="bdg k">Confirmed</i></span><span><i class="bdg">Late</i> <i class="bdg a">New</i></span>'),
  B('Meter', 'How much of something, as a bar or a ring', `<div style="height:8px;border-radius:4px;background:var(--track)"><i style="display:block;height:8px;width:62%;border-radius:4px;background:var(--accent)"></i></div><span style="font-size:13px">62 of 100 pages</span>`),
  B('Box', 'A surface with a tone and a shape, to group or to mark', '<div style="background:var(--sel);border-radius:12px;padding:10px 12px;font-weight:600;font-size:14px">Leave by 2:05 PM</div>', 1),
].join('')}</div><p class="have">Already there: text, icon, picture, row, column, divider, tabs, buttons, choices, fields, sliders, dates and charts. Approvals, payments, logins and messages to others are not parts, and an element that imitates one is refused.</p></main>`
const learned = dir => `<main class="scr">${top}<div class="feed">${K(card[dir].small, 'small as-' + dir)}</div>${cmp}<div class="scrim"></div><section class="sheet" data-id="sheet"><div class="grab"></div><h2>Week agenda</h2><p class="sub">Made by your assistant. Seven days with their events, and what is next.</p><div class="g" data-id="versions"><div class="v"><span><b>Smaller days</b><small>You said: “make the days smaller”</small></span><i class="bdg a">In use</i></div><div class="v"><span><b>First version</b><small>Yesterday, 9:12 PM</small></span><button class="tb" data-id="use-first">Use this</button></div></div><h3>What you like</h3><div class="g" data-id="style"><div class="v"><span><b>The next thing large, everything else quiet</b><small>You said: “the next one can be bigger”</small></span><button class="ib2" aria-label="Edit or remove" style="width:48px;height:48px;display:grid;place-items:center;color:var(--muted)">${dots}</button></div><div class="v"><span><b>Times as 2:30 PM</b><small>You said: “no 24-hour times please”</small></span><button aria-label="Edit or remove" style="width:48px;height:48px;display:grid;place-items:center;color:var(--muted)">${dots}</button></div></div><p class="nt" style="padding:10px 18px 0">New cards follow these. Messages you already have stay as they are.</p></section></main>`
for (const dir of ['strip', 'lines']) {
  const w = (n, h) => writeFileSync(`${dir}/${n}.html`, h + '\n'), c = card[dir]
  writeFileSync(`${dir}/theme.css`, base + css)
  for (const [n, d] of [['built', ''], ['built-dark', 'dark']]) w(n, `<main class="scr full ${d}"><img data-id="photo" alt="The finished agenda, drawn by the new app on an emulator with invented events" src="../assets/built-${d || 'light'}.png" style="width:100%"></main>`)
  w('installed', chat(`<div class="me">What does my week look like?</div><p class="prose">Two things today. The weekend is still missing.</p><img data-id="photo" alt="The card drawn by the code of today’s app" src="../assets/installed-${dir}.png" style="width:100%;flex:none">${more}`))
  w('week', chat(`<div class="me">What does my week look like?</div><p class="prose">Two things today. The weekend is still missing.</p>${K(c.week, 'as-' + dir)}${more}`))
  w('day', chat(`<p class="prose">Two things today. The weekend is still missing.</p>${K(c.day, 'as-' + dir)}${more}`, 'dark'))
  w('feedback', chat(`<div class="me">Make the days smaller</div><p class="prose">Smaller now. The card further up stays as it was.</p>${K(c.small, 'small as-' + dir)}<div class="ch" data-id="changed"><span>Week agenda, version 2</span><button class="tb" data-id="undo">Undo</button><button aria-label="Card options" style="width:48px;height:48px;display:grid;place-items:center">${dots}</button></div>`))
  w('learned', learned(dir)); w('blocks', blocks)
  w('unfolded', chat(`<div class="col"><div class="me">What does my week look like?</div><p class="prose">Two things today. The weekend is still missing.</p>${K(c.wide, 'as-' + dir)}</div>`, 'wide'))
}
