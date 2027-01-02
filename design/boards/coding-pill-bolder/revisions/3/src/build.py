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
.start { position: absolute; z-index: 4; inset: auto 0 calc(var(--safe-bottom) + 45px + 16px * var(--ts)); }
.tabs { position: absolute; z-index: 5; inset: auto 0 0; }
.sys { position: absolute; z-index: 6; inset: 0 0 auto; height: 40px; padding: 2px 16px 0; display: flex; align-items: center; justify-content: space-between; font: 600 14px/1 var(--font); }
.sys svg { height: 13px; width: 44px; }
.nav { position: absolute; z-index: 6; inset: auto 0 0; height: 48px; display: flex; justify-content: space-around; align-items: center; padding: 0 50px; }
.nav svg { width: 18px; height: 18px; }
/* Too narrow for both: one Filter, as today. */
@media (max-width: 400px) { .pick.status { display: none; } }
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
FOLDER_CSS = """
/* NEW: a chosen project has a folder before its name and more room at the left. "Project", with nothing chosen, needs no folder. */
.pick[data-tag="project"] { padding-left: var(--room); }
.pick[data-tag="project"][aria-pressed="true"] .folder { display: block; }
"""
A = FOLDER_CSS + """
/* NEW: the two views are bold. Same size. */
.view { font-weight: 600; }
"""
B = FOLDER_CSS + """
/* NEW: the two views are in the type of the title in PiPlacePill, as Feed and Artifacts have it. */
.view { font: var(--type-row-title); font-weight: 600; letter-spacing: var(--tracking-row-title); padding-top: 2px; }
.view .dot { top: 6px; }
"""
for d, extra in (("now", ""), ("a", A), ("b", B)): (root / d / "theme.css").write_text(CSS + extra)

svg = lambda p, c="": f'<svg viewBox="0 0 24 24" aria-hidden="true" class="{c}">{p}</svg>'
OPEN = '<path d="m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"/>'
DOWN = '<path d="m6 9 6 6 6-6"/>'
SESS = [("Star charts load without a connection","orbit-studio-extensions","5m"),("PLAN Keep the notes of a long night together","orbit-studio-extensions","43m"),("Approval cards show the name of the site","orbit-studio-extensions","1h"),("The reader opens pictures at full size","reader","2h"),("Tide tables for the whole winter, with the wind beside them","tides","5h"),("Export a chat as a page","reader","1d"),("Search finds words in highlights","reader","1d"),("Sort the photographs by target","orbit-studio-extensions","2d"),("Quieter sounds after ten","home-panel","3d"),("Show the moon's phase on the plan","orbit-studio-extensions","4d"),("A shorter first page","tides","5d"),("Old exports are cleared","home-panel","1w")]
SESS += [(t,"orbit-studio-extensions",a) for t,a in [("Plan a night around the clouds","5d"),("The list of targets keeps its order","6d"),("Warn before the battery is empty","1w"),("Names of stars in plain words","1w"),("Undo the last change of a plan","2w"),("Faster start on a cold night","2w")]]
CHG = [("Star charts load without a connection","orbit-studio-extensions"),("Approval cards show the name of the site","orbit-studio-extensions"),("Export a chat as a page","reader"),("Quieter sounds after ten","home-panel")]
ticket = lambda t, p: f'<div class="ticket" data-project="{p}"><b>{t}</b><p>{p}</p><span>2 sessions</span><span>3 Beads</span><span>OpenSpec</span></div>'
rows = "".join(f'<button class="row" data-project="{p}" data-as-is="opens the session, as today"><span class="one"><b>{t}</b><time>{a}</time></span><span class="chip">{svg(OPEN)}<span>{p} / {t.lower().replace(" ","-").replace(",","").replace(chr(39),"-")}</span></span>{svg("<path stroke-width=3 d=%sM5 12h.01M12 12h.01M19 12h.01%s/>" % (chr(34),chr(34)),"more")}</button>' for t,p,a in SESS)
JS = """
(() => {
  const scr = document.querySelector('.scr'), $ = (s) => scr.querySelector(s), all = (s) => [...scr.querySelectorAll(s)];
  const state = { view: scr.dataset.view, project: scr.dataset.project, status: '' };
  const lists = { project: ['', 'orbit-studio-extensions', 'reader', 'tides', 'home-panel'], status: ['', 'Needs you', 'Closed'] };
  const first = { project: 'All projects', status: 'All' }, name = { project: 'Project', status: 'Status' };
  function draw() {
    scr.dataset.view = state.view;
    all('.view').forEach((v) => v.setAttribute('aria-pressed', v.dataset.view === state.view));
    $('.dot').hidden = state.view === 'changes';
    for (const tag of ['project', 'status']) { const p = $(`.pick[data-tag=${tag}]`); p.setAttribute('aria-pressed', !!state[tag]); p.querySelector('.word').textContent = state[tag] || (tag === 'project' && state.view === 'changes' && scr.clientWidth < 400 ? 'Filter' : name[tag]); }
    all('.row, .ticket').forEach((r) => r.hidden = !!state.project && r.dataset.project !== state.project);
    all('.row, .ticket').forEach((r) => r.style.display = r.hidden ? 'none' : '');
  }
  const close = () => all('.menu, .veil').forEach((m) => m.remove());
  function open(seg) {
    const tag = seg.dataset.tag, box = seg.getBoundingClientRect(), menu = document.createElement('div'), veil = document.createElement('div');
    veil.className = 'veil'; veil.onclick = close; menu.className = 'menu'; menu.setAttribute('role', 'menu'); menu.dataset.id = tag + '-menu';
    lists[tag].forEach((c, i) => { if (i === 1 && tag === 'project') menu.append(document.createElement('hr')); const b = document.createElement('button'); b.setAttribute('role', 'menuitemradio'); b.setAttribute('aria-checked', c === state[tag]); b.textContent = c || first[tag]; b.onclick = () => { state[tag] = c; close(); draw(); }; menu.append(b); });
    scr.append(veil, menu); menu.style.top = box.bottom + 6 + 'px'; menu.style.left = Math.max(8, Math.min(box.left, scr.clientWidth - menu.offsetWidth - 8)) + 'px';
  }
  // Before the kit's own listener, which knows one row of equal filters only.
  document.addEventListener('click', (e) => { const seg = e.target.closest('.top .pk-seg'); if (!seg) return; e.stopImmediatePropagation(); if (seg.dataset.view) { state.view = seg.dataset.view; draw(); } else open(seg); }, true);
  $('.list').addEventListener('scroll', (e) => all('.pk-pill, .pk-round').forEach((p) => p.dataset.lifted = e.target.scrollTop > 2));
  draw();
})();
"""
pick = lambda tag, count="": f'<button class="pk-seg pick {tag}" data-tag="{tag}" data-id="{tag}-filter">{svg(OPEN,"folder")}<span class="word"></span>{count}{svg(DOWN,"arrow")}</button>'
def screen(view, project, dark):
    return f"""<div class="scr" data-theme="{'dark' if dark else 'light'}" data-view="{view}" data-project="{project}">
<div class="sys"><span>23:26</span><svg viewBox="0 0 44 13" stroke="none" fill="currentColor"><path d="M2 12h2V9H2zM6 12h2V6H6zM10 12h2V3h-2zM14 12h2V0h-2z"/><rect x="22" y="1" width="21" height="11" rx="5.5"/></svg></div>
<div class="list" data-id="sessions-list"><div class="card">{rows}</div></div>
<kit-part name="fade-top" header="122" clock="40"></kit-part>
<div class="lanes" data-id="changes-board"><section class="lane"><h2>In progress<i>4</i></h2>{''.join(ticket(*c) for c in CHG)}</section><section class="lane"><h2>Landed / tests pass<i>1</i></h2>{ticket("Search finds words in highlights","reader")}</section></div>
<div class="top"><kit-part name="header"><kit-part name="header-pill" id="pill"><button class="pk-seg view" data-view="sessions" data-id="view-sessions"><span class="word">Sessions</span></button><button class="pk-seg view" data-view="changes" data-id="view-changes"><span class="word">Changes</span><i class="dot" data-id="changes-dot"></i></button><span class="rule"></span>{pick("project")}{pick("status",'<span class="count">3</span>')}</kit-part><kit-part name="round-button" label="Search" id="search" as-is="opens the search, as today">{svg('<circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/>')}</kit-part></kit-part></div>
<div class="start"><kit-part name="message-box" hint="Start something new" button="send"></kit-part></div>
<div class="tabs"><kit-part name="tab-bar" selected="coding"></kit-part></div>
<div class="nav">{svg('<path d="M5 4v16M12 4v16M19 4v16"/>')}{svg('<rect x="4" y="4" width="16" height="16" rx="5"/>')}{svg('<path d="m15 4-8 8 8 8"/>')}</div>
</div><script>{JS}</script>
"""
for d in ("now","a","b"):
    for id, args in {"sessions":("sessions","orbit-studio-extensions",True),"changes":("changes","orbit-studio-extensions",True),"narrow":("sessions","orbit-studio-extensions",True),"light":("sessions","",False)}.items():
        (root/d/f"{id}.html").write_text(screen(*args))
