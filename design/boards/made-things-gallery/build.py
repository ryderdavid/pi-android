"""Writes the screens. Run: python3 build.py"""
import re
base=open('../assistant-voice-key/a/theme.css').read()
keep=base[:base.index('/* card */')]
cmp_=base[base.index('/* message box */'):base.index('/* his page */')]
css=keep+cmp_+'''
/* --- the gallery --- */
:root{--r:20px;--g:10px;--n:13.5px}
.dark{--page:#0F2A35}.top::before{inset:0 0 -26px}
.him .face{width:56px;height:56px;border-radius:50%;display:grid;place-items:center;background:var(--cap);box-shadow:inset 0 0 0 1px var(--line);margin-bottom:6px}.him .face svg{width:26px;height:26px}
.rnd{width:48px;height:48px;margin:0;border:3px solid transparent;background-clip:padding-box;box-shadow:inset 0 0 0 1px var(--line);filter:drop-shadow(0 3px 5px var(--sh))}.send{width:48px;height:48px;border:4px solid transparent;background-clip:padding-box;margin:-4px}.rnd.hot{color:var(--accent)}
.head{flex:none;display:flex;align-items:center;gap:6px;padding:calc(var(--st) + 2px) 14px 0}.head h1{flex:1;font-size:21px;line-height:28px;font-weight:600;letter-spacing:-.01em;padding-left:6px}
.pillrow{flex:none;display:flex;gap:7px;padding:10px 0 0 14px;overflow-x:auto;scrollbar-width:none}.pillrow::after{content:"";flex:0 0 7px}
.ch{height:48px;min-width:48px;justify-content:center;display:flex;align-items:center;flex:none}.ch i{height:36px;padding:0 13px;border-radius:12px;display:flex;align-items:center;gap:6px;font-size:14px;font-weight:500;background:var(--fill);box-shadow:inset 0 0 0 1px var(--line);white-space:nowrap}.ch.on i{background:color-mix(in srgb,var(--accent) 20%,transparent);color:var(--accent);font-weight:600;box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--accent) 65%,transparent)}.ch u{font-size:12.5px;opacity:.75;font-weight:400}.ch svg{width:15px;height:15px}
.wall{flex:1;min-height:0;overflow:auto;scrollbar-width:none;padding:4px 14px calc(var(--nb) + 8px)}
.wall h2{display:flex;font-size:13.5px;line-height:20px;font-weight:500;color:var(--muted);padding:12px 4px 8px}
.grid{display:grid;grid-template-columns:repeat(var(--cols,3),minmax(0,1fr));gap:14px var(--g)}
.it{display:block;width:100%;min-width:0}.it>b{display:block;font-size:var(--n);line-height:18px;font-weight:500;text-align:center;margin-top:6px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.th{display:block;position:relative;container-type:inline-size;aspect-ratio:1;border-radius:var(--r);overflow:hidden;box-shadow:0 2px 8px var(--sh)}.th::after{content:"";position:absolute;inset:0;border-radius:inherit;box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--text) 14%,transparent)}
.it>b svg{width:12px;height:12px;vertical-align:-1px;margin-right:4px;color:var(--accent)}
/* the previews: the things themselves, small */
.p{position:absolute;inset:0;padding:9cqw;overflow:hidden;font-size:9cqw;line-height:1.25;text-align:left}.p h3{font-size:18cqw;line-height:1;letter-spacing:-.04em;font-weight:700;margin-bottom:6cqw}.p img{object-fit:cover;display:block}
.l{display:flex;align-items:center;gap:5cqw;height:14cqw;border-bottom:1px solid color-mix(in srgb,currentColor 16%,transparent);white-space:nowrap}.l i{width:8.5cqw;height:8.5cqw;border-radius:2.6cqw;border:max(1.2px,1.1cqw) solid var(--c);flex:none}.l.d i{background:var(--c)}.l.d{opacity:.6}
.br{display:flex;gap:2cqw;margin-bottom:4cqw}.br i{height:6cqw;border-radius:3cqw}
.shop{background:#F1F5E6;color:#1F2B1A}.pack{background:#F6E9DA;color:#3A2115}.sky,.moon{background:#07090F;color:#F1E9DA}.sky img{position:absolute;right:-16cqw;bottom:-14cqw;width:88cqw;height:88cqw;border-radius:50%}.full img{position:absolute;inset:0;width:100%;height:100%}
.agenda{background:#F8F7F3;color:#22282C;padding:9cqw 8cqw}.agenda div{display:flex;align-items:center;gap:5cqw;border-top:1px solid #DDD9CE;height:16.4cqw}.agenda div:first-child{border:0}.agenda s{width:15cqw;font-weight:700;font-size:8.4cqw;text-decoration:none}.agenda i{height:7.4cqw;border-radius:2.4cqw;background:var(--c)}
.fare{background:#102B3A;color:#fff}.fare img{position:absolute;left:0;top:0;width:100%;height:50cqw}.fare div{position:absolute;left:9cqw;bottom:7cqw;right:9cqw}.fare b{font-size:21cqw;line-height:1;letter-spacing:-.04em}.fare small{display:block;font-size:9cqw;line-height:1.2;color:#A9D6C0;margin-top:1.5cqw}
.doc{background:#FFFDF7;color:#24303A}.doc h3{font-size:11.6cqw;line-height:1.14;letter-spacing:-.02em;margin-bottom:5cqw}.doc p{height:2.6cqw;border-radius:2cqw;background:#CFD3D2;margin-bottom:4cqw}.doc table{width:100%;border-collapse:collapse;font-size:8.6cqw;line-height:1.3;margin-bottom:5cqw}.doc td{border-bottom:1px solid #DCDDD8;padding:1.6cqw 0}.doc td:last-child{text-align:right;font-weight:700}
.day{background:#FCE9D5;color:#4A2412}.day img{width:100%;height:36cqw;border-radius:5cqw;margin-bottom:5cqw}.day h3{font-size:14cqw}
.meal{background:#DDE8F2;color:#17324A}.meal div{display:flex;justify-content:space-between;height:14.5cqw;align-items:center;border-top:1px solid rgba(23,50,74,.18);white-space:nowrap}.meal div:nth-child(2){border:0}
.plant{background:#1F3B2C;color:#E9F3DF}.plant svg{position:absolute;right:-3cqw;bottom:-3cqw;width:66cqw;height:66cqw;stroke-width:1.1;color:#8FC58A}
.birds img{position:absolute;left:0;top:0;width:100%}
/* sheets and menus */
.scrim2{position:absolute;inset:0;z-index:4;background:var(--scrim)}
.deep{background:color-mix(in srgb,var(--page) 80%,transparent);backdrop-filter:blur(14px)}.held{position:absolute;z-index:6;left:50%;top:128px;width:214px;transform:translateX(-50%);--n:17px}.held>.it>b{line-height:24px;margin-top:12px;font-weight:600}.held p{text-align:center;font-size:14px;line-height:20px;color:var(--muted)}
.men{position:absolute;z-index:6;background:var(--sheet);border-radius:20px;box-shadow:inset 0 0 0 1px var(--line),0 12px 34px var(--sh);padding:7px}.men button{width:100%;min-height:48px;padding:0 13px;border-radius:14px;display:flex;align-items:center;gap:12px;font-size:15px}.men button svg{color:var(--muted)}.men button span{flex:1}.men .sel{color:var(--accent);font-weight:600;background:color-mix(in srgb,var(--accent) 13%,transparent)}.men .sel svg{color:var(--accent)}.men h4{font-size:13px;line-height:18px;font-weight:500;color:var(--muted);padding:9px 13px 4px}.men hr{border:0;border-top:1px solid var(--line);margin:6px 8px}
.srch{flex:1;height:48px;border-radius:24px;background:var(--fill);box-shadow:inset 0 0 0 1px var(--accent);display:flex;align-items:center;gap:9px;padding:0 6px 0 15px}.srch p{flex:1}.srch em{display:inline-block;width:1.5px;height:18px;background:var(--accent);vertical-align:-4px;margin-left:1px}
.hint{font-size:13.5px;line-height:20px;color:var(--muted);padding:18px 4px 0}
.two{flex-direction:row}.two>section{position:relative;flex:1;min-width:0;display:flex;flex-direction:column}.two>section+section{border-left:1px solid var(--line)}
'''
def ic(d,c=''): return f'<svg viewBox="0 0 24 24" aria-hidden="true"{c}>{d}</svg>'
BARS=ic('<path d="M5 7h14M5 12h10M5 17h7"/>'); BOT=ic('<path d="M12 8V4H8"/><rect x="4" y="8" width="16" height="12" rx="2"/><path d="M2 14h2M20 14h2M15 13v2M9 13v2"/>')
GRID=ic('<rect x="3.5" y="3.5" width="7" height="7" rx="2"/><rect x="13.5" y="3.5" width="7" height="7" rx="2"/><rect x="3.5" y="13.5" width="7" height="7" rx="2"/><rect x="13.5" y="13.5" width="7" height="7" rx="2"/>')
BACK=ic('<path d="m12 19-7-7 7-7M19 12H5"/>'); FIND=ic('<circle cx="11" cy="11" r="7"/><path d="m20 20-3.6-3.6"/>'); SORT=ic('<path d="M7 4v16M7 20l-3-3M7 20l3-3M13 6h8M13 12h6M13 18h4"/>'); X=ic('<path d="M18 6 6 18M6 6l12 12"/>'); CK=ic('<path d="m5 12.5 4.5 4.5L19 7.5"/>'); PIN=ic('<path d="M12 17v5M9 3h6l-1 7 4 4H6l4-4z"/>'); PEN=ic('<path d="M4 20h4L19 9l-4-4L4 16z"/>'); BUB=ic('<path d="M21 11.5a8.4 8.4 0 0 1-12.2 7.5L3 21l2-5.8A8.5 8.5 0 1 1 21 11.5Z"/>'); BOX=ic('<rect x="3" y="4" width="18" height="5" rx="1.5"/><path d="M5 9v10a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19V9M10 13h4"/>'); DOWN=ic('<path d="m6 9 6 6 6-6"/>'); UP=ic('<path d="m5 12 7-7 7 7M12 19V5"/>'); WHO=ic('<circle cx="12" cy="8" r="4"/><path d="M5 20a7 7 0 0 1 14 0"/>')
L=lambda t,c,d='':f'<div class="l {d}" style="--c:{c}"><i></i>{t}</div>'
P={
'shop':('Shopping list','<div class="p shop"><h3>11 to get</h3><div class="br"><i style="flex:6;background:#4E8A3E"></i><i style="flex:3;background:#C4473A"></i><i style="flex:2;background:#7A4B8E"></i></div>'+L('Oat milk','#4E8A3E')+L('Lemons','#4E8A3E','d')+L('Light bulbs','#C4473A')+L('Tape','#C4473A')+'</div>'),
'agenda':('Week agenda','<div class="p agenda">'+''.join(f'<div><s>{d}</s><i style="--c:{c};width:{w}cqw;margin-left:{m}cqw"></i></div>' for d,c,w,m in [('Mon','#3F7FA6',26,4),('Tue','#C98A2E',38,12),('Wed','#3F7FA6',16,0),('Thu','#5E8F5A',44,8),('Fri','#B4553F',22,30),('Sat','#C98A2E',30,10)])+'</div>'),
'stars':('Stargazing','<div class="p sky"><h3>Saturn<br>first</h3><img src="../assets/saturn.jpg" alt=""></div>'),
'fare':('Train fare','<div class="p fare"><img src="../assets/train.jpg" alt=""><div><b>$213</b><small>$54 lower</small></div></div>'),
'plans':('Phone plans','<div class="p doc"><h3>Three plans, one clear winner</h3><table><tr><td>Basic</td><td>$45</td></tr><tr><td>Shared</td><td>$38</td></tr><tr><td>Prepaid</td><td>$52</td></tr></table><p></p><p style="width:70%"></p></div>'),
'pack':('Cabin packing','<div class="p pack"><h3>7 to pack</h3>'+L('Rain jackets','#A34E24','d')+L('Warm socks','#A34E24')+L('Card games','#A34E24')+L('Headlamps','#A34E24')+L('Coffee','#A34E24')+'</div>'),
'day':('Museum day','<div class="p day"><img src="../assets/sue.jpg" alt=""><h3>Dinosaurs<br>at 10</h3><span>Lunch, then the lake</span></div>'),
'moon':('Moon photo','<div class="p moon full"><img src="../assets/moon.jpg" alt=""></div>'),
'meal':('Dinner plan','<div class="p meal"><h3>Dinners</h3><div><span>Mon</span><b>Tacos</b></div><div><span>Tue</span><b>Soup</b></div><div><span>Wed</span><b>Pasta</b></div><div><span>Thu</span><b>Curry</b></div></div>'),
'gym':('Gym contract','<div class="p doc"><h3>Cancel by the 28th, in writing</h3><p></p><p></p><p style="width:82%"></p><p style="margin-top:8cqw"></p><p></p><p style="width:55%"></p></div>'),
'plant':('Plant care','<div class="p plant"><h3>Water<br>two</h3>'+ic('<path d="M12 22V11M12 13C12 8 8 6 3.5 6 3.5 11 7 14 12 14M12 11c0-4 3-7 8.5-7 0 5-3.5 8-8.5 8"/>')+'</div>'),
'birds':('Backyard birds','<div class="p birds"><img src="../assets/birds.jpg" alt=""></div>'),
'orion':('Orion','<div class="p moon full"><img src="../assets/orion.jpg" alt=""></div>'),
}
def it(k,pin=False,name=None): n,h=P[k]; return f'<button class="it" data-id="item-{k}" data-label="{n}"><span class="th">{h}</span><b>{PIN if pin else ""}{name or n}</b></button>'
def group(t,ks,pins=()): return f'<h2>{t}</h2><div class="grid">'+''.join(it(k,k in pins) for k in ks)+'</div>'
def ch(t,on=False,n='',i='',id=None): return f'<button class="ch{" on" if on else ""}" data-id="{id or "filter-"+t.lower().replace(" ","-")}" aria-pressed="{str(on).lower()}"><i>{i}{t}{f"<u>{n}</u>" if n else ""}</i></button>'
def filters(on='All',by=None): return '<div class="pillrow" data-id="filters">'+''.join(ch(t,t==on,n) for t,n in [('All',''),('Spaces',''),('Reports',''),('Cards',''),('Pictures','')])+ch('Any time'+DOWN,False,'','','filter-time')+ch('Anyone'+DOWN,False,'','','filter-by')+'</div>'
def head(back=True): return '<div class="head">'+(f'<button class="rnd" data-id="back" aria-label="Back to the chat">{BACK}</button>' if back else '')+f'<h1>Made for you</h1><button class="rnd" data-id="search" aria-label="Search">{FIND}</button><button class="rnd" data-id="sort" aria-label="Sort and group">{SORT}</button></div>'
wall='<div class="wall" data-id="wall">'+group('Pinned',['shop','agenda']).replace('</div>\n','')+group('Today',['fare','plans','stars'])+group('This week',['pack','day','moon','meal','gym','plant'])+group('Earlier in December',['birds','orion'])+'</div>'
one='<div class="wall" data-id="wall">'+'<h2>6 spaces this month, last changed first</h2><div class="grid">'+''.join(it(k,k in('shop',)) for k in ['shop','stars','pack','meal','plant','birds'])+'</div></div>'
cmpo='<div class="cmp" data-id="composer"><div class="ln"><p class="ph">Message Alex</p><button class="send" aria-label="Send">'+UP+'</button></div></div><div class="nav"></div>'
def top(on=''): return f'<div class="top"><button class="rnd" data-id="sessions" aria-label="Sessions">{BARS}</button><div class="him"><div class="face">{BOT}</div><div class="plate">Alex</div></div><button class="rnd {on}" data-id="made" aria-label="Everything he made">{GRID}</button></div>'
chat=lambda on='':top(on)+'<div class="feed"><div class="mine">Which phone plan should we take?</div><p class="said">The shared one. It is $38 a month and covers all three of us. The comparison is with your other things.</p><div class="mine">And keep an eye on the train</div><p class="said">It fell to $213 this morning, $54 less than last week. Tell me if I should show you how to book.</p></div>'+cmpo
S=lambda b,c='dark':f'<main class="scr {c}" data-id="screen">{b}</main>\n'
W=lambda n,h:open(f'a/{n}.html','w').write(h)
open('a/theme.css','w').write(css)
W('chat',S(chat())); G=head()+filters()+wall
W('gallery',S(G)); W('light',S(G,'light')); W('spaces',S(head()+filters('Spaces').replace('data-id="filters">','data-id="filters" style="padding-left:0;margin-left:-37px">').replace('Any time','This month').replace('class="ch" data-id="filter-time" aria-pressed="false"','class="ch on" data-id="filter-time" aria-pressed="true"')+one))
b=lambda i,t,sel=False:f'<button class="{"sel" if sel else ""}">{i}<span>{t}</span>{CK if sel else ""}</button>'
W('sort',S(G+'<div class="scrim2" style="background:rgba(3,14,19,.32)"></div><div class="men" data-id="sort-menu" style="right:14px;top:calc(var(--st) + 56px);width:240px"><h4>Sort by</h4>'+b('','Last changed',True)+b('','Date made')+b('','Name')+'<hr><h4>Group by</h4>'+b('','Date',True)+b('','Type')+b('','Who made it')+b('','Nothing')+'</div>'))
W('hold',S(G+'<div class="scrim2 deep"></div><div class="held">'+it('pack')+'<p>Space by Alex, changed Friday</p></div><div class="men" data-id="item-menu" style="left:50%;transform:translateX(-50%);top:412px;width:264px">'+b(PIN,'Pin to the top')+b(PEN,'Rename')+b(BUB,'Show in the chat')+'<hr>'+b(BOX,'Archive')+'</div>'))
W('search',S(f'<div class="head"><button class="rnd" data-id="back" aria-label="Back">{BACK}</button><div class="srch" data-id="search-field">{FIND}<p>train<em></em></p><button class="rnd" style="background:none;box-shadow:none;margin:0" aria-label="Clear">{X}</button></div></div>'+filters()+'<div class="wall" data-id="wall"><h2>1 result</h2><div class="grid">'+it('fare')+'</div><p class="hint">Searches names and what is written inside. Archived things are left out.</p></div>'))
W('open',S('<section>'+chat('hot')+'</section><section>'+head(False).replace(SORT+'</button></div>',SORT+f'</button><button class="rnd" data-id="close" aria-label="Close">{X}</button></div>')+filters()+wall+'</section>').replace('class="scr dark"','class="scr dark two"'))
