import pathlib,re
here=pathlib.Path(__file__).parent; G=here.parent/'goal-card'/'a'; A=here.parent/'assistant-primitives'
met=(G/'met.html').read_text()
CMP=re.search(r'<div class="cmp".*?<div class="nav"></div>',met,re.S).group(0)
TOP=re.search(r'<header class="top".*?</header>',met,re.S).group(0)
ns={'__file__':str(A/'build.py')}; src=(A/'build.py').read_text().split('S={}')[0]; exec(src,ns); i=ns['i']; P=ns['P']
P.update({'copy':'<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"/>'})
def chat(title,sub,body,mode='light'):
    top=re.sub(r'<b>.*?</b><small>.*?</small>',f'<b>{title}</b><small>{sub}</small>',TOP,count=1)
    return f'<main class="scr {mode}" data-id="screen">{top}<div class="feed" data-id="chat">{body}</div>{CMP}</main>'
me=lambda t:f'<div class="me" data-id="you">{t}</div>'
say=lambda t,id='reply':f'<p data-id="{id}">{t}</p>'
go=lambda t,id:f'<button class="x-go" data-id="{id}">{t}</button>'
tb=lambda t,id:f'<button class="x-tb" data-id="{id}">{t}</button>'
nt=lambda t,id='note':f'<p class="x-nt" data-id="{id}">{t}</p>'
S={}
pic=lambda n,alt,c='',id='':f'<img class="{c}" src="../assets/{n}.jpg" alt="{alt}"{f" data-id={id}" if id else ""}>'
# 1. a space in the chat
S['space']=chat('Telescope evening','Family / Computer',me('Can we use the telescope with Sam tonight?')+say('<b>Yes. Start with Saturn at 6:00.</b> No cloud is forecast, and the Moon stays away until 8:50.')+
 f'<section class="k cov" data-id="space-card"><div class="hero">{pic("saturn","Saturn and its ring","","cover")}<div><small>First, at 6:00</small><b>Saturn</b><small>South, nearly six fists up</small></div></div><div class="next" data-id="then">{pic("albireo","")}{pic("pleiades","")}{pic("orion","")}{pic("moon","")}<span>Then four more</span></div><div class="x-row"><span><b class="nm">Stargazing with Sam</b><span class="x-nt" data-id="kept">Keeps what you tick, on your Mac</span></span><button class="x-go x-sm2" data-id="open">Open</button></div></section>')
data,made=(here/'made.html').read_text().split('@@')
def sheet(name,inner,foot,mode,cls='',js='',bg=''):
    return f'<main class="scr {mode}" data-id="screen"><div class="scrim"></div><section class="x-sheet" data-id="sheet"><div class="sh1">{i("app")}<b>{name}</b>{tb("Close","close")}</div>{inner}<p class="x-foot {cls}" data-id="save-state">{foot}</p></section></main>{js}'
SAVE="""<script>pi.space.save=()=>{const f=document.querySelector('.x-foot span');if(!f||f.dataset.off)return;f.textContent='Saving';setTimeout(()=>f.textContent='Saved on your Mac just now',400)}</script>"""
S['space-open']=data+SAVE+sheet('Stargazing with Sam','<div class="made" data-id="page"><div class="app"></div></div>',f'{i("check")}<span>Saved on your Mac at 5:58 PM</span>','dark','ok',made)
S['space-off']=data+"<script>pi.space.save=()=>{};for(const k of [0,1])pi.space.data.targets[k].done=true;pi.space.data.prep.forEach(p=>p.done=true)</script>"+sheet('Stargazing with Sam','<div class="made" data-id="page"><div class="app"></div></div>',f'{i("dot")}<span data-off="1"><b>Two changes wait.</b> No connection to your Mac. They are saved when it is back.</span>','dark','wa',made)
S['birds']=sheet('Birds in our yard','<div class="shot" data-id="page">'+pic('birds','A page with one large photo of the bird to look for first, a chart of the months it is here, and small photos of the others')+'</div>',f'{i("check")}<span>Saved on your Mac at 8:20 AM</span>','light','ok')
# 2. picks in the chat
def pk(n,t,why,fact,on,k): return f'<button class="pk{" sel" if on else ""}" role="radio" aria-checked="{"true" if on else "false"}" data-id="pick-{k}">{pic(n,"")}<span><b>{t}</b><small>{why}</small><em>{fact}</em></span><i class="ra"></i></button>'
JP="""<script>const K=[...document.querySelectorAll('.pk')],g=document.querySelector('[data-id=plan]');K.forEach(k=>k.onclick=()=>{K.forEach(x=>{x.classList.toggle('sel',x==k);x.setAttribute('aria-checked',x==k)});g.textContent='Plan the '+{0:'dinosaurs',1:'aquarium',2:'conservatory'}[K.indexOf(k)]})</script>"""
S['picks']=chat('Chicago weekend','Family / Computer',me('It’s going to rain on Saturday. What can we do with Sam?')+say('<b>Go and see Sue.</b> She is one of the largest T. rexes ever found, and the aquarium is a short walk away if he has energy left.')+
 '<section class="k" data-id="picks"><div class="pks" role="radiogroup" aria-label="Places">'+pk('sue','Field Museum','Sue the T. rex, and a whole hall of fossils','All indoors',True,'field')+pk('shedd','Shedd Aquarium','Belugas, sharks and a touch pool','A short walk from Sue',False,'shedd')+pk('garfield','Garfield Park Conservatory','A warm jungle under glass','Free to enter',False,'garfield')+'</div><div class="x-ft">'+go('Plan the dinosaurs','plan')+'</div></section>')+JP
# 3. watching
def steps(vals,labels,total,dark=False,new=True):
    lo,hi=min(vals)-14,max(vals)+8; W=316; H=74; dx=W/(total-1); y=lambda v:16+(hi-v)/(hi-lo)*(H-26)
    d=f'M0 {y(vals[0]):.1f}'+''.join(f'H{k*dx-dx/2:.1f}V{y(v):.1f}' for k,v in enumerate(vals) if k and v!=vals[k-1])+f'H{(len(vals)-1)*dx:.1f}'
    x=(len(vals)-1)*dx; yy=y(vals[-1]); out=f'<svg class="hist" viewBox="-6 0 {W+12} {H+22}" role="img" aria-label="Price each morning" data-id="history"><path d="{d}"/><path class="fut" d="M{x+9:.1f} {yy:.1f}H{W}"/><circle cx="{x:.1f}" cy="{yy:.1f}" r="5.5"/>'
    seen=set()
    for k,v in enumerate(vals):
        if v in seen: continue
        seen.add(v); last=v==vals[-1] and new; out+=f'<text x="{max(k*dx-(0 if not k else 2),0):.1f}" y="{y(v)-7:.1f}" class="{"hot" if last else ""}">${v}</text>'
    for k,l in labels.items(): out+=f'<text class="ax" x="{k*dx:.1f}" y="{H+16}" text-anchor="{"start" if k==0 else "end" if k==total-1 else "middle"}">{l}</text>'
    return out+'</svg>'
def watch(big,note,sub,vals,state,foot,new=True):
    return f'<section class="k cov" data-id="watching"><div class="ph">{pic("train","The Grand Canyon train","","picture")}<span class="tag" data-id="what-this-is">{i("eye")}Watching for you</span></div><div class="wt"><small data-id="what">Train to the canyon, March 20, all three of you</small><div class="w-pr"><b>{big}</b><em class="{"" if new else "calm"}">{note}</em></div>{steps(vals,{0:"Dec 20",len(vals)-1:"today",11:"Dec 31"},12,new=new) if len(vals)>1 else ""}<p>{sub}</p></div>{foot}<p class="x-nt w-st" data-id="schedule">{state}</p></section>'
P['eye']='<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>'
S['watch-new']=chat('Canyon trip','Family / Computer',me('Tell me when the train to the canyon gets cheaper')+say('<b>I’ll look every morning until New Year’s Eve,</b> and tell you only when the price changes or seats run low.')+
 watch('$267','Today’s price','Coach, $89 each. A line grows here as I look each morning.',[267],'Next look tomorrow, 7:30 AM. It only looks, and never books.',f'<div class="x-two">{tb("Change","change")}{tb("Stop watching","stop")}</div>',False))
S['watch-fell']=chat('Canyon trip','Family / Computer',f'<div class="day" data-id="day">This morning, 7:30</div>'+say('<b>The train is $36 cheaper: $213 for all three.</b> It is the lowest in the seven mornings I’ve looked.')+
 watch('$213','Lowest so far','Down from $249 yesterday. Coach, $71 each.',[267,267,267,249,249,249,213],'Seven looks, five to go. Next one tomorrow, 7:30 AM.',f'<div class="x-ft">{go("Show me how to book","book")}</div><div class="x-two">{tb("Stop watching","stop")}</div>'))
# 4. text and invitation
bub='<div class="bubble" data-id="exact-text">Hi Maya, the plumber comes on Friday between 8 and 10. Could you let him in? The valve is under the sink, on the left.</div>'
def msg(state,foot): return f'<section class="k" data-id="text-card"><div class="w-who"><i class="av">M</i><span><b>Maya</b><small>Text to +1 555 010 2030</small></span><span class="meta">{state}</span></div>{bub}<div class="x-ft">{foot}</div></section>'
S['text']=chat('Leaking tap','Home / Computer',me('Text Maya that the plumber comes Friday, and ask if she can let him in')+say('Here it is. Messages opens with this filled in, and you send it there.')+msg('Not sent',go('Open in Messages','open-messages')+f'<div class="x-two">{tb("Don’t send","drop")}</div>'))
S['text-back']=chat('Leaking tap','Home / Computer',say('Here it is. Messages opens with this filled in, and you send it there.')+msg('Opened 9:14 AM','<p class="x-ask" data-id="question">Did you send it? I can’t see that from here.</p>'+go('I sent it','i-sent-it')+f'<div class="x-two">{tb("Open again","open-again")}{tb("Not sending it","drop")}</div>'))
def ev(a,z,t,s,new=False): return f'<div class="ev{" new" if new else ""}" style="top:{(a-7)*34}px;height:{(z-a)*34-3}px"><b>{t}</b><small>{s}</small></div>'
dayv='<div class="dv" data-id="friday">'+''.join(f'<i style="top:{(h-7)*34}px"><s>{h if h<13 else h-12} {"AM" if h<12 else "PM"}</s></i>' for h in range(7,12))+ev(8,10,'Plumber, kitchen tap','8 to 10, at home',True)+ev(10.5,11.4,'10:30 Call with the school','')+'</div>'
S['invite']=chat('Leaking tap','Home / Computer',me('Put it in the calendar and invite Maya')+say('<b>Friday morning is free until 10:30.</b> Your calendar opens with this filled in.')+
 f'<section class="k" data-id="invite-card"><div class="w-who"><i class="dt"><small>JAN</small>8</i><span><b>Plumber, kitchen tap</b><small>Friday, 8 to 10 AM, with Maya</small></span><span class="meta">Not saved</span></div>{dayv}<div class="x-ft">{go("Open in Calendar","open-calendar")}<div class="x-two">{tb("Don’t add it","drop")}</div>{nt("Save it there to invite Maya. Check that she is listed as a guest first.")}</div></section>')
css=(G/'theme.css').read_text()+(here/'more.css').read_text()
(here/'a'/'theme.css').write_text(css)
for n,h in S.items(): (here/'a'/f'{n}.html').write_text(h)
print(len(S))
