"""Writes every screen of this board. Run it, then render. Chat names are examples; spec and bead names are from the repo."""
import pathlib,re
ROOT=pathlib.Path(__file__).parent
src=(ROOT.parent/'agent-pill-morph/build.py').read_text()
ns={}
exec(src[src.index('I = dict('):src.index('def row(')],ns); ic=ns['ic']
exec('def top'+src.split('def top')[1].split('def sw')[0],ns); top=ns['top']
ns['I'].update(list='<path d="m3 6 1.5 1.5L7 5M3 13l1.5 1.5L7 12M3 20l1.500 1L7 19M11 6.500h10M11 13.500h10M11 20h10"/>',
 bead='<circle cx="12" cy="12" r="8"/><path d="M12 8v4l2.500 2"/>',play='<path d="M8 5.500v13l10.500-6.500z"/>',circ='<circle cx="12" cy="12" r="8"/>',right='<path d="m9 6 6 6-6 6"/>',
 open='<path d="M20 11.500V6.500a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2V20l4-3.500h3.500M14 17.500h7M18 14.500l3 3-3 3"/>',new='<path d="M20 11.500V6.500a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2V20l4-3.500h4M18 14.500v6M15 17.500h6"/>')
REP='<span class="chip rep"><u></u>Replying</span>'; NEED='<span class="pill">Needs you</span>'
# title, project, age, msgs, state, spec, bead
CH=[('Roll out standard session storage','pi-android','now',431,'rep','standard-session-storage','pia-y9q.5'),
 ('Release checklist card','pi-android','2m',86,'need','add-sign-off-card','pia-9xj.1'),
 ('Agent chat on the A35','pi-android / add-agent-chat','40m',457,'','add-agent-chat',''),
 ('Archive tile in the chat menu','pi-android','1h',52,'','','pia-08b'),
 ('Specs and beads per session','pi-android','now',14,'on','',''),
 ('Observing forecast widget','pi-launcher','6h',204,'','',''),
 ('Tide app boards','pi-studio-extensions','1d',96,'','',''),
 ('Rakazo upgrade notes','HomeAgentic','2d',141,'','','')]
def row(d,i,c):
    t,p,age,n,st,spec,bead=c
    state=REP if st=='rep' else NEED if st=='need' else ''
    work=''
    if d=='a':
        chips=f'<span class="chip">{ic("folder")}<i>{p}</i></span>{state}'
        if spec or bead:
            name=f'<span class="n">{spec}</span>' if spec else '<span class="n">Archive takes the System Prompt tile</span>'
            work=f'<div class="wl" data-id="work-{i}">{ic("list" if spec else "bead")}{name}{f"""<span class="id">{bead}</span>""" if bead else ""}</div>'
    else:
        p=p.split(' / ')[0]
        w=f'<span class="chip wk{"" if spec else " mono"}" data-id="work-{i}">{ic("list" if spec else "bead")}<i>{spec or bead}</i></span>' if spec or bead else ''
        chips=f'<span class="chip pj">{ic("folder")}<i>{p}</i></span>{w}{state}'
    on=st=='on'
    return f'<div class="row{" on" if on else ""}" data-id="chat-{i}"><div class="rb"><div class="l1">{"""<u class="dot"></u>""" if on else ""}<b>{t}</b><span class="age">{age}</span></div><div class="l2">{chips}<span class="cnt">{n} msgs</span></div>{work}</div><button class="tr" aria-label="More">{ic("dots")}</button></div>'
def sessions(d,dark=False):
    pin=f'<section class="card" data-id="pinned"><button class="ph">{ic("pin")}<b>Pinned</b><span class="cnt">3</span><span class="end"></span>{ic("down")}</button></section>'
    rows=''.join(row(d,i,c) for i,c in enumerate(CH))
    msg='Updated: my memory now says Allison eats gluten-free and you don’t.'
    return f'<main class="scr{" dark" if dark else ""}" data-id="screen">{top("a")}<div class="list">{pin}<section class="card" data-id="recent">{rows}</section></div><div class="low"></div><button class="box" data-id="agent-pill"><span class="convex"></span><span class="who"><span class="nm"><b>Cpt. Barnacles</b><span class="at">Wed 23:30</span></span><span class="msg">{msg}</span></span></button><span class="him"><img src="../assets/captain-idle.png" alt=""></span></main>\n'
def jump(kind,label): 
    return f'<button class="jb{" nw" if kind=="new" else ""}" data-id="jump-{re.sub("[^a-z0-9]+","-",label.lower())}" aria-label="{"New chat for" if kind=="new" else "Open the chat for"} {label}"><span>{ic(kind)}</span></button>'
def who(text,run=False,none=False): return f'<span class="w{" none" if none else ""}">{"""<span class="pulse"></span>""" if run else ""}<span class="el">{text}</span></span>'
BEADS={'y':('pia-y9q.5','Roll out standard session storage',who('Working now in “Roll out standard session storage”',True),'open'),
 's':('pia-9xj.1','Hold a chat’s attention: host and daemon',who('Waiting for you in “Release checklist card”'),'open'),
 'm':('pia-08b','Archive takes the System Prompt tile',who('“Archive tile in the chat menu”, 1h ago'),'open'),
 'l':('pia-64j','Auto option in the Idea mode sheet',who('Claimed 3d ago, chat not known',none=True),'new')}
def bead(k,nest=False):
    id,t,w,j=BEADS[k]
    return f'<div class="r{" nest" if nest else ""}" data-id="claimed-{id.replace(".","-")}"><button class="m"><span class="t"><span class="id">{id}</span><b class="el">{t}</b></span>{w}</button>{jump(j,id)}</div>'
def spec(name,c,nxt,w,j,nested=()):
    note='' if nested else w
    btn='' if nested else jump(j,name)
    return f'<div class="r{" hd" if nested else ""}" data-id="spec-{name}"><button class="m"{" style=padding-right:10px" if nested else ""}><span class="t"><b class="el">{name}</b><span class="c">{c}</span></span>{"" if nested else f"""<span class="sub el">{nxt}</span>"""}{note}</button>{btn}</div>'+''.join(bead(k,True) for k in nested)
def card(id,icon,title,n,body): return f'<section class="k" data-id="{id}"><div class="kh">{ic(icon)}<b>{title}</b><span>{n}</span></div>{body}</section>'
def ready(n): 
    xs=[('pia-8hw','Text in the agent chat can’t be selected','P2'),('pia-jjr','Export and import use the phone’s folder','P2'),('pia-83r','Discover LM Studio models dynamically','P2')]
    return card('ready','play','Ready to start',14,''.join(f'<button class="li"><span class="id q">{a}</span><span class="el">{b}</span><span class="c">{c}</span></button>' for a,b,c in xs))
def sheet(body): return f'<main class="scr" data-id="screen"><div class="bk"></div><div class="sc"></div><div class="sheet" data-id="sheet"><div class="grab"></div>{body}</div><div class="navb"></div></main>\n'
def project(d):
    if d=='a':
        claimed=card('claimed','bead','Being worked on',4,''.join(map(bead,'ysml')))
        specs=card('specs','list','Changes in progress',7,
         spec('add-agent-chat','22 of 23','Run the checks on the A35',who('“Agent chat on the A35”, 40m ago'),'open')
         +spec('standard-session-storage','15 of 17','Move the 8 live chats',who('Working now in “Roll out standard session storage”',True),'open')
         +spec('add-sign-off-card','0 of 5','Hold a chat’s attention',who('Waiting for you'),'open'))
        return sheet(claimed+specs+ready(3))
    specs=card('specs','list','Changes in progress',7,
       spec('standard-session-storage','15 of 17','','','',['y'])
       +spec('add-sign-off-card','0 of 5','','','',['s'])
       +spec('add-agent-chat','22 of 23','Run the checks on the A35',who('“Agent chat on the A35”, 40m ago'),'open')
       +spec('instant-new-chat','5 of 6','You: try it on the Fold8, busy and idle',who('Last chat is archived',none=True),'new'))
    return sheet(specs+card('loose','bead','Claimed, no change',2,bead('m')+bead('l'))+ready(3))
def inchat(d):
    T=lambda t,done: f'<div class="task{"" if done else " o"}">{ic("check" if done else "circ")}<span>{t}</span></div>'
    other=f'<div class="r" data-id="also-here"><button class="m"><span class="sub">Another chat is on this too</span>{who("“Check the moved chats”, 25m ago")}</button>{jump("open","other chat")}</div>'
    c=f'<section class="k" data-id="this-spec"><div class="kh">{ic("list")}<b>standard-session-storage</b><span>15 of 17</span></div><div class="bar2"><u style="width:88%"></u></div><div class="r" style="min-height:50px"><span class="m"><span class="t"><b class="el" style="font-weight:600">Roll out and move existing chats</b><span class="id">pia-y9q.5</span></span></span><span style="width:10px"></span></div>{T("Back up the session folders",1)}{T("Move the chats that are idle",1)}{T("Move the 8 chats that were live",0)}{T("Archive the change",0)}{other}</section>'
    al=f'<button class="k all" data-id="all-work">{ic("folder")}<span><b>All work in pi-android</b><small>4 being worked on, 7 changes, 14 ready</small></span>{ic("right")}</button>'
    f=card('files','folder','Files changed',2,'<button class="li"><span class="el">session-storage.ts</span><span class="c">+18 −4</span></button><button class="li"><span class="el">tasks.md</span><span class="c">+2 −2</span></button>')
    return sheet(c+al+f if d=='a' else al+c+f)
css=''.join((ROOT/f).read_text() for f in('base.css','pill.css','work.css'))
for d in 'ab':
    (ROOT/d/'theme.css').write_text(css)
    for n,h in dict(sessions=sessions(d),project=project(d),inchat=inchat(d),dark=sessions(d,True)).items(): (ROOT/d/f'{n}.html').write_text(h)
