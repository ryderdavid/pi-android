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
TOP = f'<header class="top"><button class="ib" aria-label="Back">{ic("back")}</button><div class="seg"><b>Sessions</b><span>Tree</span></div><button class="ib" aria-label="Menu">{ic("more")}</button></header>'
FILTERS = f'<div class="filters" data-id="filters"><span class="f sel">{ic("hist")}Recent</span><span class="f">{ic("folder")}All projects</span><span class="f">{ic("mark")}Named</span><span class="cnt">67/85</span></div>'
def cap(p): return f'<span class="cap"><img src="../assets/captain-{p}.png" alt=""></span>'
SEARCH = f'<div class="search" data-id="search">{ic("search")}<span>Search sessions, content, or folder…</span></div>'
ORB = f'<button class="orb" data-id="new-session" aria-label="New session">{ic("plus")}</button>'
S = dict(
 quiet=dict(pose='idle', text='Updated: my memory now says Allison eats gluten-free and you don’t, and both lines say so.', at='Wed 23:30', folded=False),
 asks=dict(pose='ask', text='Shall I move Friday’s dentist to 14:30? The 10:00 slot clashes with the school play.', at='10:52', folded=True, ask=True),
 dark=dict(pose='greet', text='The storage move finished overnight. All 2.1 TB checked, nothing missing.', at='07:04', folded=False, new=True),
 offline=dict(pose='sad', text='Can’t reach the Mac', at='', folded=False, off=True),
)
def strip(s):
    ask, new, off = s.get('ask'), s.get('new'), s.get('off')
    badge = '<span class="pill">Needs you</span>' if ask else '<u class="dot"></u>' if new else ''
    end = '<span class="go">Answer</span>' if ask else f'<span class="at">{s["at"]}</span>'
    return f'''<button class="agent{' ask' if ask else ''}{' new' if new else ''}{' off' if off else ''}" data-id="agent" data-label="Cpt. Barnacles">{cap(s['pose'])}<span class="who"><span class="nm"><b>Cpt. Barnacles</b>{badge}</span><span class="msg">{s['text']}</span></span>{end}</button>'''
def dock_a(s): return f'<footer class="dock" data-id="dock">{strip(s)}{FILTERS}<div class="bar">{SEARCH}{ORB}</div></footer>'
def dock_b(s):
    ask, new, off = s.get('ask'), s.get('new'), s.get('off')
    bubble = ''
    if ask or new:
        bubble = f'''<button class="bubble{' ask' if ask else ''}" data-id="bubble" data-label="What he says"><span class="who"><span class="nm"><b>Cpt. Barnacles</b>{'<span class="pill">Needs you</span>' if ask else ''}<span class="at">{s['at']}</span></span><span class="msg">{s['text']}</span></span>{'<span class="go">Answer</span>' if ask else ''}</button>'''
    return f'''<footer class="dock" data-id="dock">{FILTERS}{bubble}<div class="bar"><button class="face{' ask' if ask else ''}{' off' if off else ''}" data-id="agent" data-label="Cpt. Barnacles">{cap(s['pose'])}{'<u class="badge"></u>' if ask or new else ''}{'<u class="badge warn"></u>' if off else ''}</button>{SEARCH}{ORB}</div></footer>'''
BASE = (ROOT/'base.css').read_text()
for d, dock in (('a', dock_a), ('b', dock_b)):
    (ROOT/d/'theme.css').write_text(BASE + (ROOT/f'{d}.css').read_text())
    for n, s in S.items():
        (ROOT/d/f'{n}.html').write_text(f'<main class="scr{" dark" if n == "dark" else ""}" data-id="drawer">{TOP}<div class="list">{pinned(s["folded"])}{RECENT}</div>{dock(s)}</main>\n')
