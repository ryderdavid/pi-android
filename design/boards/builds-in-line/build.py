"""Writes every screen of this board. Run it, then render."""
import pathlib, re
ROOT = pathlib.Path(__file__).parent
src = (ROOT.parent/'drawer-quiet-bottom/build.py').read_text().split("BASE=(ROOT")[0]
exec(src.replace("ROOT = pathlib.Path(__file__).parent",""))
I['build'] = '<path d="M12 2 2 7l10 5 10-5zM2 12l10 5 10-5M2 17l10 5 10-5"/>'
I['warn'] = '<path d="m21.73 18-8-14a2 2 0 0 0-3.46 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3M12 9v4M12 17h.01"/>'
def cap(p): return '<span class="cap"><img src="../assets/captain-idle.png" alt=""></span>'
# id, title, short title, where, state, time, (missing, tail)
F=('follow','Following another copy','Following another copy','follow-other-copy','Building','4 min')
S=('select','Block select and quotes','Block select','block-select-and-quotes','Ready, needs your yes','')
C=('crew','Assistant crew: standing portraits','Assistant crew','assistant-crew','Still being worked on','')
V=('voice','Wake word while music is playing','Wake word','VoiceBar main','Installing','1 min')
def fact(i,lack):
    if i==0: return ''
    if lack: return f'<div class="lack">{ic("warn")}Lacks {lack}</div>'
    return f'<div class="ok">{ic("check")}{"Contains the build ahead" if i==1 else "Contains both builds ahead"}</div>'
def bubble(i,bad=False,sm=False): return f'<i class="bub{" now" if i==0 else ""}{" bad" if bad else ""}{" sm" if sm else ""}">{"" if i==0 or sm else i+1}</i>'
FIX='<button class="fix" data-id="fix">Ask this chat to add it</button>'
def body(d,proj,items,lacks,sel=0):
    head=f'<div class="proj">{ic("folder")}<b>{proj}</b></div>'
    if d in 'ac':
        out=[]
        for i,(id,t,_,w,st,tm) in enumerate(items):
            lack=lacks.get(i); cut=lacks.get(i) if d=='c' else lacks.get(i+1)
            out.append(f'<div class="bd{" cut" if cut else ""}" data-id="build-{id}">{bubble(i,lack)}<div class="bt"><div class="l1"><b>{t}</b>{f"""<span class="age">{tm}</span>""" if tm else ""}</div><div class="sub">{st} · {w}</div>{fact(i,lack)}{FIX if lack else ""}</div></div>')
        h=''.join(out[::-1] if d=='c' else out)
        return f'<div class="body" data-id="project-{proj}">{head}<div class="line">{h}</div></div>'
    if len(items)==1: sel=0
    h=''.join(f'<button class="stop{" cut" if lacks.get(i+1) else ""}{" sel" if i==sel else ""}" data-id="build-{x[0]}">{bubble(i,lacks.get(i))}<b>{x[2]}</b><small>{ {0:x[4]}.get(i, "Needs your yes" if "yes" in x[4] else "In progress")}</small></button>' for i,x in reversed(list(enumerate(items))))
    id,t,_,w,st,tm=items[sel]
    det=f'<div class="det" data-id="detail"><div class="l1"><b>{t}</b><span class="age">{tm}</span></div><div class="sub">{st} · {w}</div>{fact(sel,lacks.get(sel))}{FIX if lacks.get(sel) else ""}</div>'
    return f'<div class="body" data-id="project-{proj}">{head}<div class="track">{h}</div>{det}</div>'
def card(d,groups,folded=False,sel=0):
    n=sum(len(g[1]) for g in groups); bad=any(g[2] for g in groups)
    chip=(f'<span class="chip bad">{ic("warn")}1 lacks a build</span>' if bad else '<span class="chip go">Building</span>') if folded else ''
    mini=''
    if folded:
        g=groups[0]; mini='<span class="mini" data-id="mini-line">'+''.join(bubble(i,g[2].get(i),True)+(f'<u class="{"bad" if g[2].get(i) else ""}"></u>' if i else '') for i in reversed(range(len(g[1]))))+'</span>'
    h=f'<button class="ph" data-id="builds-header" data-label="Builds header">{ic("build")}<b>Builds</b><span class="cnt">{n}</span>{mini}<span class="end">{chip}</span>{ic("down" if folded else "up","chev")}</button>'
    return f'<section class="card" data-id="builds">{h}{"" if folded else "".join(body(d,*g,sel=sel) for g in groups)}</section>'
BASE=(ROOT/'base.css').read_text()+(ROOT/'../drawer-quiet-bottom/a.css').read_text()+(ROOT/'builds.css').read_text()
PI=('pi-android',[F,S,C],{}); BAD=('pi-android',[F,C,S],{1:'Following another copy'})
for d in 'abc':
    (ROOT/d/'theme.css').write_text(BASE)
    P={'open':card(d,[PI],sel=1),'folded':card(d,[BAD],True),'missing':card(d,[BAD],sel=1),'two':card(d,[('pi-android',[F,S],{}),('VoiceBar',[V],{})])}
    for n,c in P.items():
        (ROOT/d/f'{n}.html').write_text(f'<main class="scr{" dark" if n=="two" else ""}" data-id="drawer">{top("a")}<div class="list">{c}{pinned(True)}{RECENT}</div>{dock("a",H)}</main>\n')
