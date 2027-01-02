#!/usr/bin/env python3
"""Writes the screens of every direction from one source. Run, then render the board."""
import pathlib
root = pathlib.Path(__file__).resolve().parent.parent
CSS = """
/* The pill is the kit's header-pill (PiFloating capsule and segments); PiSwitchPill has no mark and no title. */
:root { --safe-top: 40px; --safe-bottom: 48px; --room: 12px; --folder-gap: 5px; }
.scr { position: relative; height: 100vh; min-height: 560px; overflow: hidden; background: var(--color-page-bg); color: var(--color-text); }
.top { position: absolute; z-index: 4; inset: 0 0 auto; }
.top .pk-mark, .top .pk-name, .top .pk-filters::before { display: none; }
.top .pk-pill { flex: 0 1 auto; margin-right: auto; }
.top .pk-filters { flex: 1 1 auto; min-width: 0; padding: 0 var(--space-small); }
.pk-seg { position: relative; display: flex; align-items: center; justify-content: center; flex: none; cursor: pointer; transition: color .15s, background .15s, opacity .1s; }
.pk-seg:active { opacity: .7; }
.pk-seg .word { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.rule { flex: none; width: 1px; height: 18px; margin: 0 var(--space-small); background: var(--color-hairline); }
.pick { flex: 0 1 auto; min-width: 60px; }
.pick .word { max-width: 180px; }
.pick + .pick { margin-left: 3px; flex: none; }
.pick .arrow { width: 14px; height: 14px; margin: 0 -2px 2px 7px; flex: none; }
.pick .folder { display: none; width: 14px; height: 14px; flex: none; margin: 0 var(--folder-gap) 2px 0; }
.dot { position: absolute; right: 4px; top: 7px; width: 6px; height: 6px; border-radius: 50%; background: var(--color-accent); }
.dot[hidden] { display: none; }
.count { margin: -2px 0 0 5px; min-width: 18px; height: 18px; padding: 0 5px; border-radius: 9px; display: grid; place-items: center; background: var(--color-accent); color: var(--scheme-on-primary); font: var(--type-label); font-weight: 600; }
/* SlimSessionRow */
.list { position: absolute; inset: 0; overflow-y: auto; padding: 122px 14px 200px; scrollbar-width: none; }
.card { border-radius: 14px; background: var(--scheme-surface-container-low); box-shadow: inset 0 0 0 .5px var(--scheme-outline-variant); }
.row { position: relative; display: block; width: 100%; text-align: left; padding: 8px 44px 8px 12px; min-height: 56px; }
.row + .row { border-top: .5px solid color-mix(in srgb, var(--scheme-outline-variant) 48%, transparent); }
.row .one { display: flex; align-items: center; gap: 8px; line-height: calc(20px * var(--ts)); }
.row b { font-weight: 600; font-size: calc(14px * var(--ts)); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.row time { margin-left: auto; font: var(--type-caption); color: var(--color-muted); }
.chip { display: inline-flex; align-items: center; gap: 4px; max-width: 100%; margin-top: 4px; padding: 1.5px 6px; border-radius: 6px; background: var(--scheme-surface-container-high); color: var(--color-muted); font: var(--type-label); letter-spacing: var(--tracking-label); }
.chip svg { width: 14px; height: 14px; flex: none; }
.chip span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.more { position: absolute; right: 12px; top: 50%; width: 16px; margin-top: -8px; color: var(--color-muted); }
/* Changes: its stages, as they are */
.lanes { position: absolute; inset: 102px 0 110px; display: flex; gap: 12px; padding: 0 14px; overflow-x: auto; scroll-snap-type: x mandatory; scroll-padding: 14px; scrollbar-width: none; }
.lane { flex: 0 0 calc(100% - 46px); scroll-snap-align: start; border-radius: 19px; background: var(--scheme-surface-container-low); padding: 0 8px 12px; align-self: flex-start; max-height: 100%; overflow-y: auto; scrollbar-width: none; box-shadow: inset 0 0 0 .5px var(--scheme-outline-variant); }
.lane h2 { font: var(--type-row-title); font-weight: 600; display: flex; gap: 8px; align-items: center; height: 46px; padding: 0 6px; }
.lane h2 i { font: var(--type-label); color: var(--color-muted); background: color-mix(in srgb, var(--color-muted) 12%, transparent); border-radius: 11px; padding: 3px 8px; }
.ticket { border-radius: 13px; background: var(--scheme-surface-container-high); padding: 12px; margin-bottom: 10px; }
.ticket b { font: var(--type-row-title); font-weight: 600; display: block; }
.ticket p { font: var(--type-caption); color: var(--color-muted); margin: 2px 0 12px; }
.ticket span { display: inline-block; font: var(--type-chip-label); padding: 6px 9px; border-radius: 9px; background: var(--scheme-surface-container-low); margin-right: 6px; }
.scr[data-view="sessions"] .lanes, .scr[data-view="changes"] .list, .scr[data-view="changes"] .start, .scr[data-view="changes"] .pk-fade-top, .scr[data-view="sessions"] .status { display: none; }
.none { margin: 60px auto; color: var(--color-muted); font: var(--type-body); }
.start { position: absolute; z-index: 4; inset: auto 0 calc(var(--safe-bottom) + 45px + 16px * var(--ts)); }
.tabs { position: absolute; z-index: 5; inset: auto 0 0; }
.sys { position: absolute; z-index: 6; inset: 0 0 auto; height: 40px; padding: 2px 16px 0; display: flex; align-items: center; justify-content: space-between; font: 600 14px/1 var(--font); }
.sys svg { height: 13px; width: 44px; }
.nav { position: absolute; z-index: 6; inset: auto 0 0; height: 48px; display: flex; justify-content: space-around; align-items: center; padding: 0 50px; }
.nav svg { width: 18px; height: 18px; }
/* Joined: the menu of Filter. PiSeg above the projects. */
.menu.filter { width: 272px; max-width: none; max-height: calc(100vh - 100px); }
.seg { display: flex; gap: 2px; margin: 4px 10px 8px; padding: 3px; border-radius: 11px; background: var(--scheme-surface-container); box-shadow: inset 0 0 0 .5px var(--scheme-outline-variant); }
[data-theme="dark"] .seg { background: var(--scheme-surface-container-low); }
.menu .seg button { width: auto; margin: 0; flex: var(--share) 0 0; min-height: 36px; padding: 0 2px; border-radius: 8px; justify-content: center; gap: 4px; font: var(--type-chip-label); color: var(--color-muted); background: none; white-space: nowrap; transition: background .15s, color .15s; }
.menu .seg button[aria-checked="true"] { background: #fff; color: var(--scheme-on-surface); box-shadow: var(--shadow-thumb); font-weight: 600; }
[data-theme="dark"] .menu .seg button[aria-checked="true"] { background: var(--scheme-surface-container-highest); }
.menu .seg svg { width: 14px; height: 14px; flex: none; }
.menu .seg .count { margin: 0; }
/* PiMenu */
.veil { position: absolute; inset: 0; z-index: 8; }
.menu { position: absolute; z-index: 9; min-width: 200px; max-width: 300px; max-height: 330px; overflow-y: auto; padding: 6px 0; border-radius: var(--radius-menu); background: var(--scheme-surface-container-high); box-shadow: var(--shadow-floating), inset 0 0 0 .5px var(--scheme-outline-variant); animation: in .15s ease-out; }
.menu button { display: flex; align-items: center; justify-content: space-between; gap: 12px; width: calc(100% - 12px); margin: 0 6px; min-height: 48px; padding: 6px 12px; border-radius: var(--radius-menu-row); font: var(--type-body); text-align: left; }
.menu button[aria-checked="true"] { color: var(--color-accent); font-weight: 600; background: color-mix(in srgb, var(--color-accent) 13%, transparent); }
.menu button:active { background: color-mix(in srgb, var(--color-text) 8%, transparent); }
.menu button svg { width: 16px; height: 16px; }
.menu hr { border: 0; height: 1px; margin: 6px 18px; background: var(--color-hairline); }
@keyframes in { from { opacity: 0; transform: translateY(-4px); } }
@media (prefers-reduced-motion: reduce) { * { animation: none !important; transition: none !important; } }
"""
B = """
/* NEW: the two views are in the type of the title in PiPlacePill, as Feed and Artifacts have it. */
.view { font: var(--type-row-title); font-weight: 600; letter-spacing: var(--tracking-row-title); padding-top: 2px; }
.view .dot { top: 6px; }
/* NEW: what is chosen says its kind with a figure, and has more room at the left. A word alone, Project or Filter, has none. */
.pick { padding-left: var(--room); }
.pick .hand, .pick .closed { display: none; width: 14px; height: 14px; flex: none; margin: 0 var(--folder-gap) 2px 0; }
.pick[data-has~="project"] .folder, .pick[data-has~="needs"] .hand, .pick[data-has~="closed"] .closed { display: block; }
[hidden] { display: none !important; }
"""
# One line above the stages.
LINE = B + """
/* NEW: what waits for him is a line of its own above the stages, while anything waits. On the ground and hairline of the session cards. */
.needs-line { position: absolute; z-index: 3; top: 102px; left: 14px; right: 14px; min-height: 48px; display: flex; align-items: center; gap: 9px; padding: 0 14px; border-radius: 14px; text-align: left; background: var(--scheme-surface-container-low); box-shadow: inset 0 0 0 .5px var(--scheme-outline-variant); font: var(--type-body); transition: background .15s; }
.needs-line:active { opacity: .75; }
.needs-line > svg { width: 18px; height: 18px; color: var(--color-accent); flex: none; }
.needs-line b { font-weight: 600; }
.needs-line em { margin-left: auto; font: var(--type-chip-label); font-weight: 600; color: var(--color-accent); }
.needs-line[aria-pressed="true"] { background: color-mix(in srgb, var(--color-accent) 13%, var(--scheme-surface-container-high)); }
[data-theme="dark"] .needs-line[aria-pressed="true"] { background: color-mix(in srgb, var(--color-accent) 18%, var(--scheme-surface-container-high)); }
.scr[data-view="sessions"] .needs-line { display: none; }
.scr[data-waits="1"] .lanes { top: 160px; }
.pk-seg.needs { display: none; }
"""
# A switch in the pill.
SWITCH = B + """
/* NEW: a hand and how many wait, between the views and Filter, while anything waits. One tap shows only these, one more all. */
.pk-seg.needs { margin-right: 3px; min-width: 48px; }
.pk-seg.needs svg { width: 16px; height: 16px; margin-bottom: 2px; }
.needs-line { display: none; }
/* Too narrow for its word: the folder says that a project is chosen. */
@media (max-width: 400px) { .pick { min-width: 0; flex: 0 1 auto; } .scr[data-view="changes"] .pick { padding-left: 9px; } .scr[data-view="changes"] .pick .arrow { margin-left: 3px; } }
"""
for d, extra in (("b", LINE), ("c", SWITCH)): (root / d / "theme.css").write_text(CSS + extra)

svg = lambda p, c="": f'<svg viewBox="0 0 24 24" aria-hidden="true" class="{c}">{p}</svg>'
OPEN = '<path d="m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"/>'
DOWN = '<path d="m6 9 6 6 6-6"/>'
HAND = '<path d="M18 11V6a2 2 0 0 0-4 0M14 10V4a2 2 0 0 0-4 0v2M10 10.5V6a2 2 0 0 0-4 0v8M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15"/>'
DONE = '<circle cx="12" cy="12" r="10"/><path d="m9 12 2 2 4-4"/>'
LAYERS = '<path d="m12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83zM2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17"/>'
TICK = '<path d="M20 6 9 17l-5-5"/>'
SESS = [("Star charts load without a connection","orbit-studio-extensions","5m"),("PLAN Keep the notes of a long night together","orbit-studio-extensions","43m"),("Approval cards show the name of the site","orbit-studio-extensions","1h"),("The reader opens pictures at full size","reader","2h"),("Tide tables for the whole winter, with the wind beside them","tides","5h"),("Export a chat as a page","reader","1d"),("Search finds words in highlights","reader","1d"),("Sort the photographs by target","orbit-studio-extensions","2d"),("Quieter sounds after ten","home-panel","3d"),("Show the moon's phase on the plan","orbit-studio-extensions","4d"),("A shorter first page","tides","5d"),("Old exports are cleared","home-panel","1w")]
SESS += [(t,"orbit-studio-extensions",a) for t,a in [("Plan a night around the clouds","5d"),("The list of targets keeps its order","6d"),("Warn before the battery is empty","1w"),("Names of stars in plain words","1w"),("Undo the last change of a plan","2w"),("Faster start on a cold night","2w")]]
NEEDS, SHUT = 'data-needs="1"', 'data-closed="1"'
CHG = [("Star charts load without a connection","orbit-studio-extensions"),("Approval cards show the name of the site","orbit-studio-extensions"),("Export a chat as a page","reader"),("Quieter sounds after ten","home-panel")]
ticket = lambda t, p, more="": f'<div class="ticket" data-project="{p}" {more}><b>{t}</b><p>{p}</p><span>2 sessions</span><span>3 Beads</span><span>OpenSpec</span></div>'
rows = "".join(f'<button class="row" data-project="{p}" data-as-is="opens the session, as today"><span class="one"><b>{t}</b><time>{a}</time></span><span class="chip">{svg(OPEN)}<span>{p} / {t.lower().replace(" ","-").replace(",","").replace(chr(39),"-")}</span></span>{svg("<path stroke-width=3 d=%sM5 12h.01M12 12h.01M19 12h.01%s/>" % (chr(34),chr(34)),"more")}</button>' for t,p,a in SESS)
JS = """
(() => {
  const ICON = __ICONS__;
  const scr = document.querySelector('.scr'), $ = (s) => scr.querySelector(s), all = (s) => [...scr.querySelectorAll(s)];
  const state = { view: scr.dataset.view, project: scr.dataset.project, status: scr.dataset.status };
  const projects = ['', 'orbit-studio-extensions', 'reader', 'tides', 'home-panel', 'field-notes', 'photo-tools', 'night-log'];
  const stages = [['', 'All', 1, 'layers'], ['needs', 'Needs you', 2.1, 'hand'], ['closed', 'Closed', 1.5, 'done']];
  function draw() {
    scr.dataset.view = state.view;
    all('.view').forEach((v) => v.setAttribute('aria-pressed', v.dataset.view === state.view));
    $('.dot').hidden = state.view === 'changes';
    const changes = state.view === 'changes', p = $('.pick'), status = changes ? state.status : '';
    // What needs him has a place of its own, so the pill does not say it again.
    const has = [state.project && 'project', status === 'closed' && status].filter(Boolean);
    p.dataset.has = has.join(' '); p.setAttribute('aria-pressed', has.length > 0);
    p.querySelector('.word').textContent = state.project || (status === 'closed' ? stages.find((s) => s[0] === status)[1] : changes ? 'Filter' : 'Project');
    const waiting = all('.ticket[data-needs]').filter((t) => !state.project || t.dataset.project === state.project).length, waits = changes && status !== 'closed' && (waiting > 0 || status === 'needs');
    scr.dataset.waits = waits ? 1 : '';
    all('.needs, .needs-line').forEach((n) => { n.hidden = !waits; n.setAttribute('aria-pressed', status === 'needs'); });
    $('.needs .count').textContent = waiting; $('.needs-line b').textContent = waiting === 0 ? 'Nothing needs you' : waiting === 1 ? '1 needs you' : waiting + ' need you';
    $('.needs-line em').textContent = status === 'needs' ? 'Show all' : 'Show'; $('.needs').setAttribute('aria-label', $('.needs-line b').textContent);
    all('.row').forEach((r) => r.style.display = !state.project || r.dataset.project === state.project ? '' : 'none');
    all('.ticket').forEach((r) => r.style.display = (!state.project || r.dataset.project === state.project) && (status === 'closed' ? r.dataset.closed : !r.dataset.closed) && (status !== 'needs' || r.dataset.needs) ? '' : 'none');
    all('.lane').forEach((l) => { const n = [...l.querySelectorAll('.ticket')].filter((t) => t.style.display !== 'none').length; l.style.display = n ? '' : 'none'; l.querySelector('h2 i').textContent = n; });
    $('.none').hidden = !changes || all('.lane').some((l) => l.style.display !== 'none');
  }
  const close = () => all('.menu, .veil').forEach((m) => m.remove());
  const choice = (on, inner, act) => { const b = document.createElement('button'); b.setAttribute('role', 'menuitemradio'); b.setAttribute('aria-checked', on); b.innerHTML = inner; b.onclick = act; return b; };
  function fill(menu) {
    menu.replaceChildren();
    const joined = state.view === 'changes';
    const pick = (key, value) => { state[key] = value; draw(); joined ? fill(menu) : close(); };
    if (joined) { const seg = document.createElement('div'); seg.className = 'seg'; seg.dataset.id = 'status-switch';
      stages.forEach(([id, word, share, icon]) => { const b = choice(id === state.status, ICON[icon] + '<span>' + word + '</span>' + (id === 'needs' ? '<span class="count">' + $('.needs .count').textContent + '</span>' : ''), () => pick('status', id)); b.style.setProperty('--share', share); b.dataset.id = 'status-' + (id || 'all'); seg.append(b); }); menu.append(seg); }
    projects.forEach((c, i) => { if (i === 1) menu.append(document.createElement('hr')); menu.append(choice(c === state.project, '<span>' + (c || 'All projects') + '</span>' + (c === state.project ? ICON.tick : ''), () => pick('project', c))); });
  }
  function open() {
    const box = $('.pick').getBoundingClientRect(), menu = document.createElement('div'), veil = document.createElement('div');
    veil.className = 'veil'; veil.onclick = close; menu.className = 'menu' + (state.view === 'changes' ? ' filter' : ''); menu.setAttribute('role', 'menu'); menu.dataset.id = 'filter-menu';
    fill(menu); scr.append(veil, menu); menu.style.top = box.bottom + 6 + 'px'; menu.style.left = Math.max(8, Math.min(box.left, scr.clientWidth - menu.offsetWidth - 8)) + 'px';
  }
  // Before the kit's own listener, which knows one row of equal filters only.
  document.addEventListener('click', (e) => { const seg = e.target.closest('.top .pk-seg'); if (!seg) return; e.stopImmediatePropagation(); if (seg.classList.contains('needs')) { state.status = state.status === 'needs' ? '' : 'needs'; draw(); } else if (seg.dataset.view) { state.view = seg.dataset.view; draw(); } else open(); }, true);
  $('.list').addEventListener('scroll', (e) => all('.pk-pill, .pk-round').forEach((p) => p.dataset.lifted = e.target.scrollTop > 2));
  $('.needs-line').addEventListener('click', () => { state.status = state.status === 'needs' ? '' : 'needs'; draw(); });
  draw(); if (scr.dataset.open) open();
})();
"""
import json
JS = JS.replace("__ICONS__", json.dumps({"layers": svg(LAYERS), "hand": svg(HAND), "done": svg(DONE), "tick": svg(TICK)}))
PICK = f'<button class="pk-seg needs" data-id="needs-you">{svg(HAND)}<span class="count"></span></button><button class="pk-seg pick" data-id="filter">{svg(HAND,"hand")}{svg(DONE,"closed")}{svg(OPEN,"folder")}<span class="word"></span>{svg(DOWN,"arrow")}</button>'
def screen(view, project, dark, status='', open=''):
    return f"""<div class="scr" data-theme="{'dark' if dark else 'light'}" data-view="{view}" data-project="{project}" data-status="{status}" data-open="{open}">
<div class="sys"><span>23:26</span><svg viewBox="0 0 44 13" stroke="none" fill="currentColor"><path d="M2 12h2V9H2zM6 12h2V6H6zM10 12h2V3h-2zM14 12h2V0h-2z"/><rect x="22" y="1" width="21" height="11" rx="5.5"/></svg></div>
<div class="list" data-id="sessions-list"><div class="card">{rows}</div></div>
<kit-part name="fade-top" header="122" clock="40"></kit-part>
<button class="needs-line" data-id="needs-line">{svg(HAND)}<b></b><em></em></button>
<div class="lanes" data-id="changes-board"><section class="lane"><h2>In progress<i>4</i></h2>{''.join(ticket(*c) for c in CHG)}</section><section class="lane"><h2>Landed / tests pass<i></i></h2>{ticket("Search finds words in highlights","reader",NEEDS)}{ticket("Names of stars in plain words","orbit-studio-extensions",NEEDS)}{ticket("A shorter first page","tides",NEEDS)}</section><section class="lane"><h2>Closed<i></i></h2>{ticket("Old exports are cleared","home-panel",SHUT)}{ticket("Undo the last change of a plan","orbit-studio-extensions",SHUT)}</section><p class="none" hidden>No changes here</p></div>
<div class="top"><kit-part name="header"><kit-part name="header-pill" id="pill"><button class="pk-seg view" data-view="sessions" data-id="view-sessions"><span class="word">Sessions</span></button><button class="pk-seg view" data-view="changes" data-id="view-changes"><span class="word">Changes</span><i class="dot" data-id="changes-dot"></i></button><span class="rule"></span>{PICK}</kit-part><kit-part name="round-button" label="Search" id="search" as-is="opens the search, as today">{svg('<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>')}</kit-part></kit-part></div>
<div class="start"><kit-part name="message-box" hint="Start something new" button="send"></kit-part></div>
<div class="tabs"><kit-part name="tab-bar" selected="coding"></kit-part></div>
<div class="nav">{svg('<path d="M5 4v16M12 4v16M19 4v16"/>')}{svg('<rect x="4" y="4" width="16" height="16" rx="5"/>')}{svg('<path d="m15 4-8 8 8 8"/>')}</div>
</div><script>{JS}</script>
"""
O = "orbit-studio-extensions"
SCREENS = {
    "changes": ("Changes", 444, ("changes", "", True)),
    "status": ("Needs you, tapped", 444, ("changes", "", True, "needs")),
    "project": ("One project", 444, ("changes", O, True)),
    "menu": ("Filter, open", 444, ("changes", "", True, "", "1")),
    "narrow": ("Narrow phone, one project", 360, ("changes", O, True)),
    "light": ("Light, one project", 444, ("changes", "reader", False)),
}
for id, (_, _, args) in SCREENS.items(): [(root/d/f"{id}.html").write_text(screen(*args)) for d in "bc"]
board = json.loads((root/"board.json").read_text())
board["directions"] = [
    {"id": "b", "name": "A line above the stages", "idea": "While something waits, a line says how many need you. One tap shows only these. The pill stays calm."},
    {"id": "c", "name": "A hand in the pill", "idea": "While something waits, a hand with the number stands beside Filter. One tap shows only these. No height is lost."},
]
board["screens"] = [{"id": id, "title": f"{i}. {t}", "device": {"width": w, "height": 701}} for i, (id, (t, w, _)) in enumerate(SCREENS.items(), 1)]
(root/"board.json").write_text(json.dumps(board, indent=2) + "\n")
