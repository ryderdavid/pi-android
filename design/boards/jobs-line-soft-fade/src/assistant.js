// What reacts. Rules: openspec one-room, with the row replaced by one figure and the Team icon. Answers are invented.
const $ = (q, e = document) => e.querySelector(q), all = (q, e = document) => [...e.querySelectorAll(q)]
const scr = $('.scr'), talk = $('.talk'), input = $('.cmp input'), send = $('.send'), team = $('.team3'), stack = $('.stack'), veil = $('.veil')
let sel = HOW.sel, state = { ...HOW.state }, news = HOW.news.map(([w, kind]) => ({ w, kind })), follow = true
const el = html => { const t = document.createElement('template'); t.innerHTML = html; return t.content.firstElementChild }
const figure = (w, p) => $(`[data-f="${w}-${p}"]`, $('#figs').content).innerHTML
const down = () => { talk.scrollTop = talk.scrollHeight }
talk.addEventListener('scroll', () => { follow = talk.scrollHeight - talk.scrollTop - talk.clientHeight < 48 })
new ResizeObserver(() => { if (follow) down() }).observe(talk)
const add = e => { talk.append(e); if (follow) down(); return e }
const bubble = (t, mine) => { const e = el(`<div class="b ${mine ? 'mine' : ''}"></div>`); e.textContent = t; return e }
const line = (w, what, act, on) => { const e = el(`<div class="sp" data-id="now-${w}">${figure(w, w === 'captain' ? 'idle' : 'done')}<span><b>${D.N[w]}</b> ${what}</span>${act ? `<button>${act}</button>` : ''}</div>`); if (act) $('button', e).onclick = on; return e }
const jobLine = w => add(el(`<div class="r job" data-id="line-${w}">${figure(w, 'work')}<span><b>${D.JOB[w][0]}</b><small class="acc">${D.S[w]} · ${D.JOB[w][1]}</small></span></div>`))
let quiet
const note = t => { const n = $('.snack'); n.textContent = t; n.classList.add('on'); clearTimeout(quiet); quiet = setTimeout(() => n.classList.remove('on'), 2200) }

// ---- the top: one in the middle, the others in the icon, and whoever has something comes out of it
function top_() {
  for (const a of all('.act')) { const w = a.dataset.w; a.classList.toggle('on', w === sel); a.classList.toggle('busy', state[w] === 'work') }
  const at = Object.keys(D.JOB).filter(w => w !== sel && state[w] === 'work')
  team.classList.toggle('busy', at.length > 0); team.setAttribute('aria-label', at.length ? `Team, ${at.length} at work` : 'Team')
  for (const p of all('.pop')) if (!news.some(n => n.w === p.dataset.w)) p.remove()
  // Who comes out has something. Only one who needs him has a mark, and stands next to the icon.
  for (const n of news) if (!$(`.pop[data-w=${n.w}]`)) { const e = el(`<span class="pop" data-w="${n.w}">${figure(n.w, n.kind === 'ask' ? 'ask' : 'done')}${n.kind === 'ask' ? '<span class="mk">!</span>' : ''}</span>`), ask = $('.pop .mk'); n.kind !== 'ask' && ask ? ask.parentElement.before(e) : stack.append(e) }
  all('.pop').forEach((p, i, l) => { p.style.zIndex = 9 - i; p.style.marginLeft = i ? -Math.max(10, 36 - 80 / Math.max(1, l.length - 1)) + 'px' : '' })
  stack.hidden = !news.length; stack.setAttribute('aria-label', news.map(n => `${D.S[n.w]} ${n.kind === 'ask' ? 'needs you' : 'has an answer'}`).join(', '))
}
function show(w, s) {
  state[w] = s; $(`.act[data-w=${w}] .fig`).outerHTML = figure(w, s === 'work' ? 'work' : s === 'done' ? 'done' : 'idle')
  const l = all(`[data-id=line-${w}]`).at(-1)
  if (l && s === 'done' && !$('em', l)) { $('.ask', l)?.remove(); $('.fig', l).outerHTML = figure(w, 'done'); $('small', l).className = ''; $('small', l).textContent = D.S[w]; l.append(el(`<em>${D.tick}</em>`)) }
  if (l && s === 'ask' && !$('.ask', l)) { $('small', l).className = ''; $('small', l).textContent = D.S[w]; l.append(el('<span class="ask">Needs you</span>')) }
  top_()
}
/** He steps into the middle, and whoever stood there goes back into the icon. */
function give(w) {
  sel = w; news = news.filter(n => n.w !== w)
  $('.cmp .fig, .cmp .cl').outerHTML = w === 'captain' ? `<span class="cl">${D.cloud}</span>` : figure(w, 'idle'); input.placeholder = 'Message ' + D.N[w]; input.setAttribute('aria-label', input.placeholder); top_()
}
const comes = (w, kind) => { if (!news.some(n => n.w === w)) news.push({ w, kind }); top_() }
function take(w) {
  follow = true; const n = news.find(n => n.w === w); if (w === sel) return; give(w)
  if (!n) return add(line(w, w === 'captain' ? 'is back with you' : 'is with you'))
  add(line(w, n.kind === 'ask' ? 'has a question' : 'has an answer'))
  if (n.kind === 'ask') return void flow('The boathouse has a table for four at 5, right after the picnic. Shall I hold it until tomorrow?')
  if (w === 'silverbrook' && !talk.dataset.told) { talk.dataset.told = 1; return flow(SAY.silverbrook[0][1]) }
  flow(SAY[w].at(-1)[1])
}
stack.onclick = () => news.length === 1 ? take(news[0].w) : menu()
team.onclick = () => menu()

/** The app's own menu: whoever waits comes first, then who works, then the rest. */
function menu() {
  input.blur(); typing(false)
  const rank = w => news.some(n => n.w === w && n.kind === 'ask') ? -1 : news.some(n => n.w === w) ? 0 : w === sel ? 1 : w === 'captain' ? 2 : state[w] === 'work' ? 3 : 4
  const says = w => { const n = news.find(n => n.w === w); return n ? (n.kind === 'ask' ? ' · needs you' : ' · has an answer') : w !== sel && state[w] === 'work' ? ' · ' + D.JOB[w][1].toLowerCase() : '' }
  const who = Object.keys(D.N).sort((a, b) => rank(a) - rank(b))
  veil.innerHTML = `<div class="menu" role="menu">${who.map(w => `<button class="mi ${w === sel ? 'sel' : ''}" role="menuitem" data-w="${w}" data-id="menu-${w}">${figure(w, 'idle')}<span>${D.N[w]}${says(w)}</span>${w === sel ? D.tick : ''}</button>`).join('')}<hr><button class="mi" role="menuitem" data-id="menu-team" data-as-is="opens the team, as today">${D.users}<span>Open the team</span></button></div>`
  veil.hidden = false
}
veil.onclick = e => { const m = e.target.closest('.mi'); if (!m && e.target.closest('.menu')) return; veil.hidden = true; if (!m) return; m.dataset.w ? take(m.dataset.w) : note('Opens the team, as today') }
all('.act').forEach(a => { a.onclick = () => note(`Opens ${a.dataset.w === 'captain' ? 'his' : D.S[a.dataset.w] + '’s'} own page, as today`) })

// ---- the talk
function flow(text, then) {
  const e = add(el('<div class="b"></div>')), words = text.split(' '); let i = 0
  const more = () => { for (let k = 0; k < 2 && i < words.length; k++) { const s = document.createElement('span'); s.className = 'n'; s.textContent = (i ? ' ' : '') + words[i++]; e.append(s) } if (follow) down(); if (i < words.length) setTimeout(more, 60); else then?.() }
  more(); return e
}
const SAY = {
  tilly: [[/drain|hose/i, 'Yes, with a hose. The floor drain by the stairs is low enough for it.'], [/loud|noise|quiet|db/i, 'The 22-pint one has 42 dB, about as loud as a library. The other has 51, and that you would hear upstairs.'], [/keep|\?$/i, 'I’ll check that and tell you here.'], [/./, 'Two fit under the stairs. I’d take the 22-pint one: 42 dB, $189. The other is $30 cheaper, and you would hear it upstairs.']],
  pavo: [[/yes|hold|sure/i, 'Done. The table is yours until tomorrow at noon.'], [/dinner|eat|lunch/i, 'The place by the boathouse has a table at 5. Shall I hold it?'], [/./, 'The lake. Leave at 9, be there by 10:15, picnic on the east side, and home before 3 so everybody can rest before the stars.']],
  silverbrook: [[/./, 'Clear from 9 PM, with little wind. The Moon sets at 10:40, so start with the Pleiades and leave the faint ones for later.']],
  captain: [[/./, 'Noted. I’ll keep an eye on it.']],
}
const TOPIC = [['silverbrook', /\b(sky|stars?|moon|telescope|clouds?)\b/i], ['pavo', /\b(saturday|lake|picnic|dinner|weekend|trip)\b/i], ['tilly', /\b(dehumidifier|drain|loud|order|buy|pint)\b/i]]
const ENDS = /\b(thanks|thank you|that.s all)\b/i, NAMED = /^\s*(barnacles|tilly|pavo|silverbrook)\b[,:]?/i
const whom = t => { const n = NAMED.exec(t)?.[1].toLowerCase(); return n ? (n === 'barnacles' ? 'captain' : n) : ENDS.test(t) ? 'captain' : TOPIC.find(([, r]) => r.test(t))?.[0] ?? sel }
const said = (w, t) => SAY[w].find(([r]) => r.test(t))[1]
function answer(w, text) {
  show(w, 'work')
  return setTimeout(() => { const done = () => show(w, 'done')
    if (w !== sel) { done(); return comes(w, 'done') }
    if (w === 'tilly' && /\b(order|buy)\b/i.test(text)) return flow('This is the one, with everything it costs:', () => { order(add(el(D.ask))); done() })
    flow(said(w, text), done) }, 1300)
}
function say(text) {
  all('.sp button').forEach(b => { if (/^Keep/.test(b.textContent)) b.remove() })
  follow = true; add(bubble(text, true)); const from = sel, to = whom(text)
  if (from === 'captain') {
    if (to === 'captain') return setTimeout(() => flow(SAY.captain[0][1]), 700)
    // He hands it out. Whoever answers steps into the middle, unless he writes or talks with another one: then he comes out of the icon.
    return setTimeout(() => flow(`${D.S[to]} looks into it.`, () => { jobLine(to); show(to, 'work')
      setTimeout(() => { show(to, 'done'); if (input.value || sel !== 'captain') return comes(to, 'done'); give(to); add(line(to, 'has an answer')); flow(said(to, text)) }, 3600) }), 700)
  }
  if (to === 'captain') { give('captain'); add(line('captain', 'is back with you')); return setTimeout(() => flow(ENDS.test(text) ? 'Good. Everything you settled is noted.' : SAY.captain[0][1]), 700) }
  if (to !== from) {
    give(to); const l = add(line(to, 'took this', 'Keep with ' + D.S[from], () => { clearTimeout(timer); while (l.nextElementSibling) l.nextElementSibling.remove(); l.remove(); show(to, 'done'); give(from); answer(from, text) })), timer = answer(to, text)
    return
  }
  answer(to, text)
}
function order(card) {
  const [yes, no] = all('.two button', card), end = t => { $('.two', card).outerHTML = `<div class="said">${D.tick}${t}</div>` }
  yes.onclick = () => { end('Approved'); show('tilly', 'work'); setTimeout(() => { add(line('tilly', 'ordered it')); flow('Done. It comes on Friday.', () => show('tilly', 'done')) }, 1500) }
  no.onclick = () => { end('Refused'); setTimeout(() => flow('OK, I won’t order it.'), 700) }
}

// ---- tabs, message box, keyboard
all('.tab').forEach(t => { t.onclick = () => note(t.classList.contains('on') ? 'You are here' : `Opens ${t.textContent.trim()}, as today`) })
const drawn = () => { const on = !!input.value.trim(); $('i', send).innerHTML = on ? D.up : D.mic; send.setAttribute('aria-label', on ? 'Send' : 'Talk') }
function typing(on) { scr.classList.toggle('sm', on); $('.cmp').classList.toggle('foc', on); if (follow) down() }
input.onfocus = () => typing(true); input.oninput = drawn
input.onkeydown = e => { if (e.key === 'Enter') go(); if (e.key === 'Escape') { input.blur(); typing(false) } }
const go = () => { const t = input.value.trim(); if (!t) return note('Starts talking, as today'); input.value = ''; drawn(); say(t) }
send.onpointerdown = e => e.preventDefault(); send.onclick = go
talk.addEventListener('click', e => { if (!e.target.closest('button')) { input.blur(); typing(false) } })
$('.kb').onpointerdown = e => { if (!e.target.closest('.sug')) e.preventDefault() }
$('.kb').onclick = e => { const k = e.target.closest('b,span'); if (!k) return
  if (k.tagName === 'SPAN') input.value = k.textContent
  else if (k.dataset.k === 'back') input.value = input.value.slice(0, -1); else if (k.dataset.k === 'close') { input.blur(); return typing(false) }
  else input.value += k.dataset.k === 'space' ? ' ' : input.value ? k.textContent : k.textContent.toUpperCase()
  drawn(); input.focus() }

all('[data-note]').forEach(b => { b.onclick = () => note(b.dataset.note) })

// ---- what the screen begins with
top_()
if (HOW.draft) { input.value = HOW.draft; drawn() }
if (HOW.typing) typing(true)
if (HOW.menu) menu()
if (HOW.later) setTimeout(() => { if (state[HOW.later] === 'work' && sel !== HOW.later) { show(HOW.later, 'ask'); comes(HOW.later, 'ask') } }, 9000)
down()
