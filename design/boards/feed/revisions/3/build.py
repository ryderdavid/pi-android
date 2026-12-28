"""Writes every screen of this board. Run it, then render."""
import pathlib
R=pathlib.Path(__file__).parent
I=dict(menu='<path d="M4 7h16M4 12h12M4 17h8"/>',tune='<path d="M4 6h10M18 6h2M4 12h2M10 12h10M4 18h8M16 18h4"/><circle cx="16" cy="6" r="2"/><circle cx="8" cy="12" r="2"/><circle cx="14" cy="18" r="2"/>',
 bulb='<path d="M15 14c.2-1 .7-1.7 1.5-2.5A5 5 0 0 0 18 8 6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5M9 18h6M10 22h4"/>',check='<path d="M20 6 9 17l-5-5"/>',list='<path d="m3 17 2 2 4-4M3 7l2 2 4-4M13 6h8M13 12h8M13 18h8"/>',
 news='<path d="M4 22h16a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v16a2 2 0 0 1-2 2Zm0 0a2 2 0 0 1-2-2v-9c0-1.1.9-2 2-2h2M18 14h-8M15 18h-5M10 6h8v4h-8V6Z"/>',mark='<path d="m19 21-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z"/>',x='<path d="M18 6 6 18M6 6l12 12"/>',back='<path d="m12 19-7-7 7-7M19 12H5"/>',
 chat='<path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/>',grid='<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/>',plus='<path d="M5 12h14M12 5v14"/>',out='<path d="M7 7h10v10M7 17 17 7"/>')
ic=lambda n:f'<svg viewBox="0 0 24 24" aria-hidden="true">{I[n]}</svg>'
CAP='<img src="../assets/captain-idle.png" alt="">'
def btn(c,id,t): return f'<button class="{c}" data-id="{id}">{t}</button>'
def icon(id,n,l,c=''): return f'<button class="ic {c}" data-id="{id}" aria-label="{l}">{ic(n)}</button>'
def it(id,kind,src,title,text,why='',acts='',at='',pic='',thumb='',cls=''):
    head=f'<div class="from">{ic(kind)}{src}{f"<i>{at}</i>" if at else ""}</div>'
    main=f'<h3>{title}</h3><p>{text}</p>'
    if thumb: main=f'<div class="row"><div>{main}</div><span class="th" style="background-image:url(../assets/{thumb})"></span></div>'
    p=f'<div class="ph" data-id="{id}-picture" style="background-image:url(../assets/{pic})"><small>Photo: Asim Patel, CC BY-SA</small></div>' if pic else ''
    return f'{p}<article class="it {cls}" data-id="{id}" data-label="{title}">{head}{main}{f"<p class=why>{why}</p>" if why else ""}{acts}</article>'
A=lambda *x:'<div class="acts">'+''.join(x)+'</div>'
read=lambda id,saved=False:A(btn('no',id+'-discuss','Discuss'),icon(id+'-save','mark','Saved' if saved else 'Save','push on' if saved else 'push'),icon(id+'-dismiss','x','Not for me'))
doing=lambda t,b:f'<div class="doing" data-id="working"><span class="spin"></span>{t}{btn("no","open-chat",b)}</div>'
done=lambda t:f'<div class="doing ok" data-id="done">{ic("check")}{t}</div>'
def slim(id,title,state): return f'<article class="it slim" data-id="{id}" data-label="{title}"><h3>{title}</h3>{state}</article>'
SC=lambda:slim('telescope','Telescope: 15% less light since August',doing("Barnacles is plotting it","Open chat"))
LO=lambda:slim('location','Barnacles reading your city',done("Set up. He no longer asks."))
def scope(at='',acts=None): return it('telescope','bulb','Idea',"Your telescope has passed about 15% less light since August",'Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.','Found while comparing your images.',acts or A(btn('go','plot','Plot it'),btn('no','telescope-later','Not now')),at)
def build(at='',): return it('release','list','Your release','Spaces and live cards still wait for your check','Build 104 went out yesterday. You haven’t confirmed yet that they work on your phone.','',A(btn('go','checklist','Open the checklist'),btn('no','release-later','Not now')),at)
def loc(at='',acts=None): return it('location','bulb','Idea','Barnacles could read your city without asking','He asks every time, even for the time zone. Your exact position would still need your yes.','It came up while he made your week.',acts or A(btn('go','allow','Set it up'),btn('no','location-later','Not now')),at)
def met(at='',pic='meteors.jpg',cls=''): return it('meteors','news','timeanddate.com','Quadrantid meteors peak Sunday evening','The peak is at 8:25 PM Phoenix time on January 3, one of the strongest showers of the year. Best under a dark sky.','You follow the night sky.',read('meteors',True),at,pic,cls=cls)
def comp(at=''): return it('compose','news','jetc.dev','Compose gets blur and backdrop tools','The last alpha of the year adds them, along with 2D particles.','You draw glass controls in Pi Android.',read('compose'),at)
def pi(at=''): return it('pi','news','github.com/earendil-works','Pi 1.12 can declare image and decision models','They now go in models.json, for any provider.','Pi Android is built on Pi.',read('pi'),at)
def fold(at=''): return it('fold','news','sammobile.com','December update for the Fold8 is rolling out','Security fixes, first in South Korea.','It is your phone.',read('fold'),at,thumb='fold8.jpg')
card=lambda *x:'<section class="card">'+''.join(x)+'</section>'
def top(sub,left='menu',title='Feed'):
    return f'<header class="top"><button class="rnd glass" data-id="{"sessions" if left=="menu" else "back"}" aria-label="{"Sessions" if left=="menu" else "Back"}">{ic(left)}</button><div class="ttl"><b>{title}</b><small>{sub}</small></div>'+(f'<button class="rnd glass" data-id="tune" aria-label="What it follows">{ic("tune")}</button>' if left=='menu' else '')+'</header>'
def chips(on=0): return '<div class="chips" data-id="filters">'+''.join(f'<button class="chip{" on" if i==on else ""}">{t}</button>' for i,t in enumerate(['All','For you','News','Saved']))+'</div>'
END=f'<div class="end" data-id="end">{CAP}<div><b>That’s everything for today</b>The next one comes tomorrow at 7:00.</div></div>'
def tabs(d):
    t=[('chat','Chats',''),('news','Feed','on'),('cap','Barnacles','')]+([('grid','Spaces','')] if d=='b' else [])
    return '<nav class="tabs" data-id="tabs">'+''.join(f'<button class="tab {c}" data-id="tab-{l.lower()}"><span>{CAP if n=="cap" else ic(n)}{"<em class=badge style=font-style:normal>1</em>" if l=="Feed" else ""}</span>{l}</button>' for n,l,c in t)+'</nav>'
fo=lambda id,t,s,on=True:f'<div class="fo" data-id="{id}"><div><b>{t}</b><small>{s}</small></div><span class="sw{" on" if on else ""}" role="switch" aria-checked="{str(on).lower()}" aria-label="{t}"></span></div>'
FOL=card(fo('f-sky','Night sky and astrophotography','From your image folders and ideas'),fo('f-android','Android and Compose','From your work on Pi Android'),fo('f-pi','Pi and AI models','From your work on Pi Android'),fo('f-phone','Galaxy Z Fold8','It is your phone'),fo('f-phx','Weekends around Phoenix','A guess. Off until you say yes',False))
READS=card(fo('r-chats','Chats and projects','What you work on'),fo('r-notes','Notes','What you told your assistants'),fo('r-cal','Calendar','So that news fits your week'),fo('r-mail','Mail','The inbox check already covers what is urgent',False))
def follows(d): return top('It picks by this list and your words','back','What it follows')+f'<div class="body"><section class="card say" data-id="brief"><p>What I’m interested in or working on. Clear and direct, quick to skim, no clickbait.</p>{A(btn("no","edit-words","Edit the words"))}</section><h2>Interests</h2>{FOL}<h2>What it may read</h2>{READS}<h2>When</h2>'+card(fo('w','Every morning at 7:00' if d=='a' else 'Through the day, 7:00 to 21:30','Up to three to act on and four to read' if d=='a' else 'At most twelve new ones a day'),fo('n','Notify me','Urgent things still come from Barnacles in his chat',False))+'</div>'
def first(d): return top('Nothing here yet')+f'<div class="body"><div><p class="big">Is this what you want to hear about?</p><p class="lead">I took it from your projects and notes. Turn off what doesn’t fit.</p></div>{FOL}<button class="wide" data-id="fill">Fill it now</button><p class="why" style="text-align:center;margin:0">It fills in the background. You can leave.</p></div>'
S=[('Feed of ideas and news','pi-android','now'),('Following a chat in another copy','pi-android','1h'),('Observing forecast widget','pi-launcher','6h'),('Move Mac Studio storage to external drives','mac-studio-infrastructure','19h'),('Tide app boards','pi-studio-extensions','1d'),('Enable editorial visuals','thought-catalog','1d'),('Release builds on the Mac','pi-android','2d'),('Check the nightly backup','mac-studio-infrastructure','4d')]
def entry(d):
    seg='<div class="seg" data-id="places"><span class="on">Sessions</span><span>Feed<u class="dot"></u></span><span>Tree</span></div>' if d=='b' else '<div class="seg" data-id="places"><span class="on">Sessions</span><span>Tree</span></div>'
    key=f'<button class="key glass" data-id="feed-key" data-label="Feed">{ic("news")}Feed<em class="badge" style="font-style:normal;right:10px;top:-5px">3</em></button>' if d=='a' else ''
    return f'<header class="top"><button class="rnd" aria-label="Back">{ic("back")}</button>{seg}<span style="flex:1"></span><button class="rnd" data-id="new" aria-label="New session" style="color:var(--accent)">{ic("plus")}</button></header><div class="body">'+card(*[f'<div class="ses"><div><b>{a}</b><small>{c}</small></div><small>{b}</small></div>' for a,b,c in S])+f'</div><div class="low"><button class="pill glass" data-id="agent">{CAP}<b>Cpt. Barnacles</b><small>Your week is on the calendar card.</small></button>{key}</div>'
for d in 'ab':
    if d=='a':
        home=top('Monday, December 28')+f'<div class="body"><h2>Waiting for you<small>3</small></h2>{card(scope(),build(),loc())}<h2>Worth reading<small>4</small></h2>{card(met(),comp(),pi(),fold())}{END}</div>'
        later=top('Monday, December 28')+f'<div class="body"><h2>Waiting for you<small>1</small></h2>{card(build(),SC(),LO())}<h2>Worth reading<small>3</small></h2>{card(met())}</div>'+f'<div class="snack" data-id="undo">Less about the Fold8{btn("no","undo-button","Undo")}</div>'+tabs(d)
        open_=top('Monday, December 28')+f'<div class="two"><section><h2>Waiting for you<small>3</small></h2>{card(scope(),build(),loc())}</section><section><h2>Worth reading<small>4</small></h2>{card(met(),comp(),pi(),fold())}</section></div>'
    else:
        home=top('Updated 5 minutes ago')+chips()+f'<div class="body">{card(comp("5 min"))}{card(scope("42 min"))}{card(met("2 h"))}{card(build("3 h"))}{card(pi("5 h"))}{card(loc("yesterday"))}{card(fold("yesterday"))}</div>'
        later=top('Updated just now')+chips(1)+f'<div class="body">{card(build("4 h"))}{card(SC())}{card(LO())}</div>'+tabs(d)
        full=f'<article class="it" data-id="opened" style="padding:18px 20px 10px"><div class="from">{ic("news")}timeanddate.com<i>2 h</i></div><h3 class="big">Quadrantid meteors peak Sunday evening</h3><p style="margin-top:8px">The peak is at 8:25 PM Phoenix time on January 3, one of the strongest showers of the year. Best under a dark sky.</p><p class="why">You follow the night sky.</p>{A(btn("go","opened-discuss","Discuss with Barnacles"),btn("no","opened-source","Read the source"),icon("opened-save","mark","Saved","push on"))}</article>'
        open_=top('Updated 5 minutes ago')+chips()+f'<div class="two" style="grid-template-columns:5fr 6fr"><section>{card(met("2 h",pic="",cls="sel"))}{card(comp("5 min"))}{card(scope("42 min"))}{card(build("3 h"))}</section>{card("<div class=ph style=height:260px;background-image:url(../assets/meteors.jpg)><small>Photo: Asim Patel, CC BY-SA</small></div>",full)}</div>'
    (R/d/'theme.css').write_text('/* Written by build.py from base.css. Colours: the app\'s Solarized canvases. */\n'+(R/'base.css').read_text())
    for n,h,c in [('home',home,''),('later',later,'dark fix'),('follows',follows(d),''),('first',first(d),''),('entry',entry(d),'fix'),('open',open_,'fix')]:
        (R/d/f'{n}.html').write_text(f'<main class="scr {c}" data-id="screen">{h}</main>\n')
