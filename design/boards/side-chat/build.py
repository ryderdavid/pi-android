"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT=pathlib.Path(__file__).parent
S=lambda d:f'<svg viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
BARS=S('<path d="M4 7h16M4 12h12M4 17h8"/>');DOTS=S('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>')
TERM=S('<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m7 9 3 3-3 3M13 15h4"/>');FOLD=S('<path d="M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>')
PLUS=S('<path d="M5 12h14M12 5v14"/>');UP=S('<path d="m5 12 7-7 7 7M12 19V5"/>');CLIP=S('<path d="m16 6-8.4 8.6a2 2 0 0 0 2.8 2.8l8.4-8.6a4 4 0 0 0-5.6-5.6l-8.4 8.6a6 6 0 0 0 8.5 8.5L21 12.5"/>')
BULB=S('<path d="M15 14c.2-1 .7-1.7 1.5-2.5A5 5 0 0 0 18 8 6 6 0 0 0 6 8c0 1.5.5 2.7 1.5 3.5.8.8 1.3 1.5 1.5 2.5M9 18h6M10 22h4"/>');DOWN=S('<path d="m6 9 6 6 6-6"/>')
GRID=S('<rect x="3" y="3" width="8" height="8" rx="2"/><rect x="13" y="3" width="8" height="8" rx="2"/><rect x="3" y="13" width="8" height="8" rx="2"/><rect x="13" y="13" width="8" height="8" rx="2"/>')
X=S('<path d="M18 6 6 18M6 6l12 12"/>');BACK=S('<path d="m12 19-7-7 7-7M19 12H5"/>');CHK=S('<path d="M20 6 9 17l-5-5"/>');SPIN=S('<path d="M21 12a9 9 0 1 1-6.2-8.6"/>')
PIN=S('<path d="M12 17v5M9 10.8a2 2 0 0 1-1.1 1.8l-1.8.9A2 2 0 0 0 5 15.2V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.8a2 2 0 0 0-1.1-1.7l-1.8-.9a2 2 0 0 1-1.1-1.8V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"/>')
RET=S('<path d="m9 10-5 5 5 5"/><path d="M20 4v7a4 4 0 0 1-4 4H4"/>')
bar=f'<header class="top" data-id="top-bar"><div class="cap t">{BARS}<span><b>Offline search</b><small>reader / add-offline-search</small></span></div><div class="cap">{TERM}{FOLD}{DOTS}</div><span class="orb">{PLUS}</span></header>'
def btw(on=False):
    return f'<button class="btw{" on" if on else ""}" data-id="btw-pill" aria-label="Side chat{", new answer" if on else ""}">/btw</button>'
def comp(on=False,ext=False,model='claude-opus-5-6',count=True):
    e=f'<span class="ext" data-id="ext-pill" aria-label="Extensions, 4">{GRID}{"Ext" if ext else ""}{"<code>4</code>" if count else ""}</span>'
    return f'<div class="cmp" data-id="composer"><div class="tl"><div class="scrollrow"><span class="md">{model} {DOWN}<u></u><code>medium</code></span><span class="rd">{BULB}</span>{btw(on)}{e}</div><span class="pc">36%</span></div><div class="tx" style="color:var(--ph)">Type to steer or queue…</div><div class="bt"><code>/</code><code>@</code><code>!</code>{CLIP}<span style="margin-left:auto" class="stop"></span></div></div>'
strip='<div class="strip" data-id="status-strip"><span>spec: 4/9</span><span>tests: 21 of 38</span></div><div class="nav"></div>'
folded=f'<div class="cmp busy fo" data-id="composer"><span class="ph">Message pi…</span>{btw(True)}<span class="stop"></span></div>'
work=f'<div class="you" data-id="task">Add offline search to saved articles</div><p data-id="main-reply">I’ve added the search table and a migration from version 3. Next I’m running the unit tests, then I’ll wire up the search field.</p><div class="run" data-id="working">{SPIN}<b>Working</b><code>testDebugUnitTest</code></div>'
main=lambda c:bar+f'<div class="feed" data-id="main-feed">{work}</div>'+c+strip
def head(n=2,close='Close'):
    return f'<div class="hd" data-id="side-header"><div><h2>Side chat</h2><small>Sees this chat and its files</small></div><button class="cnt" data-id="pins-button" aria-label="{n} pinned">{PIN}{n}</button><button class="ib" data-id="side-more" aria-label="More">{DOTS}</button><button class="ib" data-id="side-close" aria-label="{close}">{X}</button></div>'
sub=lambda t:f'<div class="hd" style="padding-left:4px" data-id="side-header"><button class="ib" aria-label="Back to side chat">{BACK}</button><div><h2>{t}</h2></div><button class="ib" aria-label="Close">{X}</button></div>'
ask=f'<div class="ask" data-id="side-composer"><span>Ask on the side</span><button class="send off" aria-label="Send">{UP}</button></div>'
acts=f'<div class="acts" data-id="answer-actions"><button data-id="bring-back">{RET}Bring back</button><button data-id="pin">{PIN}Pin for later</button></div>'
q1='<div class="you" data-id="side-q1">Will articles I already saved show up in search?</div>'
a1='<p data-id="side-a1">Not yet. The migration creates an empty index, so only articles saved after the update would be found. Rebuilding the index once at the end of the migration fixes that, with no download.</p>'
q2='<div class="you" data-id="side-q2">Could it search my highlights too?</div>'
a2='<p data-id="side-a2">Yes, but highlights live in their own table, so they need a second index. I’d keep it out of this change.</p>'
q3='<div class="you" data-id="side-q3">pin that for later</div>'
card=f'<div class="pc2" data-id="pin-card"><div class="s">{CHK}Pinned to the reader board</div><h3>Search inside highlights</h3><p>Needs its own index. Came up while adding offline search.</p><div><button class="st" style="padding-left:0" data-id="pin-edit">Edit</button><button class="st" data-id="pin-undo">Undo</button></div></div>'
row=lambda t,m,i:f'<div class="pr" data-id="{i}"><div><b>{t}</b><small>{m}</small></div><button class="st" aria-label="Start {t}">Start</button></div>'
pins=f'<div class="body"><p class="hint" data-id="pins-hint">Ideas set aside for reader. Pi won’t pick them up until you start one.</p><div>{row("Search inside highlights","rdr-42, today, from this chat","pin-1")}{row("Sort results by when I last opened the article, not when I saved it","rdr-38, yesterday, from Reading list polish","pin-2")}{row("Share a saved article as a PDF","rdr-31, Dec 19, from Share button","pin-3")}</div></div>'
review=f'<div class="body"><div class="seg" data-id="what-to-send"><button class="on">Summary</button><button>Whole side chat</button></div><div class="ed" data-id="summary-text">Articles saved before the update must be searchable too. Rebuild the index once at the end of the migration, from the articles already on the phone.<em></em></div><p class="hint" data-id="when-it-lands">Pi is still working. It reads this when the current task finishes.</p></div><button class="go" data-id="add-to-chat">Add to main chat</button>'
sheet=lambda x:main(comp())+f'<div class="scrim"></div><div class="sheet" data-id="side-drawer">{x}</div>'
D={'quiet':('dark',main(comp())),
 'drawer':('dark',sheet(head()+f'<div class="body">{q1}{a1}{acts}</div>'+ask)),
 'lit':('dark',main(comp(True))),
 'folded':('dark',main(folded)),
 'pinned':('dark',sheet(head(3)+f'<div class="body">{q2}{a2}{q3}{card}</div>'+ask)),
 'pins':('dark',sheet(sub('Pinned for later')+pins)),
 'review':('dark',sheet(sub('Bring back to main chat')+review)),
 'unfolded':('light',f'<section>{main(comp(model='claud…5-6',count=False))}</section><div class="pane" data-id="side-pane">{head(3)}<div class="body">{q1}{a1}{q2}{a2}{q3}{card}</div>{ask}</div>')}
(ROOT/'a/theme.css').write_text((ROOT/'../composer-glow/base.css').read_text()+(ROOT/'../composer-glow/b.css').read_text()+(ROOT/'side.css').read_text())
for n,(t,h) in D.items():(ROOT/'a'/f'{n}.html').write_text(f'<main class="scr {t}{" duo" if n=="unfolded" else ""}" data-id="screen">{h}</main>\n')
