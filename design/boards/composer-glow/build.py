"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT = pathlib.Path(__file__).parent
S = lambda d,c='': f'<svg class="{c}" viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
BARS=S('<path d="M4 7h16M4 12h12M4 17h8"/>'); DOTS=S('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>')
TERM=S('<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m7 9 3 3-3 3M13 15h4"/>'); FOLD=S('<path d="M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>')
PLUS=S('<path d="M5 12h14M12 5v14"/>'); UP=S('<path d="m5 12 7-7 7 7M12 19V5"/>'); CLIP=S('<path d="m16 6-8.4 8.6a2 2 0 0 0 2.8 2.8l8.4-8.6a4 4 0 0 0-5.6-5.6l-8.4 8.6a6 6 0 0 0 8.5 8.5L21 12.5"/>'); BULB=S('<path d="M15 14c.2-1 .7-1.7 1.5-2.5A5 5 0 0 0 18 8 6 6 0 0 0 6 8c0 1.5.5 2.7 1.5 3.5.8.8 1.3 1.5 1.5 2.5M9 18h6M10 22h4"/>'); DOWN=S('<path d="m6 9 6 6 6-6"/>')
def keys():
    r=lambda s,c='': f'<div class="kr {c}">'+''.join(f'<i>{k}</i>' for k in s)+'</div>'
    return f'<div class="kb" data-id="keyboard"><div class="sug"><span>the</span><span>me</span><span>a</span></div>{r("1234567890")}{r("qwertyuiop")}{r("asdfghjkl","in")}<div class="kr"><i class="w m"></i>{"".join(f"<i>{k}</i>" for k in "zxcvbnm")}<i class="w m"></i></div><div class="kr"><i class="w m">?123</i><i class="m">,</i><i class="sp"></i><i class="m">.</i><i class="w go"></i></div></div>'
def bar(): return f'<header class="top"><div class="cap t">{BARS}<span><b>Drawer agent dock revision 6 …</b><small>pi-android / add-agent-chat</small></span></div><div class="cap">{TERM}{FOLD}{DOTS}</div><button class="orb" aria-label="New chat">{PLUS}</button></header>'
def tools(): return f'<div class="tl"><span class="md">claude-opus-5-6 {DOWN}<u></u><code>medium</code></span><span class="rd">{BULB}</span><span class="pc">36%</span></div>'
def comp(text, ph=False, full=True, busy=False, folded=False):
    if folded: return f'<div class="cmp {"busy" if busy else ""} fo" data-id="composer"><span class="ph">Message pi…</span><button class="stop" aria-label="Stop"></button></div>'
    if not full: return f'<div class="cmp foc one" data-id="composer"><em></em><span class="ph">{text}</span><button class="send off" aria-label="Send">{UP}</button></div>'
    return f'<div class="cmp foc" data-id="composer">{tools()}<div class="tx">{text}<em></em></div><div class="bt"><code>/</code><code>@</code><code>!</code>{CLIP}<button class="send" aria-label="Send">{UP}</button></div></div>'
TALK='<p>That was <b>B, Beside the search</b>. It’s still on the board, next to the version we built.</p><p><b>Nothing new:</b> he’s a small round button to the left of the search field, with his cap poking out of the top.</p><p><b>New message or question:</b> a speech bubble opens above him with his name and up to two lines of text.</p><p>B is only a drawing. If you’d like to switch, I can build it in place of the dock.</p>'
D={
 'chat':('dark',lambda: bar()+f'<div class="feed">{TALK}</div>'+comp('can we do that way instead<br><br>and in the agent chat the same swipe should open the drawer there too')+keys()),
 'agent':('dark',lambda: f'<header class="top ag"><div class="cap rnd">{BARS}</div><div class="cap who"><img src="../assets/captain-idle.png" alt=""><b>Cpt. Barnacles</b></div><s></s></header><div class="feed bub"><div><p><b>Household:</b> grocery-list-wizard, fitted-cad-and-printing, photo-and-visual-mockups</p><p><b>Comms/admin:</b> email-and-calendar, inbox-triage, draft-fidelity, request-to-result</p><p>You can run any of them by name with a slash. Want the details on one?</p></div></div>'+comp('Message Cpt. Barnacles',full=False)+keys()),
 'light':('light',lambda: bar()+f'<div class="feed">{TALK}</div>'+comp('can we do that way instead<br><br>and in the agent chat the same swipe should open the drawer there too')+keys()),
 'working':('dark',lambda: bar()+f'<div class="feed">{TALK}<p class="wk">Working · Running the unit tests</p></div>'+comp('',folded=True,busy=True)+'<div class="nav"></div>'),
}
for d in ('a','b','today'):
    (ROOT/d/'theme.css').write_text((ROOT/'base.css').read_text()+(ROOT/f'{d}.css').read_text())
    for n,(t,f) in D.items(): (ROOT/d/f'{n}.html').write_text(f'<main class="scr {t}" data-id="screen">{f()}</main>\n')
