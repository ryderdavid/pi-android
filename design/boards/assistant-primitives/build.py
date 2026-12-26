import pathlib
here=pathlib.Path(__file__).parent
P={'check':'<path d="M20 6 9 17l-5-5"/>','x':'<path d="M18 6 6 18M6 6l12 12"/>','back':'<path d="m12 19-7-7 7-7M19 12H5"/>','menu':'<path d="M4 6h16M4 12h16M4 18h10"/>','more':'<circle cx="12" cy="5" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="12" cy="19" r="1"/>','up':'<path d="m5 12 7-7 7 7M12 19V5"/>',
'app':'<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M3 9h18M7 6.5h.01"/>','mail':'<rect x="3" y="5" width="18" height="14" rx="2"/><path d="m3 7 9 6 9-6"/>','send':'<path d="m22 2-7 20-4-9-9-4ZM22 2 11 13"/>','clock':'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>','bulb':'<path d="M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.500c.8.8 1 1.500 1 2.500h6c0-1 .2-1.700 1-2.500A6 6 0 0 0 12 3Z"/>','read':'<path d="M4 5h7a2 2 0 0 1 2 2v12a2 2 0 0 0-2-2H4ZM20 5h-5a2 2 0 0 0-2 2v12a2 2 0 0 1 2-2h5Z"/>','list':'<path d="M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01"/>','pin':'<path d="M12 17v5M9 3h6l-1 7 3 3v2H7v-2l3-3Z"/>','file':'<path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8ZM14 3v5h5"/>','find':'<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>','minus':'<path d="M5 12h14"/>','plus':'<path d="M12 5v14M5 12h14"/>','tag':'<path d="M12 3H4v8l9 9 8-8ZM8 7.500h.01"/>','image':'<rect x="3" y="4" width="18" height="16" rx="2"/><path d="m4 17 5-5 4 4 3-3 4 4"/><circle cx="15" cy="9" r="1"/>','play':'<path d="M7 4v16l13-8Z" fill="currentColor"/>','wave':'<path d="M4 10v4M8 6v12M12 9v6M16 4v16M20 10v4"/>','out':'<path d="M7 17 17 7M8 7h9v9"/>','pen':'<path d="M4 20h4L19 9l-4-4L4 16Z"/>','undo':'<path d="M4 9h10a6 6 0 0 1 0 12h-3M4 9l5-5M4 9l5 5"/>','dot':'<circle cx="12" cy="12" r="9"/><path d="M12 8v5M12 16h.01"/>','key':'<rect x="3" y="4" width="18" height="16" rx="2"/><path d="m7 9 3 3-3 3M13 15h4"/>','red':'<path d="M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10Z"/>'}
i=lambda n:f'<svg viewBox="0 0 24 24" aria-hidden="true">{P[n]}</svg>'
def chat(title,sub,body,dark=False,js='',comp='Message pi…'):
    return f'''<main class="scr{' dark' if dark else ''}" data-id="screen"><header class="top"><div class="cap t" data-id="title">{i('menu')}<span><b>{title}</b><small>{sub}</small></span></div><div class="cap" aria-label="More">{i('more')}</div></header><div class="feed" data-id="chat">{body}</div><div class="cmp" data-id="composer">{comp}<i>{i('up')}</i></div></main>{js}'''
def page(title,body,right='more',dark=False,sub='',js='',cls=''):
    return f'''<main class="scr{' dark' if dark else ''} {cls}" data-id="screen"><header class="bar2"><button class="ib" aria-label="Back">{i('back')}</button><span class="pt"><b>{title}</b>{f"<small>{sub}</small>" if sub else ""}</span><button class="ib" aria-label="{'Search' if right=='find' else 'More'}">{i(right)}</button></header><div class="pg">{body}</div></main>{js}'''
def card(id,glyph,name,body,meta='',foot=''):
    return f'<section class="k" data-id="{id}"><div class="kh">{i(glyph)}<b>{name}</b>{f"<span class=meta data-id={id}-meta>{meta}</span>" if meta else ""}</div>{body}{f"<div class=ft>{foot}</div>" if foot else ""}</section>'
me=lambda t:f'<div class="me" data-id="you">{t}</div>'
say=lambda t,id='reply':f'<p class="prose" data-id="{id}">{t}</p>'
rc=lambda t,b='':f'<div class="rc" data-id="receipt">{f"<button>{b}</button>" if b else ""}<span class="rp">{i("check")}{t}</span></div>'
go=lambda t,c='',id='main-button':f'<button class="go {c}" data-id="{id}">{t}</button>'
S={}

# 1 Space in the chat
S['space-chat']=chat('Telescope evening','Family',
 me('Can we use the telescope with Sam tonight?')+
 say('<b>Yes, from 6:15.</b> The sky stays clear, and the Moon is not up until 8:40. I made a small app for tonight. It keeps what you tick, so we can use it again next time.')+
 card('space-card','app','Stargazing with Sam','<div class="sp"><div class="vd" data-id="verdict"><b>Go</b><span>6:15 to 9:00 PM<small>Clear, stars a little shaky</small></span></div><div class="mini" data-id="next-up"><span class="lab">Next</span><b>Orion Nebula</b><small>Southeast, from 7:45</small></div></div>','2 of 5 seen',go('Open','',id='open-space')+'<p class="nt" data-id="kept">Kept on your Mac. Checked at 4:52 PM</p>')+
 '<div class="ev" data-id="your-change">'+i('check')+'<span>You marked <b>Saturn</b> and the <b>Pleiades</b> as seen</span><small>7:12 PM</small></div>')

# 2 Space opened, night
T=[('Saturn','South, halfway up','Best at 7:00. Look for the rings first, then the small moon beside them.',1,'“It has ears!”'),('The Pleiades','East, high','Lowest power. Count them without the telescope first.',1,''),('Orion Nebula','Southeast, one third up','Wait until 7:45. It is the misty spot in the sword.',0,''),('Andromeda Galaxy','West, high','Look a little beside it, and it grows.',0,''),('Winter Albireo','Southeast, low','A gold star and a blue one. Up after 9:00.',0,'')]

def target(t):
    a,w,d,on,note=t; k=a.lower().replace(' ','-')
    return f'<div class="tg{" on" if on else ""}" data-id="target-{k}"><button class="tk" role="checkbox" aria-checked="{"true" if on else "false"}" aria-label="{a} seen"><i class="ck">{i("check")}</i></button><div><b>{a}</b><span class="w1">{w}</span><p>{d}</p>{f"<q>{note}</q>" if note else ""}</div><button class="ib" aria-label="Note for {a}">{i("pen")}</button></div>'
JT="""<script>document.querySelectorAll('.tk').forEach(b=>b.onclick=()=>{const v=b.parentNode.classList.toggle('on');b.setAttribute('aria-checked',v);const n=document.querySelectorAll('.tg.on').length;document.querySelectorAll('.cnt').forEach(c=>c.textContent=n+' of 5 seen');const s=document.querySelector('.svd');if(s)s.textContent='Saved just now'})</script>"""
sky=f'<div class="big" data-id="verdict"><b>Go</b><span>6:15 to 9:00 PM</span></div><p class="why" data-id="why">Clear all evening. The stars are a little shaky, so stay at low power. After 8:40 the Moon washes out the faint ones.</p><div class="tl" data-id="evening" role="img" aria-label="Sunset 5:27, dark from 6:15, Moon rises 8:40, bedtime 9:00"><i style="left:0;width:17%"></i><i class="ok" style="left:17%;width:51%"></i><i class="mo" style="left:68%;width:32%"></i></div><div class="tx"><span>5:27 sunset</span><span style="left:17%">6:15 dark</span><span style="left:68%">8:40 Moon</span></div>'
space_body=sky+f'<div class="hd"><b>What to look at</b><span class="meta cnt">2 of 5 seen</span></div>'+''.join(map(target,T))+f'<p class="nt pad"><span class="svd">Saved at 7:12 PM</span>. Weather checked at 4:52 PM</p>'
S['space']=page('Stargazing with Sam',space_body,'red',dark=True,js=JT)

# 3 Unfolded: the chat keeps its place, the space beside it
S['space-wide']=f"""<main class="scr wide" data-id="screen"><section class="pane chatp"><header class="top"><div class="cap t" data-id="title">{i('menu')}<span><b>Telescope evening</b><small>Family</small></span></div></header><div class="feed" data-id="chat">{me('Add a double star, and note that Sam said Saturn has ears')}{say('<b>Both are in the app.</b> I took Winter Albireo, because the real Albireo sets too early in December. It comes up after nine, so keep it for last.')}<div class="ev" data-id="agent-change">{i('pen')}<span>Pi added <b>Winter Albireo</b> and a note on <b>Saturn</b></span><small>7:20 PM</small></div>{me('What have we seen so far?')}{say('Two of five: Saturn and the Pleiades, both ticked by you at 7:12.','reply-2')}</div><div class="cmp" data-id="composer">Message pi…<i>{i('up')}</i></div></section><section class="pane spp" data-id="space-pane"><header class="bar2"><span class="pt l"><b>Stargazing with Sam</b><small>Kept on your Mac</small></span><button class="ib" aria-label="More">{i('more')}</button><button class="ib" aria-label="Close">{i('x')}</button></header><div class="pg">{space_body}</div></section></main>{JT}"""

# 4 Library
def lib(g,t,m,pin=False,k=''): return f'<div class="lr" data-id="lib-{k}"><i class="gl">{i(g)}</i><span><b>{t}</b><small>{m}</small></span>{f"<i class=pinned>{i(chr(112)+chr(105)+chr(110))}</i>" if pin else ""}<button class="ib" aria-label="More for {t}">{i("more")}</button></div>'
S['library']=page('Library','<div class="seg w" data-id="kinds"><b>In use</b><span>Archived</span></div><p class="gt">Today</p><div class="grp">'+lib('app','Stargazing with Sam','You changed it 7:12 PM',False,'stars')+lib('list','Weekly shopping','Pi changed it this morning',False,'shop')+'</div><p class="gt">Earlier</p><div class="grp">'+lib('app','Spring break in the canyon, with every stop, ticket and rainy-day plan','You changed it Thursday',False,'trip')+lib('tag','Subscriptions to keep or cancel','Nothing changed since Dec 2',False,'subs')+lib('app','Library books and when they are due','Pi changed it Monday',False,'books')+'</div><p class="nt pad" data-id="where">Kept on your Mac. Pi can archive an app but never delete it.</p>','find')

# 5 Outbox
S['outbox']=chat('Leaking tap','Home',me('Tell Lee that Friday works, and ask what to clear away')+say('Here is the text. It goes only when you press the button.')+
 card('draft','mail','Email to Lee Moreno',f'<div class="fx" data-id="facts"><span>To</span><b>lee@moreno-plumbing.example</b><span>From</span><b>you@home.example</b><span>Subject</span><b>Friday, kitchen tap</b></div><div class="bd" data-id="exact-text">Hi Lee,<br><br>Friday between 8 and 10 works for us. Shall we empty the cupboard under the sink before you come? The valve is on the left, and it is stiff.<br><br>Thanks!</div>','Not sent',f'{go("Send this email",id="send")}<div class="two"><button class="tb" data-id="edit">{i("pen")}Change it</button><button class="tb" data-id="decline">Don’t send</button></div><p class="nt" data-id="promise">If the text or the address changes, I ask again.</p>'))

# 6 What became of it
def st(cls,g,t,d,x=''): return f'<div class="st {cls}" data-id="state-{cls}">{i(g)}<span><b>{t}</b><small>{d}</small></span>{x}</div>'
S['sent']=chat('Leaking tap','Home',rc('Send this email')+say('<b>One of three is sent.</b> The text waits in your messages app, and the invitation did not go out.')+
 card('tally','send','What became of it','<div class="sts">'+st('sent','check','Email to Lee','Sent 9:14 AM from you@home.example')+st('hand','out','Text to Maya','Opened in Messages. I can’t see if you sent it','<button class="tb" data-id="open-again">Open</button>')+st('not','x','Invitation for Friday, 8 AM','Not sent. The calendar did not answer','<button class="tb" data-id="retry">Try again</button>')+'</div>','1 of 3 sent')+
 '<p class="prose" data-id="reply-2">I left the invitation there and did not try another way. Friday is not in your calendar yet.</p>')

# 7 Routine
S['routine']=chat('Canyon trip','Family',me('Keep an eye on the train tickets until New Year')+
 card('routine','clock','Train tickets for March 20','<div class="fx" data-id="plan"><span>Looks</span><b>Every day at 7:30 AM</b><span>Until</span><b>Thu, Dec 31</b><span>Tells you</span><b>When the price changes or seats run low</b></div>','Next Sun 7:30',f'<div class="two"><button class="tb" data-id="pause">Pause</button><button class="tb" data-id="end">End it</button></div><p class="nt" data-id="limit">It runs while this chat is open on your Mac. It only looks, and never books.</p>')+
 f'<div class="ev q" data-id="quiet-runs">{i("clock")}<span>Looked twice, no change</span><small>Sun, Mon</small></div>'+
 f'<div class="ev hot" data-id="changed-run">{i("clock")}<span>Tuesday’s look found a change</span><small>7:30 AM</small></div>'+
 say('<b>The 10:15 train fell from $148 to $112 for three.</b> The other trains cost the same as before. The lower fare can’t be refunded.')+
 f'<div class="chips flat" data-id="next"><button class="c">Show the trains</button><button class="c">Stop looking</button></div>')

# 8 Feed
def fi(g,t,b,w,btn,k): return f'<article class="fi" data-id="item-{k}"><i class="gl">{i(g)}</i><div><b>{t}</b><p>{b}</p><small>{w}</small><div class="two l"><button class="tb p">{btn}</button><button class="tb">Save</button><button class="tb">Dismiss</button></div></div></article>'
S['feed']=page('Feed',f'<button class="brief" data-id="brief"><span><small>What it follows</small>Things to do with Sam, the night sky, and what changes for our trips. Short, no clickbait.</span>{i("pen")}</button>'+
 fi('bulb','One packing list for all three of you','I can start from last winter’s trip and leave out what Sam has outgrown. You tick, and it stays in your library.','You leave in 12 weeks','Make it','pack')+
 fi('read','The canyon rim path is closed until February','Rocks fell on the upper part. The lower loop from the visitor center is open and flat.','canyon-park.example, today','Read','path')+
 fi('bulb','Tonight’s sky as a poster for Sam’s wall','One page with the stars above your house and his name on it. I would show you the picture before you print it.','He asked about Orion twice','Make it','poster')+
 '<p class="nt pad" data-id="quiet">Nothing here ever notifies you. Items leave after a week.</p>')

# 9 Activity
def ac(t,c,l,k): return f'<div class="ac" data-id="run-{k}"><span class="meta">{t}</span><div><b>{c}</b>{"".join(l)}</div></div>'
o=lambda g,t:f'<p class="oo">{i(g)}{t}</p>'
n=lambda t:f'<p class="nn">{t}</p>'
S['activity']=page('Activity',f'<div class="seg w" data-id="days"><span>Thu</span><span>Yesterday</span><b>Today</b></div>'+
 ac('9:14','Leaking tap',[o('send','Sent an email to 1 person'),o('out','Handed a text to your messages app'),n('1 step failed')],'tap')+
 ac('8:40','Telescope evening',[n('Changed the app Stargazing with Sam'),n('4 web searches')],'sky')+
 ac('7:30','Canyon trip',[n('Looked at the train tickets, no change')],'trip')+
 ac('7:02','Observing notes on the website',[o('up','Pushed commits'),n('Changed notes.md, index.html and 3 more'),n('12 commands, 9 files read')],'site')+
 '<p class="nt pad" data-id="privacy">Only what was done, not what it said. Kept for 90 days on your Mac.</p>')

# 10 Tally list
G=[('Produce',[('Apples','each',6,.9,0),('Limes','each',12,.4,0),('Bananas','bunch',1,2.2,1)]),('Gluten free',[('Corn tortillas','pack',2,2.8,0),('Oats','bag',1,5,0)]),('Cold',[('Plain yogurt, the large tub without sugar','tub',1,5.5,0)])]
def tr(a,u,q,p,on): return f'<div class="tr{" on" if on else ""}" data-p="{p}" data-id="row-{a.split()[0].lower()}"><button class="tk" role="checkbox" aria-checked="{"true" if on else "false"}" aria-label="{a} is in the basket"><i class="ck">{i("check")}</i></button><span><b>{a}</b><small>about ${p:.2f} a {u}</small></span><div class="sx"><button aria-label="Fewer {a}">{i("minus")}</button><output>{q}</output><button aria-label="More {a}">{i("plus")}</button></div></div>'.replace('a each','each')
total=sum(q*p for _,r in G for _,_,q,p,_ in r)
JG="""<script>const R=[...document.querySelectorAll('.tr')];function up(){let t=0,n=0;R.forEach(r=>{t+=r.dataset.p*r.querySelector('output').textContent;n+=r.classList.contains('on')});document.getElementById('sum').textContent='$'+t.toFixed(2);document.querySelector('[data-id=list-meta]').textContent=n+' of '+R.length+' in the basket'}R.forEach(r=>{const o=r.querySelector('output'),[a,b]=r.querySelectorAll('.sx button');a.onclick=()=>{o.textContent=Math.max(0,o.textContent-1);up()};b.onclick=()=>{o.textContent=+o.textContent+1;up()};const k=r.querySelector('.tk');k.onclick=()=>{k.setAttribute('aria-checked',r.classList.toggle('on'));up()}})</script>"""
S['tally']=chat('Weekly shopping','Home',me('Make the list for this week')+say('Six things, with your usual amounts.')+
 card('list','list','Shopping this week','<div class="trs">'+''.join(f'<div class="gh">{g}</div>'+''.join(tr(*r) for r in rows) for g,rows in G)+'</div>','1 of 6 in the basket',f'<div class="sum" data-id="total"><span>Together, about<small>Estimated, not shop prices</small></span><b id="sum">${total:.2f}</b></div><p class="nt" data-id="saves">Saved as you tap. Nothing is ordered.</p>'),js=JG)

# 11 Picks
def pk(t,a,b,p,pn,on,k,tag=''): return f'<button class="pk{" on" if on else ""}" role="radio" aria-checked="{"true" if on else "false"}" data-id="pick-{k}"><i class="ra"></i><span><b>{t}</b><small>{a}</small><small class="{"wa" if tag else ""}">{b}</small></span><span class="pr"><b>{p}</b><small>{pn}</small></span></button>'
JP="""<script>const K=[...document.querySelectorAll('.pk')];K.forEach(k=>k.onclick=()=>K.forEach(x=>{x.classList.toggle('on',x==k);x.setAttribute('aria-checked',x==k)}))</script>"""
S['picks']=chat('Canyon trip','Family',say('<b>Take the 10:15.</b> It costs $36 more than the night train, but nobody has to wake Sam at one in the morning.')+
 card('picks','tag','Trains to the canyon','<div class="pks" role="radiogroup" aria-label="Trains">'+pk('10:15 AM to 1:07 PM','2 h 52 min, no change','Can’t be refunded','$148','for three',True,'day','x')+pk('10:40 PM to 1:25 AM','2 h 45 min, no change','Refund until Mar 18','$112','for three',False,'night')+pk('3:20 PM to 10:04 PM','6 h 44 min, change in Juniper Flat','44 minutes to change, with luggage','$96','for three',False,'slow','x')+'</div>','Sat, Mar 20',go('Check the total for the 10:15',id='check')+'<p class="nt" data-id="fresh">Prices from 9:20 AM. This books nothing.</p>'),js=JP)

# 12 Media
art=['<svg viewBox="0 0 160 120" class="art" aria-hidden="true"><rect width="160" height="120" fill="#E9B872"/><circle cx="104" cy="50" r="26" fill="#B4552D"/><ellipse cx="104" cy="50" rx="46" ry="9" fill="none" stroke="#FCEBCB" stroke-width="5" transform="rotate(-18 104 50)"/><path d="M0 120V96q40-18 84-6t76-8v38Z" fill="#3C2A3E"/><path d="m38 92 18-24 7 5-16 23Z" fill="#1E1626"/></svg>',
'<svg viewBox="0 0 160 120" class="art" aria-hidden="true"><rect width="160" height="120" fill="#1F4E5F"/><circle cx="56" cy="58" r="30" fill="#F4D58D"/><circle cx="47" cy="44" r="3.500" fill="#1F4E5F"/><circle cx="65" cy="44" r="3.500" fill="#1F4E5F"/><path d="M48 52q8 7 16 0" stroke="#1F4E5F" stroke-width="3" fill="none"/><ellipse cx="56" cy="70" rx="50" ry="9" fill="none" stroke="#F08A5D" stroke-width="5" transform="rotate(8 56 70)"/><path d="M128 22v12M122 28h12M138 82v10M133 87h10" stroke="#F4D58D" stroke-width="3"/></svg>',
'<svg viewBox="0 0 160 120" class="art" aria-hidden="true"><rect width="160" height="120" fill="#F1EBDD"/><circle cx="80" cy="54" r="22" fill="none" stroke="#23343A" stroke-width="3"/><ellipse cx="80" cy="54" rx="44" ry="7" fill="none" stroke="#23343A" stroke-width="3"/><path d="M56 98h48" stroke="#B4552D" stroke-width="4"/></svg>',
'<svg viewBox="0 0 160 120" class="art" aria-hidden="true"><rect width="160" height="120" fill="#2B2350"/><path d="M0 88q50-26 90-10t70-14v56H0Z" fill="#7A3B4E"/><path d="M0 104q60-14 160-4v20H0Z" fill="#1A1433"/><path d="M118 104V66m0 18h-10v-9m10 15h11V74" stroke="#1A1433" stroke-width="7" stroke-linecap="round" fill="none"/><g fill="#F4E9CD"><circle cx="24" cy="20" r="1.800"/><circle cx="58" cy="34" r="1.300"/><circle cx="96" cy="16" r="2"/><circle cx="138" cy="30" r="1.500"/><circle cx="76" cy="52" r="1.200"/></g></svg>']
names=['Desert','Friendly','Plain','Night']
JM="""<script>const M=[...document.querySelectorAll('.pi')],g=document.querySelector('[data-id=use]');M.forEach(k=>k.onclick=()=>{M.forEach(x=>{x.classList.toggle('on',x==k);x.setAttribute('aria-checked',x==k)});g.textContent='Use '+k.dataset.n})</script>"""
S['media']=chat('Sam’s star party','Family',say('Four directions for the invitation. Pick one, and I’ll add the date and the address.')+
 card('pictures','image','Invitation picture','<div class="pis" role="radiogroup" aria-label="Pictures">'+''.join(f'<button class="pi{" on" if k==3 else ""}" role="radio" aria-checked="{"true" if k==3 else "false"}" data-n="{names[k]}" data-id="picture-{k+1}">{art[k]}<span><i class="ra"></i>{names[k]}</span></button>' for k in range(4))+'</div>','4 made',go('Use Night',id='use'))+
 say('And a greeting to play for the children when it is dark:','reply-2')+
 f'<section class="k vn" data-id="voice-note"><button class="pl" aria-label="Play">{i("play")}</button><div><b>Welcome to Saturn</b><div class="wv" aria-hidden="true">{"".join(f"<i style=height:{h}px></i>" for h in [6,12,20,14,24,18,10,16,26,20,12,8,18,24,14,10,20,26,16,8,14,22,18,10,6,12,18,10,6])}</div></div><span class="meta">0:20</span></section>',js=JM)

css=(here.parent/'release-sign-off'/'base.css').read_text().split('/* sessions list */')[0]
css=css.replace('--rowgap:6px','--rowgap:6px;--rad:16px').replace('.k{flex:none;background:var(--card);border-radius:16px','.k{flex:none;background:var(--card);border-radius:var(--rad)')
css='/* Colours, chrome and card values from design/boards/release-sign-off/base.css. */\n'+css+(here/'more.css').read_text()
(here/'a'/'theme.css').write_text(css)
for name,html in S.items(): (here/'a'/f'{name}.html').write_text(html)
print(len(S),'screens')
