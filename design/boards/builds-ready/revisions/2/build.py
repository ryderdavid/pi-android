"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT = pathlib.Path(__file__).parent
exec((ROOT.parent/'drawer-quiet-bottom/build.py').read_text().split("BASE=(ROOT")[0].replace("ROOT = pathlib.Path(__file__).parent",""))
I['build'] = '<path d="M12 2 2 7l10 5 10-5zM2 12l10 5 10-5M2 17l10 5 10-5"/>'
def cap(p): return '<span class="cap"><img src="../assets/captain-idle.png" alt=""></span>'
FEED=('feed','Feed section for streaming updates','Building · release/feed','4 min','')
GLASS=('glass','Canvas glass and the project picker','Ready, needs your yes · release/canvas-glass','','Contains the build ahead')
FILES=('files','Files for the assistant','On main','Build')
QUOTES=('quotes','Block select and quotes','On main','Build')
SPACES=('spaces','Spaces show inline in the timeline','Still has to be merged · 1 commit','Merge and build')
READY=[FILES,QUOTES,SPACES]
def line(items):
    h=''
    for i,(id,t,sub,tm,ok) in enumerate(items):
        join=sub.startswith('Merging')
        b='<i class="bub now"></i>' if i==0 else f'<i class="bub{" join" if join else ""}"><em style="font-style:normal">{i+1}</em></i>'
        h+=f'<div class="bd" data-id="build-{id}">{b}<div class="bt"><div class="l1"><b>{t}</b>{f"""<span class="age">{tm}</span>""" if tm else ""}</div><div class="sub">{sub}</div>{f"""<div class="ok">{ic("check")}{ok}</div>""" if ok else ""}</div></div>'
    return f'<div class="line">{h}</div>'
def ready(d,items,ticked=(),wait=0):
    rows=''
    for id,t,sub,act in items:
        lead=f'<i class="tick{" on" if id in ticked else ""}" data-id="tick-{id}"><u>{ic("check") if id in ticked else ""}</u></i>' if d=='b' else ''
        end=f'<button class="go2" data-id="send-{id}">{act}</button>' if d=='a' else ''
        rows+=f'<div class="rr" data-id="ready-{id}">{lead}<div class="bt"><b>{t}</b><div class="sub">{sub}</div></div>{end}</div>'
    send=''
    if ticked:
        after=f'As one build, after the {wait} in line' if wait>1 else 'As one build, right away'
        send=f'<div class="send"><button class="fix" data-id="send">Build these {len(ticked)}</button><span>{after}</span></div>'
    return f'<div class="rh" data-id="ready-head"><b>Ready to build</b><span>{len(items)}, in no build yet</span></div><div class="rl">{rows}</div>{send}'
def card(inner,n,chev='up',mini='',end=''):
    return f'<section class="card" data-id="builds"><button class="ph" data-id="builds-header" data-label="Builds header">{ic("build")}<b>Builds</b><span class="cnt">{n}</span>{mini}<span class="end">{end}</span>{ic(chev,"chev")}</button>{inner}</section>'
def body(x): return f'<div class="body" data-id="project">'+f'<div class="proj">{ic("folder")}<b>pi-android</b></div>{x}</div>'
CSS=(ROOT/'../builds-in-line/base.css').read_text()+(ROOT/'../drawer-quiet-bottom/a.css').read_text()+(ROOT/'../builds-in-line/builds.css').read_text()+(ROOT/'ready.css').read_text()
MINI='<span class="mini" data-id="mini-line"><i class="bub sm"></i><u></u><i class="bub now sm"></i></span>'
for d in 'ab':
    (ROOT/d/'theme.css').write_text(CSS)
    if d=='a':
        sent=line([FEED,GLASS,('files','Files for the assistant','Merging the 2 builds ahead · just now','','')])+ready(d,[QUOTES,SPACES])
    else:
        sent=line([FEED,GLASS,('files','Files for the assistant, Block select and quotes','Merging the 2 builds ahead · just now','','')])+ready(d,[SPACES])
    t=('files','quotes') if d=='b' else ()
    P={'open':card(body(line([FEED,GLASS])+ready(d,READY,t,2)),2),'sent':card(body(sent),3),
       'idle':card(body(ready(d,READY,t)),0).replace('<span class="cnt">0</span>',''),
       'folded':card('',2,'down',MINI,'<span class="chip" data-id="ready-chip">3 ready</span>')}
    for n,c in P.items():
        (ROOT/d/f'{n}.html').write_text(f'<main class="scr{" dark" if n=="idle" else ""}" data-id="drawer">{top("a")}<div class="list">{c}{pinned(True)}{RECENT}</div>{dock("a",H)}</main>\n')
