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
        mid = find + view + plus
    else:
        mid = find + f'<button class="vp{" act" if on or open else ""}" data-id="view-button" data-label="View">{"By project" if on else "Recent"}{dot}{ic("down")}</button>'
    dots = f'<button class="ib nar" data-id="more-menu" aria-label="Menu">{ic("more")}</button>'
    mid = dots + mid if d == 'a' else mid + dots
    return f'<header class="top"><button class="ib" aria-label="Back">{ic("back")}</button>{seg}<span class="gapx"></span>{mid}</header>'
def sw(on): return f'<span class="sw{" on" if on else ""}"><u></u></span>'
def menu(): return f'''<div class="menu" data-id="view-menu"><div class="two" data-id="group-by"><b>{ic("hist")}Recent</b><span>{ic("folder")}By project</span></div><div class="mi" data-id="only-project"><span>This project only<small>pi-android</small></span>{sw(False)}</div><div class="mi" data-id="only-named"><span>Named only</span>{sw(False)}</div><div class="mf"><span class="cnt">67 of 85 sessions</span></div></div>'''
def dock(d, s):
    ask, work, new = s.get('ask'), s.get('work'), s.get('new')
    badge = '<span class="pill">Needs you</span>' if ask else '<u class="dot"></u>' if new else ''
    him = f'''<button class="agent{' ask' if ask else ''}{' work' if work else ''}" data-id="agent" data-label="Cpt. Barnacles">{cap(s['pose'])}<span class="who"><span class="nm"><b>Cpt. Barnacles</b>{badge}<span class="at">{s['at']}</span></span><span class="msg">{s['text']}</span></span></button>'''
    plus = f'<button class="orb" data-id="new-session" aria-label="New session">{ic("plus")}</button>' if d == 'b' else ''
    return f'<footer class="dock" data-id="dock">{him}{plus}</footer>'
def head(t, n, cur=False): return f'<div class="gh">{ic("folder")}<b>{t}</b>{"<em>Current</em>" if cur else ""}<span class="cnt">{n}</span>{ic("up")}</div>'
CHIPS = f'<div class="fl" data-id="active-filters"><button>Named only{ic("x")}</button><span class="cnt">14 of 85</span></div>'
GROUPS = head('pi-android',3,True)+'<section class="card" data-id="g1">'+row('g-know','Knowledge projects on the phone','','3h',318)+row('g-a35','Set Samsung A35 to never lock','','1h',22)+row('g-build','Release builds on the Mac','','2d',164)+'</section>'+head('pi-launcher',2)+'<section class="card" data-id="g2">'+row('g-obs','Observing forecast widget','','6h',204)+row('g-tile','Sky tile redesign','','5d',77)+'</section>'
GROUPS = GROUPS.replace(f'<span class="chip">{ic("folder")}<i></i></span>','')
def keys():
    r=lambda s,c='': f'<div class="kr {c}">'+''.join(f'<i>{k}</i>' for k in s)+'</div>'
    return f'<div class="kb" data-id="keyboard">{r("1234567890")}{r("qwertyuiop")}{r("asdfghjkl","in")}<div class="kr"><i class="w m"></i>{"".join(f"<i>{k}</i>" for k in "zxcvbnm")}<i class="w m"></i></div><div class="kr"><i class="w m">?123</i><i class="m">,</i><i class="sp"></i><i class="m">.</i><i class="w go"></i></div></div>'
STOP = f'<header class="top"><button class="ib" data-id="close-search" aria-label="Close search">{ic("back")}</button><div class="sf" data-id="search">{ic("search")}<span>storage</span><em></em><button aria-label="Clear">{ic("x")}</button></div></header>'
HITS = '<section class="card" data-id="hits">'+row('h1','Move Mac Studio storage to external drives','mac-studio-infrastructure / manage-storage-tiers','19h',2712)+row('h2','Roll out standard session storage','pi-android','4d',431)+row('h3','Check the nightly backup','mac-studio-infrastructure','4d',41)+row('h4','Photo library on FileStore','HomeAgentic','2w',58,named=False)+'</section>'
LAST='Updated: my memory now says Allison eats gluten-free and you don’t, and both lines say so.'
H=dict(pose='idle',text=LAST,at='Wed 23:30')
W=dict(pose='work',text='Checking three calendars for Friday afternoon',at='now',work=True)
Q=dict(pose='ask',text='Shall I move Friday’s dentist to 14:30? The 10:00 slot clashes with the school play.',at='10:52',ask=True)
BASE=(ROOT/'base.css').read_text()
for d in 'ab':
    (ROOT/d/'theme.css').write_text(BASE+(ROOT/f'{d}.css').read_text())
    P={
     'home': top(d)+f'<div class="list">{pinned(False)}{RECENT}</div>'+dock(d,H),
     'view': top(d,open=True)+f'<div class="list">{pinned(False)}{RECENT}</div>'+'<div class="veil"></div>'+menu()+dock(d,H),
     'filtered': top(d,on=True)+f'<div class="list">{CHIPS}{pinned(True)}{GROUPS}</div>'+dock(d,W),
     'search': STOP+f'<div class="list">{HITS}</div>'+keys(),
     'asks': top(d)+f'<div class="list">{pinned(True)}{RECENT}</div>'+dock(d,Q)}
    for n,h in P.items(): (ROOT/d/f'{n}.html').write_text(f'<main class="scr{" dark" if n=="asks" else ""}" data-id="drawer">{h}</main>\n')
