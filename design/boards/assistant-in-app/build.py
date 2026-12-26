import pathlib,re
here=pathlib.Path(__file__).parent; G=here.parent/'goal-card'/'a'; A=here.parent/'assistant-primitives'
met=(G/'met.html').read_text()
CMP=re.search(r'<div class="cmp".*?<div class="nav"></div>',met,re.S).group(0)
TOP=re.search(r'<header class="top".*?</header>',met,re.S).group(0)
ns={'__file__':str(A/'build.py')}; src=(A/'build.py').read_text().split('S={}')[0]; exec(src,ns); i=ns['i']; P=ns['P']
P.update({'copy':'<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"/>','msg':'<path d="M21 12a8 8 0 0 1-8 8H4l2-3a8 8 0 1 1 15-5Z"/>','cal':'<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/>','down':'<path d="m6 9 6 6 6-6"/>','upc':'<path d="m6 15 6-6 6 6"/>'})
def chat(title,sub,body,mode='light'):
    top=re.sub(r'<b>.*?</b><small>.*?</small>',f'<b>{title}</b><small>{sub}</small>',TOP,count=1)
    return f'<main class="scr {mode}" data-id="screen">{top}<div class="feed" data-id="chat">{body}</div>{CMP}</main>'
me=lambda t:f'<div class="me" data-id="you">{t}</div>'
say=lambda t,id='reply':f'<p data-id="{id}">{t}</p>'
def card(id,g,name,body,meta='',foot=''): return f'<section class="k" data-id="{id}"><div class="kh">{i(g)}<b>{name}</b>{f"<span class=meta data-id={id}-state>{meta}</span>" if meta else ""}</div>{body}<div class="x-ft">{foot}</div></section>'
go=lambda t,id:f'<button class="x-go" data-id="{id}">{t}</button>'
tb=lambda t,id,g='':f'<button class="x-tb" data-id="{id}">{i(g) if g else ""}{t}</button>'
nt=lambda t,id='note':f'<p class="x-nt" data-id="{id}">{t}</p>'
fx=lambda *r:'<div class="x-fx" data-id="facts">'+''.join(f'<span>{a}</span><b>{b}</b>' for a,b in r)+'</div>'
S={}
S['space']=chat('Telescope evening','Family / Computer',me('Can we use the telescope with Sam tonight?')+say('<b>Yes, from 6:15.</b> The sky stays clear, and the Moon is not up until 8:40. I made a small app for tonight that keeps what you tick.')+
 f'<section class="k" data-id="space-card"><div class="kh">{i("app")}<b>Stargazing with Sam</b></div><p class="x-sm" data-id="summary">Five things to look at, with the best time and direction for each.</p><div class="x-row"><span class="x-nt" data-id="kept">Kept on your Mac</span><button class="x-go x-sm2" data-id="open">Open</button></div></section>')
T=[('Saturn','South, halfway up','Best at 7:00. Look for the rings first.'),('The Pleiades','East, high','Lowest power. Count them without the telescope first.'),('Orion Nebula','Southeast, one third up','Wait until 7:45. It is the misty spot in the sword.'),('Andromeda Galaxy','West, high','Look a little beside it, and it grows.'),('Winter Albireo','Southeast, low','A gold star and a blue one. Up after 9:00.')]
def sheet(on,foot,mode,cls='',js=''):
    rows=''.join(f'<button class="x-tg{" x-on" if k in on else ""}" role="checkbox" aria-checked="{"true" if k in on else "false"}" data-id="target-{k+1}"><i class="x-ck">{i("check")}</i><span><b>{a}</b><em>{w}</em><small>{d}</small></span></button>' for k,(a,w,d) in enumerate(T))
    return f'<main class="scr {mode}" data-id="screen"><div class="scrim"></div><section class="x-sheet" data-id="sheet"><div class="sh1">{i("app")}<b>Stargazing with Sam</b>{tb("Close","close")}</div><div class="pgx" data-id="page"><div class="x-big"><b>Go</b><span>6:15 to 9:00 PM</span></div><p class="x-why">Clear all evening. The stars are a little shaky, so stay at low power.</p>{rows}</div><p class="x-foot {cls}" data-id="save-state">{foot}</p></section></main>{js}'
JS="""<script>const f=document.querySelector('.x-foot span');document.querySelectorAll('.x-tg').forEach(b=>b.onclick=()=>{b.setAttribute('aria-checked',b.classList.toggle('x-on'));f.textContent='Saving';setTimeout(()=>f.textContent='Saved on your Mac just now',500)})</script>"""
S['space-open']=sheet({0,1},f'{i("check")}<span>Saved on your Mac at 7:12 PM</span>','light','ok',JS)
S['space-off']=sheet({0,1,2},f'{i("dot")}<span><b>Two changes wait.</b> No connection to your Mac. They are saved when it is back.</span>','dark','wa')
S['text']=chat('Leaking tap','Home / Computer',me('Text Maya that the plumber comes Friday, and ask if she can let him in')+say('Here it is. Messages opens with this filled in, and you send it there.')+
 card('text-card','msg','Text to Maya',fx(('To','+1 555 010 2030'))+'<div class="x-bd" data-id="exact-text">Hi Maya, the plumber comes on Friday between 8 and 10. Could you let him in? The valve is under the sink, on the left.</div>','Not sent',go('Open in Messages','open-messages')+f'<div class="x-two">{tb("Don’t send","drop")}</div>'))
S['text-back']=chat('Leaking tap','Home / Computer',say('Here it is. Messages opens with this filled in, and you send it there.')+
 card('text-card','msg','Text to Maya',fx(('To','+1 555 010 2030'))+'<div class="x-bd" data-id="exact-text">Hi Maya, the plumber comes on Friday between 8 and 10. Could you let him in? The valve is under the sink, on the left.</div>','Opened 9:14 AM','<p class="x-ask" data-id="question">Did you send it? I can’t see that from here.</p>'+go('I sent it','i-sent-it')+f'<div class="x-two">{tb("Open again","open-again")}{tb("Not sending it","drop")}</div>'))
inv=[('Event','Plumber, kitchen tap'),('When','Fri, Jan 8, 8:00 to 10:00 AM'),('Place','Home'),('Guests','maya@home.example')]
S['invite']=chat('Leaking tap','Home / Computer',me('Put it in the calendar and invite Maya')+say('Your calendar opens with this filled in.')+card('invite-card','cal','Invitation: Plumber, kitchen tap',fx(*inv[1:]),'Not saved',go('Open in Calendar','open-calendar')+f'<div class="x-two">{tb("Don’t add it","drop")}</div>'+nt('Save it there to invite Maya. Check that she is listed as a guest first.')))
S['no-app']=chat('Leaking tap','Home / Computer',say('Your calendar opens with this filled in.')+card('invite-card','cal','Invitation: Plumber, kitchen tap',fx(*inv[1:]),'Not saved',f'<p class="x-ask wa" data-id="problem">{i("dot")}<span><b>No calendar app on this phone.</b> Install one and try again, or copy the details.</span></p>'+go('Copy the details','copy')+f'<div class="x-two">{tb("Try again","retry")}{tb("Don’t add it","drop")}</div>'))
def look(t,open_=False,txt='',id='look',name='Train tickets'):
    return f'<div class="lk{" op" if open_ else ""}" data-id="{id}"><button aria-expanded="{"true" if open_ else "false"}">{i("clock")}<b>{name}</b><small>{t}</small>{i("upc" if open_ else "down")}</button>{f"<p>{txt}</p>" if open_ else ""}</div>'
ASK='Look up the trains to the canyon on March 20 for three. Tell me when a price changes or seats run low. Every day at 7:30 AM until December 31.'
CH='<b>The 10:15 train fell from $148 to $112 for three.</b> The other trains cost the same as before. The lower fare can’t be refunded.'
S['looks']=chat('Canyon trip','Family / Computer',look('Sun 7:30 AM',id='look-1')+say('No change.','quiet-1')+look('Mon 7:30 AM',True,ASK,'look-2')+say('No change.','quiet-2')+look('Today 7:30 AM',id='look-3')+say(CH,'changed'))
S['looks-folded']=chat('Canyon trip','Family / Computer',look('Sun to Mon',id='quiet-looks',name='Train tickets: 2 looks, no change')+look('Today 7:30 AM',id='look-3')+say(CH,'changed'))
css=(G/'theme.css').read_text()+(here/'more.css').read_text()
(here/'a'/'theme.css').write_text(css)
for n,h in S.items(): (here/'a'/f'{n}.html').write_text(h)
print(len(S))
