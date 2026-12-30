(() => {
const START = document.body.querySelector('main').dataset.start, $ = s => document.querySelector(s);
const el = (tag, cls, html = '') => { const e = document.createElement(tag); e.className = cls; e.innerHTML = html; return e };
let query = '', current = 'opus', persist = false, searching = false, kb = false, letters = false, closed = false;
let pins = ['dsflash','glm54','glm52','glm53','neon','opus','sonnet','sol','astra','haiku'];
const sheet = $('.sheet'), base = $('.base'), finder = $('.finder'), found = $('.found'), field = $('.sf'), input = $('.sf input'), kbd = $('.kb');
const who = m => `<span class="who"><span class="mk">${L[m.lab]}</span>${m.via ? `<span class="via">${L[m.via]}</span>` : ''}</span>`;
const tile = k => { const m = M[k], on = k === current; return `<button class="tile press${on ? ' sel' : ''}" data-pick="${k}" data-id="tile-${k}" aria-label="${m.n}, ${m.p}">${who(m)}<b>${m.n}</b>${on ? `<span class="ck">${I.check}</span>` : ''}</button>` };
const row = (k, where) => { const m = M[k], on = k === current, pin = pins.includes(k); return `<div class="mr press${on ? ' sel' : ''}" role="button" tabindex="-1" data-pick="${k}" data-id="${where}-${k}">${who(m)}<div><b>${m.n}</b><code>${m.id}</code><p>${m.f.map(f => `<span>${f}</span>`).join('')}</p></div>${on ? `<span class="ck">${I.check}</span>` : ''}<button class="pn press${pin ? ' on' : ''}" data-pin="${k}" data-id="${where}-pin-${k}" aria-label="${pin ? 'Unpin' : 'Pin'} ${m.n}">${I.pin}</button></div>` };
function rows(where, q) {
  const words = q.trim().toLowerCase().split(/\s+/).filter(Boolean);
  const hit = Object.keys(M).filter(k => words.every(w => `${M[k].p} ${M[k].id} ${M[k].n}`.toLowerCase().includes(w)));
  if (!hit.length) { const d = el('div', 'none'); d.dataset.id = 'none'; const t = el('p', ''); t.textContent = `No models matching "${q}".`; d.append(t);
    d.insertAdjacentHTML('beforeend', '<span><button class="pill main press" data-as-is="opens Providers, as today">Connect Providers</button><button class="pill press" data-as-is="reads the list again, as today">Refresh</button></span>'); return d.outerHTML }
  const groups = {}; hit.forEach(k => (groups[M[k].p] ??= []).push(k));
  return Object.entries(groups).map(([p, ks]) => `<h3>${p}<i>${ks.length}</i></h3>` + ks.map(k => row(k, where)).join('')).join('');
}
function draw() {
  $('.tiles').innerHTML = pins.map(tile).join(''); $('.under').innerHTML = rows('row', ''); found.innerHTML = rows('found', query);
  $('.clear').hidden = !query; $('.ses').innerHTML = persist ? I.check + 'Set Default' : 'This Session'; $('.ses').classList.toggle('on', persist);
  $('.foot small').textContent = persist ? 'Will also be saved as the default for new sessions' : 'Current session only; tap top-right to save as default';
  $('.now').textContent = M[current].n;
}
/* PiListWithSearch: the field follows its place in the list and stops at the top. New: it also stops at the bottom, never over the footer. */
const TOP = 18, FIELD = 44;
function place() {
  const slot = $('.slot').offsetTop - base.scrollTop, y = Math.max(0, Math.min(slot, base.clientHeight - FIELD)), rest = base.offsetTop + y;
  if (!searching) finder.style.transform = `translateY(${rest}px)`;
  const top = slot <= 0 ? FIELD + 8 : 0, bottom = y < slot ? FIELD + 8 : 0;
  base.style.clipPath = `inset(${top ? top : -10}px 0 ${bottom ? bottom : 0}px 0)`; return slot;
}
let timer;
function search(on, still) {
  if (on === searching) return; clearTimeout(timer);
  if (on) { const slot = place(); finder.getBoundingClientRect(); found.scrollTop = Math.max(0, -slot); }
  else { found.scrollTop = 0; base.scrollTop = 0 }
  searching = on; finder.classList.toggle('still', !!still); finder.classList.add('cover'); sheet.classList.toggle('searching', on);
  base.inert = on; $('.head').inert = on; $('.foot').inert = on;
  if (on) finder.style.transform = `translateY(${TOP}px)`; else { place(); timer = setTimeout(() => finder.classList.remove('cover'), still ? 0 : 420) }
}
function keyboard(on, still) { kb = on; document.body.classList.toggle('kbup', on); kbd.classList.toggle('still', !!still); kbd.inert = !on; field.classList.toggle('on', on); size(); if (!on) input.blur() }
function size() { document.documentElement.style.setProperty('--kbh', (kb ? kbd.offsetHeight : 0) + 'px'); $('.voice').hidden = letters; $('.letters').hidden = !letters; document.documentElement.style.setProperty('--kbh', (kb ? kbd.offsetHeight : 0) + 'px') }
function setQuery(q) { if (q === query && input.value === q) return; query = q; if (input.value !== q) input.value = q; draw(); found.scrollTop = 0 }
function back() {
  if (closed) return;
  if (kb) { keyboard(false); if (!query) search(false) }       // first Back: the keyboard; without a text also the search
  else if (searching) { setQuery(''); search(false) }          // then the favorites are back
  else shut(true);
}
function shut(on) { closed = on; sheet.classList.toggle('shut', on); $('.scrim').classList.toggle('shut', on); sheet.inert = on }
input.addEventListener('focus', () => { keyboard(true); search(true) });
input.addEventListener('input', () => setQuery(input.value));
input.addEventListener('keydown', e => { if (e.key === 'Escape') { e.preventDefault(); back() } });
field.addEventListener('pointerdown', e => { if (e.target !== input && !e.target.closest('.clear')) { e.preventDefault(); input.focus() } });
kbd.addEventListener('pointerdown', e => e.preventDefault());
$('.clear').addEventListener('pointerdown', e => e.preventDefault());
$('.clear').addEventListener('click', () => { setQuery(''); input.focus() });
document.addEventListener('click', e => {
  const pin = e.target.closest('[data-pin]'), pick = e.target.closest('[data-pick]'), key = e.target.closest('[data-key]');
  if (pin) { const k = pin.dataset.pin, y = [base.scrollTop, found.scrollTop]; pins = pins.includes(k) ? pins.filter(x => x !== k) : [k, ...pins]; draw(); [base.scrollTop, found.scrollTop] = y; place() }
  else if (pick) { current = pick.dataset.pick; draw(); keyboard(false); setTimeout(() => { shut(true); setTimeout(() => { setQuery(''); search(false, true) }, 260) }, 120) }
  else if (key) { const k = key.dataset.key;
    if (k === 'back') setQuery(query.slice(0, -1)); else if (k === 'done') { keyboard(false); if (!query) search(false) } else if (k === 'swap') { letters = !letters; size() } else setQuery(query + k) }
});
$('.ses').addEventListener('click', () => { persist = !persist; draw() });
document.querySelectorAll('.goback').forEach(b => b.addEventListener('click', back));
$('.scrim').addEventListener('click', () => { keyboard(false); shut(true); setQuery(''); search(false, true) });
$('.now').addEventListener('click', () => { base.scrollTop = 0; shut(false); place() });
base.addEventListener('scroll', place); addEventListener('resize', () => { size(); place() });
draw(); size(); place(); document.fonts?.ready.then(place);
if (START !== 'open') { letters = START === 'typed' || START === 'none'; setQuery({typed: 'glm', results: 'openrouter', none: 'gml 5'}[START] || ''); search(true, true); keyboard(START !== 'results', true); size() }
})();
