"""Writes every screen of this board. Run it, then render."""
import pathlib
ROOT=pathlib.Path(__file__).parent
exec((ROOT.parent/'drawer-quiet-bottom/build.py').read_text().split('def row(')[0].replace('ROOT = pathlib.Path(__file__).parent',''))
I.update(right='<path d="m9 18 6-6-6-6"/>',doc='<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8zM14 2v6h6M8 13h8M8 17h5"/>',list='<path d="m3 6 1.5 1.5L7 5M3 12.5 4.500 14 7 11.500M3 19l1.500 1.500L7 18M11 6.500h10M11 13h10M11 19.500h10"/>',
 chat='<path d="M21 11.500a8.400 8.400 0 0 1-12 7.600L3 21l1.900-5.700A8.400 8.400 0 1 1 21 11.500z"/>',newchat='<path d="M20 11V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v13l4-3.500h4M18 14.500v6M15 17.500h6"/>')
STOPS=['Planned','In work','On main','Built','Installed','Closed']
# at: the stop it stands at, 0 to 5
def trk(at,cls='n',n=6):
    if at==n-1: return '<span class="trk" role="img" aria-label="Closed">'+'<u class="all"></u>'.join('<i class="all"></i>' for _ in range(n))+'</span>'
    h=''
    for i in range(n):
        if i: h+=f'<u class="{"d" if i<=at else ""}"></u>'
        h+=f'<i class="{"d" if i<at else cls if i==at else ""}"></i>'
    return f'<span class="trk" role="img" aria-label="{STOPS[at]}, stop {at+1} of {n}">{h}</span>'
def c(id,t,proj,at,state,age,kind='',path=True,sel=False,n=6,part=None):
    st=f'<span class="{kind}">{state}</span>'
    if path: line=trk(at,'w' if kind=='bad' else 'n',n)+st
    elif part: line=f'<span class="pt"><u style="width:{part}%"></u></span>'+st
    else: line=st
    if not path and not part: return f'<button class="c{" sel" if sel else ""}" data-id="change-{id}"><span class="t"><b>{t}</b><span class="age">{age}</span></span><span class="w">{proj} · {state}</span></button>'
    return f'<button class="c{" sel" if sel else ""}" data-id="change-{id}"><span class="t"><b>{t}</b><span class="age">{age}</span></span><span class="w">{proj}</span><span class="p">{line}</span></button>'
def tick(id,on,row): return f'<div class="tickrow"><i class="tick{" on" if on else ""}" data-id="tick-{id}" data-label="Tick {id}"><u>{ic("check") if on else ""}</u></i>{row}</div>'
def card(id,x): return f'<section class="card" data-id="{id}">{x}</section>'
def grp(id,t,s,x): return f'<div data-id="{id}"><div class="gt"><b>{t}</b><span>{s}</span></div>{card(id+"-card",x)}</div>'
def foot(id,t): return f'<button class="foot" data-id="{id}">{t}{ic("down")}</button>'
def fold(id,t,s): return card(id,f'<button class="fold" data-id="{id}-open"><span><b>{t}</b><small>{s}</small></span>{ic("right")}</button>')
def head():
    return f'<header class="top"><button class="ib" aria-label="Back">{ic("back")}</button><div class="seg" data-id="tabs"><span>Sessions</span><b>Changes</b><span>Feed<u class="dot"></u></span></div><span class="gapx"></span><button class="ib" data-id="search" aria-label="Search">{ic("search")}</button></header>'
def bar(open_=True):
    return f'<div class="sum" data-id="filters"><button class="f{" sel" if open_ else ""}" data-id="filter-open">Open</button><button class="f{"" if open_ else " sel"}" data-id="filter-closed">Closed</button><button class="f r" data-id="filter-project">{ic("folder")}All projects{ic("down")}</button></div>'
def send(n): return f'<div class="send" data-id="send-row"><button class="fix" data-id="build">Build these {n}</button><span>With everything on main, right away</span></div>'

def listA(sel=False,short=False):
    you=(c('made','Made for you: everything the assistant made','pi-android · build 122',4,'Installed. Does it work?','36m','you',sel=sel)
      +c('budget','Dictation uses less of the processor','VoiceBar · build 1.10.160',4,'Installed. Does it work?','2d','you')
      +c('delegation','Hand work to several helpers at once','pi-studio-extensions',0,'Planned. Shall it start?','5d','you',n=5)+foot('more-you','6 more to try'))
    ready=tick('folded',True,c('folded','Text under a card folds away','pi-android',2,'On main','5h'))+tick('copy','on',c('copy','Follow the other copy of a chat','pi-android',2,'On main','7h'))+send(2)
    work=(c('elements','Elements the assistant makes for itself','pi-android · first part is in build 112',1,'In work, 4 of 15 tasks','now')
      +c('flats','Ask questions about an analysis','flats-evaluator',1,'Stopped: a test fails','3h','bad',n=5)
      +c('watch','Builds in the feed and on the lock screen','pi-android · build 124',3,'Building, 4 min','4m'))
    h=bar()+grp('needs-you','Waiting for you','9',you)
    if short: return h+grp('under-way','Under way','3',work)
    return h+grp('ready','Ready to build','2, in no build yet',ready)+grp('under-way','Under way','3',work)+f'<div style="display:flex;flex-direction:column;gap:10px">{fold("unclosed","18 look done but were never closed","All tasks ticked. Check them and close them together")}{fold("quiet","Quiet for two weeks","Old plans, by project")}</div>'
def stn(id,t,s,n,x='',hot=False):
    return f'<div class="st{"" if n else " none"}" data-id="stop-{id}"><i class="bub{" hot" if hot else "" if n else " zero"}">{n or ""}</i><div class="gt"><b>{t}</b><span>{s}</span></div>{card(id+"-card",x) if x else ""}</div>'
def listB(sel=False,short=False):
    P=dict(path=False)
    inst=(c('made','Made for you: everything the assistant made','pi-android',4,'build 122','36m',sel=sel,**P)+c('budget','Dictation uses less of the processor','VoiceBar',4,'build 1.10.160','2d',**P)+foot('more-you','6 more to try'))
    main=tick('folded',True,c('folded','Text under a card folds away','pi-android',2,'nothing left to merge','5h',**P))+tick('copy',True,c('copy','Follow the other copy of a chat','pi-android',2,'nothing left to merge','7h',**P))+send(2)
    work=(c('elements','Elements the assistant makes for itself','pi-android · first part is in build 112',1,'4 of 15 tasks','now',path=False,part=27)
      +c('flats','Ask questions about an analysis','flats-evaluator',1,'Stopped: a test fails','3h','bad',path=False,part=88))
    h=stn('closed','Closed','2 today',0)
    h+=stn('installed','Installed','does it work?',8,inst,hot=True)
    h+=stn('built','Being built','',1,c('watch','Builds in the feed and on the lock screen','pi-android',3,'build 124, 4 min','4m',**P))
    h+=stn('main','On main','ready to build',2,main)
    if not short: 
        h+=stn('work','In work','',2,work)+stn('plan','Planned','',1,c('delegation','Hand work to several helpers at once','pi-studio-extensions',0,'shall it start?','5d',**P))
    return bar()+f'<div class="ln" data-id="line">{h}</div>'+('' if short else f'<div style="display:flex;flex-direction:column;gap:10px">{fold("unclosed","18 look done but were never closed","All tasks ticked. Check them and close them together")}{fold("quiet","Quiet for two weeks","Old plans, by project")}</div>')

def ts(id,t,when,p,k,extra=''):
    b={'d':ic('check'),'n':'','fut':''}[k]
    return f'<div class="ts {k}" data-id="step-{id}"><i class="bub {k}">{b}</i><div class="tb"><div class="t"><b>{t}</b><span class="age">{when}</span></div>{p}{extra}</div></div>'
def detail():
    P=lambda s,y=False:f'<p class="{"y" if y else ""}">{s}</p>'
    tl=(ts('plan','Planned','12:49',P('Design approved from the board'),'d')
      +ts('work','Work done','14:01',P('4 of 4 tasks, all tests passed'),'d')
      +ts('main','On main','14:01',P('Nothing left on a branch'),'d')
      +ts('built','Built','14:03',P('Build 122'),'d')
      +ts('installed','Installed','14:12',P('On your phone and the Mac. Open the assistant, then the grid button at the top.',True),'n','<div class="acts"><button class="fix" data-id="works">It works</button><button class="fix alt" data-id="wrong">Something is off</button></div>')
      +ts('closed','Closed','',P('Still open until then:'),'fut',f'<div class="lst"><span><u></u>Your yes</span><span><u></u>1 issue, pia-w7i.5</span><span><u></u>Plan not archived</span></div>'))
    def o(id,i,t,s,e='right'): return f'<button class="o" data-id="{id}">{ic(i)}<span><b>{t}</b><small>{s}</small></span>{ic(e)}</button>'
    opens=card('opens',o('document','doc','Change document','Why, what changes, design, 5 tasks')+o('issues','list','Issues','pia-w7i · 4 closed, 1 open'))
    chats=f'<div data-id="chats"><div class="gt"><b>Chats</b><span>2 worked on this</span></div>'+card('chats-card',o('chat-1','chat','Gallery of what the assistant made','Did the work · 36m ago')+o('chat-2','chat','Where do all the things he makes go?','Where it was planned · archived')+o('chat-new','newchat','New chat about this change','Starts with the document and this path'))+'</div>'
    return f'<div class="det2"><div class="dh" data-id="title"><h1>Made for you: everything the assistant made</h1><p>pi-android · made-things-gallery</p></div>{card("path",f"""<div class="tl">{tl}</div>""")}{opens}{chats}</div>'
def dhead(): return f'<header class="top" style="border-bottom-color:transparent"><button class="ib" aria-label="Back">{ic("back")}</button><span class="gapx"></span><button class="ib" data-id="change-more" aria-label="More">{ic("more")}</button></header>'
def closed(d):
    def r(id,t,p,s,age): 
        return f'<button class="c" data-id="closed-{id}"><span class="t"><b>{t}</b><span class="age">{age}</span></span><span class="w">{p}</span>'+(f'<span class="p">{trk(5)}<span>{s}</span></span>' if d=='a' else f'<span class="w">{s}</span>')+'</button>'
    def day(t,x): return f'<div data-id="day-{t.split()[0].lower()}"><div class="day">{t}</div>{card("day-card",x)}</div>'
    return bar(False)+fold('unclosed','18 look done but were never closed','All tasks ticked. Check them and close them together')+day('Today',r('install','Follow Pi’s own installer','pi-android','You said it works','09:40')+r('flats','Screen and review flats','flats-evaluator','You said it works','08:15'))+day('Yesterday',r('goal','Goal: a card instead of a terminal','pi-android','You said it works','21:30')+r('voice','A quieter voice key','pi-android','You said it works','19:05')+r('rel','Releases take minutes, not twenty','pi-android','No try-out needed, tests proved it','16:48'))
CSS=(ROOT/'../builds-ready/b/theme.css').read_text()+(ROOT/'changes.css').read_text()
for d,l in (('a',listA),('b',listB)):
    (ROOT/d/'theme.css').write_text(CSS)
    S={'open':f'<main class="scr">{head()}<div class="chg">{l()}</div></main>','change':f'<main class="scr">{dhead()}{detail()}</main>',
       'closed':f'<main class="scr dark fit">{head()}<div class="chg">{closed(d)}</div></main>',
       'unfolded':f'<main class="scr fit">{head()}<div class="two2"><div><div class="chg">{l(True,True)}</div></div><div>{detail()}</div></div></main>'}
    for n,h in S.items(): (ROOT/d/f'{n}.html').write_text(h+'\n')
