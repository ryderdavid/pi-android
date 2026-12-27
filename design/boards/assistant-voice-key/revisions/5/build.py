"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT=pathlib.Path(__file__).parent
S=lambda d:f'<svg viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
MIC=S('<path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2M12 19v3"/>')
UP=S('<path d="m5 12 7-7 7 7M12 19V5"/>')
CLOUD=S('<path d="M17.5 19H9a7 7 0 1 1 6.7-9h1.8a4.5 4.5 0 1 1 0 9z"/>')
SQ=S('<rect x="5" y="5" width="14" height="14" rx="2"/>')
X=S('<path d="M18 6 6 18M6 6l12 12"/>')
EXTRA='''
/* this board */
:root{--st:0px;--glyph:18px}
.dark{--grey:#314C56;--greyink:#FBFDFD;--rest:rgba(255,255,255,.065);--restrim:rgba(255,255,255,.10)}
.light{--grey:#E8E0CC;--greyink:#121A1D;--rest:rgba(0,0,0,.055);--restrim:rgba(0,0,0,.10)}
.feed{padding-top:0}.cmp{margin-top:2px}
.key{width:40px;height:40px;flex:none;border-radius:50%;display:grid;place-items:center}
.key svg{width:var(--glyph);height:var(--glyph)}
.key.stop svg{width:14px;height:14px;fill:currentColor;stroke:none}
.orb{--c:var(--accent);color:var(--on);background:linear-gradient(color-mix(in oklab,var(--c) 82%,#fff),var(--c) 48%,color-mix(in oklab,var(--c) 84%,#000));box-shadow:inset 0 .9px 0 color-mix(in oklab,var(--c) 58%,#fff),inset 0 0 0 .9px color-mix(in oklab,var(--c) 85%,#000)}
.grey{--c:var(--grey);color:var(--greyink)}
.calm{background:var(--rest);color:var(--muted);box-shadow:inset 0 0 0 .65px var(--restrim)}
.strip{flex:none;margin:0 12px 10px;min-height:48px;border-radius:16px;padding:0 12px;display:flex;align-items:center;gap:9px;background:color-mix(in srgb,var(--card) 94.5%,var(--accent));box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--accent) 44%,transparent);font-size:13px;font-weight:500}
.strip span{flex:1}.strip>svg,.x svg{width:14px;height:14px;color:var(--accent)}
.x{width:32px;height:32px;flex:none;margin-right:-1px;border-radius:50%;display:grid;place-items:center;background:var(--rest);box-shadow:inset 0 0 0 .65px var(--restrim)}
.cap2{width:40px;height:44px;overflow:hidden;display:grid;justify-items:center;align-items:end}.cap2 img{height:44px}
'''
def key(d,state):
    if state=='typed': return f'<button class="key orb" data-id="key" aria-label="Send">{UP}</button>'
    if state=='listening': return f'<button class="key orb stop" data-id="key" aria-label="Done speaking">{SQ}</button>'
    c={'today':'orb grey','a':'calm','b':'orb'}[d]
    return f'<button class="key {c}" data-id="key" aria-label="Talk">{MIC}</button>'
def screen(d,state):
    t='light' if state=='light' else 'dark'
    end=SQ if d=='today' else f'<button class="x" data-id="voice-strip-stop" aria-label="Stop">{X}</button>'
    strip=f'<div class="strip" data-id="voice-strip"><div class="cap2"><img src="../assets/captain-idle.png" alt=""></div><span>Listening…</span>{end}</div>' if state=='listening' else ''
    words='<p>Ask the gym if I can pause instead<em></em></p>' if state=='typed' else '<p class="ph">Message Cpt. Barnacles</p>'
    return f'''<main class="scr {t}" data-id="screen"><div class="feed"><div class="mine">Did anything in the mail need me?</div><p class="said">One thing. Your gym renews on Monday for $240, and cancelling has to be done before then.</p></div>{strip}<div class="cmp {'foc' if state=='typed' else ''}" data-id="composer"><div class="ln has"><button class="mk" data-id="model-mark" aria-label="Thinks with Opus 5.6, in the cloud. Change">{CLOUD}</button>{words}{key(d,state)}</div></div><div class="nav"></div></main>
'''
for d in ('today','a','b'):
    (ROOT/d/'theme.css').write_text((ROOT/'base.css').read_text()+EXTRA)
    for s in ('rest','listening','typed','light'): (ROOT/d/f'{s}.html').write_text(screen(d,s))
