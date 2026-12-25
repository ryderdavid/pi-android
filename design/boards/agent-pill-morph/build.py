"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT = pathlib.Path(__file__).parent
I = dict(
 back='<path d="m12 19-7-7 7-7M19 12H5"/>', more='<circle cx="12" cy="12" r="1"/><circle cx="12" cy="5" r="1"/><circle cx="12" cy="19" r="1"/>',
 dots='<circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/><circle cx="5" cy="12" r="1"/>',
 folder='<path d="m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2"/>',
 mark='<path d="m19 21-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z"/>', x='<path d="M18 6 6 18M6 6l12 12"/>',
 pin='<path d="M12 17v5M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"/>',
 down='<path d="m6 9 6 6 6-6"/>', up='<path d="m18 15-6-6-6 6"/>', search='<path d="m21 21-4.34-4.34"/><circle cx="11" cy="11" r="8"/>', plus='<path d="M5 12h14M12 5v14"/>',
 sliders='<path d="M4 6h10M18 6h2M4 12h2M10 12h10M4 18h8M16 18h4"/><circle cx="16" cy="6" r="2"/><circle cx="8" cy="12" r="2"/><circle cx="14" cy="18" r="2"/>', check='<path d="M20 6 9 17l-5-5"/>',
 hist='<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8M3 3v5h5M12 7v5l4 2"/>',
)
def ic(n, c=''): return f'<svg class="{c}" viewBox="0 0 24 24" aria-hidden="true">{I[n]}</svg>'
def row(id, title, proj, age, n, named=True, active=False, replying=False, note='', pill='', pinned=False, scratch=False):
    chips = f'<span class="chip">{ic("folder")}<i>{proj}</i></span>' + ('<span class="chip rep"><u></u>Replying</span>' if replying else '') + pill
    return f'''<div class="row{' on' if active else ''}" data-id="{id}"><div class="rb"><div class="l1">{'<u class="dot"></u>' if active else ''}<b>{title}</b>{ic('mark','mk') if named else ''}<span class="age">{age}</span></div><div class="l2">{chips}<span class="cnt">{n} msgs</span></div>{f'<div class="note">{note}</div>' if note else ''}</div><button class="tr" aria-label="{'Unpin' if pinned else 'More'}">{ic('x' if pinned else 'dots')}</button></div>'''
def pinned(folded):
    head = f'<button class="ph" data-id="pinned-header" data-label="Pinned header">{ic("pin")}<b>Pinned</b><span class="cnt">3</span><span class="end">{'<span class="chip rep"><u></u>Replying</span>' if folded else ''}</span>{ic("down" if folded else "up","chev")}</button>'
    rows = '' if folded else (row('pin-agent-chat','add agent chat','pi-android / add-agent-chat','now',457,active=True,replying=True,pinned=True)
        + row('pin-connection','Add a connection page planning','pi-launcher','10h',1165,pinned=True)
        + row('pin-storage','Move Mac Studio storage to external drives','mac-studio-infrastructure / manage-storage-tiers','19h',2712,pinned=True))
    return f'<section class="card" data-id="pinned">{head}{rows}</section>'
RECENT = '<section class="card" data-id="recent">' + ''.join([
    row('r-editorial','Enable editorial visuals','thought-catalog / enable-editorial-visuals','now',722,replying=True),
    row('r-a35','Set Samsung A35 to never lock','pi-android / add-agent-chat','1h',22),
    row('r-knowledge','Knowledge projects on the phone','pi-android','3h',318),
    row('r-observing','Observing forecast widget','pi-launcher','6h',204),
    row('r-tide','Tide app boards','pi-studio-extensions','1d',96,named=False),
    row('r-rakazo','Rakazo upgrade notes','HomeAgentic','2d',141),
    row('r-voice','VoiceBar wake word','VoiceBar','3d',88),
    row('r-backup','Check the nightly backup','mac-studio-infrastructure','4d',41)]) + '</section>'

def cap(p): return f'<span class="cap"><img src="../assets/captain-{p}.png" alt=""></span>'
def top(d, on=False, open=False):
    seg = '<div class="seg"><b>Sessions</b><span>Tree</span></div>'
    find = f'<button class="ib" data-id="search-button" aria-label="Search">{ic("search")}</button>'
    dot = '<u class="dot on"></u>' if on else ''
    if d == 'a':
        view = f'<button class="ib{" act" if on or open else ""}" data-id="view-button" aria-label="View">{ic("sliders")}{dot}</button>'
        plus = f'<button class="ib" data-id="new-session" aria-label="New session"><span class="orb sm">{ic("plus")}</span></button>'
        mid = f'<button class="ib nar" data-id="more-menu" aria-label="Menu">{ic("more")}</button>' + find + view + plus
    else:
        mid = find + f'<button class="vp{" act" if on or open else ""}" data-id="view-button" data-label="View">{"By project" if on else "Recent"}{dot}{ic("down")}</button>'
    dots = f'<button class="ib nar" data-id="more-menu" aria-label="Menu">{ic("more")}</button>'
    return f'<header class="top"><button class="ib" aria-label="Back">{ic("back")}</button>{seg}<span class="gapx"></span>{mid}</header>'
def sw(on): return f'<span class="sw{" on" if on else ""}"><u></u></span>'
def menu(): return f'''<div class="menu" data-id="view-menu"><div class="two" data-id="group-by"><b>{ic("hist")}Recent</b><span>{ic("folder")}By project</span></div><div class="mi" data-id="only-project"><span>This project only<small>pi-android</small></span>{sw(False)}</div><div class="mi" data-id="only-named"><span>Named only</span>{sw(False)}</div><div class="mf"><span class="cnt">67 of 85 sessions</span></div></div>'''

UP='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m5 12 7-7 7 7M12 19V5"/></svg>'
BARS='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M4 12h12M4 17h8"/></svg>'
LAST='Updated: my memory now says Allison eats gluten-free and you don’t, and both lines say so.'
ASK='Shall I move Friday’s dentist to 14:30? The 10:00 slot clashes with the school play.'
def msgs(ask):
    end = f'<div class="bub">{ASK}</div>' if ask else f'<div class="bub">{LAST}</div>'
    return f'<div class="feed" data-id="conversation"><div class="bub">The storage move finished overnight. All 2.1 TB checked, nothing missing.</div><div class="mine">Great. Allison is the gluten-free one, not me</div><div class="bub">Thank you, I had that the wrong way round. Both of my notes said it, so I’ll correct both.</div><div class="mine">Yes please</div>{end}</div>'
def screen(d, p, ask=False, theme='dark', live=False):
    pose = 'ask' if ask else 'idle'
    badge = '<span class="pill">Needs you</span>' if ask else ''
    tag = f' style="--p:{p}"'
    js = """<script>(()=>{const s=document.querySelector('.scr'),b=document.querySelector('.box'),k=document.querySelector('.sess');let p=0,run=0;
const go=t=>{cancelAnimationFrame(run);const from=p,at=performance.now(),ms=parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--ms'))||460;
if(matchMedia('(prefers-reduced-motion: reduce)').matches){p=t;s.style.setProperty('--p',p);return}
const f=n=>{const x=Math.min(1,(n-at)/ms),e=1-Math.pow(1-x,3);p=from+(t-from)*e;s.style.setProperty('--p',p);if(x<1)run=requestAnimationFrame(f)};run=requestAnimationFrame(f)};
b.addEventListener('click',()=>go(1));k.addEventListener('click',()=>go(0))})()</script>""" if live else ''
    return f'''<main class="scr {theme}" data-id="screen"{tag}>
<div class="chat" data-id="chat">{msgs(ask)}<div class="fade"></div><button class="sess" data-id="sessions-button" aria-label="Sessions">{BARS}</button><div class="disc"></div><span class="there" data-id="header-character"><img src="../assets/captain-{pose}.png" alt=""></span><div class="plate" data-id="name-plate">Cpt. Barnacles</div></div>
<div class="drawer" data-id="drawer">{top('a')}<div class="list">{pinned(True)}{RECENT}</div><div class="low"></div></div>
<button class="box" data-id="agent-pill" data-label="His pill, then the composer"><span class="convex"></span><span class="flat"></span>
<span class="who"><span class="nm"><b>Cpt. Barnacles</b>{badge}<span class="at">{"10:52" if ask else "Wed 23:30"}</span></span><span class="msg">{ASK if ask else LAST}</span></span>
<span class="hint">Message Cpt. Barnacles</span><span class="send">{UP}</span></button>
<span class="him" data-id="character"><img src="../assets/captain-{pose}.png" alt=""></span></main>{js}
'''
BASE=(ROOT/'base.css').read_text()
for d in 'ab':
    (ROOT/d/'theme.css').write_text(BASE+(ROOT/f'{d}.css').read_text())
    for n,h in {'tap':screen(d,0,live=True),'early':screen(d,.3),'late':screen(d,.72),'chat':screen(d,1),'asks':screen(d,0,ask=True),'light':screen(d,0,theme='')}.items():
        (ROOT/d/f'{n}.html').write_text(h)
