# Writes the screens. Starts from the signed state of board feed-filters-in-header (revision 4) and changes only its header and fade.
import json,re,os
os.chdir(os.path.dirname(os.path.abspath(__file__))+'/..')
S=open('../feed-filters-in-header/a/cover.html').read()
css=S[S.index('<style>')+7:S.index('</style>')]; js=S[S.index('<script>(()=>'):]
css=css[:css.index('/* NEW: the fade under')]
SOFT=[(0,1),(.10,.98),(.24,.85),(.42,.635),(.56,.46),(.68,.29),(.79,.14),(.89,.05),(.96,.01),(1,0)]
grad=', '.join(f'color-mix(in srgb,var(--page) {a*100:g}%,transparent) {p*100:g}%' for p,a in SOFT)
css+='''
/* PiChatEdge, as in the coding chats and the assistant's: SOFT_EDGE over 1.158 of the header and its 22, begun a little lower for the clock */
.fade{--h:calc(var(--st) + var(--head) + 22px);--reach:calc(var(--h)*1.158);--from:max(0px,calc((var(--st) - var(--reach)*.19)/.81))}.fade b{display:block;height:var(--from)}.fade i{height:calc(var(--reach) - var(--from));background:linear-gradient('''+grad+''')}
/* FloatingTopCapsule: 42 high, corner 21; piFloatingCapsule's sheen, rim and shadow, stronger while something is behind it */
.hd{height:auto;padding:6px 12px;gap:8px;min-height:60px}.gap{flex:1;min-width:0}
.cap{--k:.52;height:42px;border-radius:21px;background:linear-gradient(color-mix(in srgb,#fff 22%,var(--hi)),var(--hi) 46%,color-mix(in srgb,var(--page) 8%,var(--hi)));box-shadow:inset 0 0 0 .85px var(--line),inset 0 1px 0 rgba(255,255,255,.9),0 calc(5px*var(--k)) calc(12px*var(--k)) rgba(0,0,0,calc(.11*var(--k)));display:flex;align-items:center;flex:none;transition:box-shadow 180ms,transform 120ms,background 150ms,color 150ms}.moved .cap,.moved .tune span{--k:.86}button.cap:active{transform:scale(.96)}
.tune span{background:linear-gradient(color-mix(in srgb,#fff 22%,var(--hi)),var(--hi) 46%,color-mix(in srgb,var(--page) 8%,var(--hi)));box-shadow:inset 0 0 0 .85px var(--line),0 calc(5px*var(--k,.52)) calc(12px*var(--k,.52)) rgba(0,0,0,calc(.11*var(--k,.52)))}.tune{margin-right:-2px}
/* title 15/22 semibold and label 12/16, as the two lines of a chat's title */
.name{padding:0 14px;min-width:0;display:grid;align-content:center;white-space:nowrap}.name h1{font-size:calc(15px*var(--ts));line-height:calc(20px*var(--ts));font-weight:600;letter-spacing:0}.name p{font-size:calc(12px*var(--ts));line-height:calc(15px*var(--ts));letter-spacing:.3px;font-weight:500;color:var(--muted);overflow:hidden;text-overflow:ellipsis}.name p.warn{color:var(--warn)}
/* a filter that floats by itself */
button.cap{position:relative;padding:0 12px;font-size:calc(13px*var(--ts));line-height:calc(18px*var(--ts));letter-spacing:.1px;font-weight:500;color:color-mix(in srgb,var(--text) 84%,transparent);white-space:nowrap}button.cap::after{content:"";position:absolute;inset:-3px 0}
button.cap[aria-pressed=true]{background:color-mix(in srgb,var(--accent) 13%,var(--hi));color:var(--accent)}button.cap[aria-pressed=true]{box-shadow:inset 0 0 0 1px color-mix(in srgb,var(--accent) 56%,transparent),0 calc(5px*var(--k)) calc(12px*var(--k)) rgba(0,0,0,calc(.11*var(--k)))}
button.cap svg,.seg svg{width:16px;height:16px;margin:0 -3px 0 3px}.many{display:flex;gap:6px;flex:none}.many button.cap{min-width:40px;justify-content:center}
.rowtwo{display:flex;gap:8px;overflow-x:auto;scrollbar-width:none;padding:0 12px 10px}.rowtwo::-webkit-scrollbar{display:none}
/* filters inside the title's pill, after the hairline a chat's tools have */
.all{min-width:0;flex:0 1 auto;padding-right:4px}.all .name{padding-right:10px}.hair{width:1px;height:18px;background:var(--line);margin-right:4px;flex:none}.seg{position:relative;height:34px;padding:0 9px;border-radius:17px;display:flex;align-items:center;font-size:calc(13px*var(--ts));letter-spacing:.1px;font-weight:500;color:var(--muted);white-space:nowrap;flex:none}.seg::after{content:"";position:absolute;inset:-7px 0}.seg[aria-pressed=true]{background:color-mix(in srgb,var(--accent) 13%,var(--hi));color:var(--accent)}.seg:active{background:#e9e0c6}
/* never narrower than a circle, and the words half a pixel lower, so that their capitals stand in the middle */
.seg{min-width:34px;justify-content:center;line-height:calc(18px*var(--ts))}.seg>span{transform:translateY(.5px)}
/* what stands at the left: a circle of 28, 7 from the pill's edge on three sides, so that it follows the curve */
.mark{width:28px;height:28px;margin-left:7px;flex:none;border-radius:50%;display:grid;place-items:center;color:var(--accent)}.mark svg{width:20px;height:20px}.mark.num{background:var(--accent);color:#fff;font-size:calc(14px*var(--ts));line-height:1;font-weight:600;font-variant-numeric:tabular-nums}.mark.num span{transform:translateY(.5px)}.all .name{padding-left:7px}
/* PiMenu */
.menu{position:fixed;z-index:8;min-width:200px;padding:6px;border-radius:16px;background:var(--hi);box-shadow:0 8px 22px rgba(60,50,20,.13),0 1.5px 3px rgba(60,50,20,.07),0 0 0 1px var(--line);transform-origin:top;animation:pop 120ms}@keyframes pop{from{opacity:.2;transform:scale(.96)}}
.menu button{width:100%;min-height:48px;display:flex;align-items:center;gap:12px;padding:6px 12px;border-radius:10px}.menu span{flex:1}.menu svg{width:18px;height:18px}.menu [aria-checked=true]{background:color-mix(in srgb,var(--accent) 13%,var(--hi));color:var(--accent);font-weight:500}.menu button:active{background:#e9e0c6}
.sec{padding:8px 4px 10px;font-size:calc(13px*var(--ts));color:var(--muted)}.wall{display:grid;grid-template-columns:repeat(auto-fill,minmax(104px,1fr));gap:14px 10px;margin-bottom:12px}.tile{text-align:center;font-size:calc(13px*var(--ts));line-height:calc(17px*var(--ts));font-weight:500}.tile i{display:grid;place-items:center;aspect-ratio:1;border-radius:18px;margin-bottom:7px;background:var(--card);box-shadow:inset 0 0 0 1px var(--line),0 1px 4px rgba(70,60,30,.07);color:var(--muted)}.tile i.ph{background:url(../assets/meteors.jpg) 50%/cover}.tile svg{width:28px;height:28px}
@media(prefers-reduced-motion:reduce){.menu{animation:none}}
'''
HEAD=r'''const DOWN='<svg viewBox="0 0 24 24"><path d="m6 9 6 6 6-6"/></svg>',TICK='<svg viewBox="0 0 24 24"><path d="M20 6 9 17l-5-5"/></svg>',SORT='<svg viewBox="0 0 24 24"><path d="m3 8 4-4 4 4M7 4v16M21 16l-4 4-4-4M17 20V4"/></svg>',ART=V.page==='artifacts';
const G=ART?[{id:'type',v:0,n:['All','Spaces','Reports','Cards']},{id:'time',v:0,pick:1,n:['Any time','Today','Past 7 days','Past 30 days']},{id:'who',v:0,pick:1,n:['Anyone','Captain','Dashi']}]:[{id:'filter',v:0,n:['All','For you','News','Saved']}];
const slug=t=>t.toLowerCase().replace(/ /g,'-'),line=V.line||'Updated 1 h ago';
const name='<div class="name" data-id="name"><h1 data-id="title">'+(ART?'Artifacts':'Feed')+'</h1>'+(ART?'':'<p data-id="line">'+line+'</p>')+'</div>';
const end='<button class="tune" data-id="settings" '+(ART?'aria-label="Sort and group" data-as-is="opens Sort and group, as today"':'aria-label="What it follows" data-as-is="opens What it follows, as today"')+'><span>'+(ART?SORT:I.tune)+'</span></button>';
const one=(g,k)=>'<button class="'+k+'" data-g="'+g.id+'" data-id="pick-'+g.id+'" aria-haspopup="menu" aria-pressed="'+(g.v>0)+'"><span>'+g.n[g.v]+'</span>'+DOWN+'</button>',each=(g,k)=>g.n.map((n,i)=>'<button class="'+k+'" data-g="'+g.id+'" data-v="'+i+'" data-id="'+g.id+'-'+slug(n)+'" aria-pressed="'+(g.v===i)+'"><span>'+n+'</span></button>').join('');
/* Unread: came since he last looked, and its headline has not been on the screen for a second yet. At none the icon stands there. */
const unread=new Set(ART?[]:[0,1,2,3,4,5]),GRID='<svg viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/></svg>';
const mark=()=>{const n=V.dir==='d'?unread.size:0;return n?'<div class="mark num" data-id="mark" role="img" aria-label="'+n+' unread"><span>'+n+'</span></div>':'<div class="mark" data-id="mark">'+(ART?GRID:I.news)+'</div>'};
function look(){const t=q('.top').getBoundingClientRect().bottom-10,b=q('.dock').getBoundingClientRect().top;return [...unread].filter(i=>{const h=q('[data-id="item-'+i+'"] h2');if(!h)return false;return h.getBoundingClientRect().bottom<b})}
let was=[];if(V.dir==='d'&&!ART)setInterval(()=>{const now=look(),gone=now.filter(i=>was.includes(i));was=now;if(gone.length){gone.forEach(i=>unread.delete(i));const m=q('.mark');if(m)m.outerHTML=mark()}},1000);
function head(){const top=q('.top');const put=few=>{let h;
if(V.dir==='a')h='<div class="hd"><div class="cap">'+name+'</div><div class="gap"></div>'+(ART?'':few?one(G[0],'cap'):'<div class="many" data-id="filters">'+each(G[0],'cap')+'</div>')+end+'</div>'+(ART?'<div class="rowtwo" data-id="filters">'+each(G[0],'cap')+one(G[1],'cap')+one(G[2],'cap')+'</div>':'');
else if(V.dir==='b')h='<div class="hd"><div class="cap">'+name+'</div><div class="gap"></div>'+G.map(g=>one(g,'cap')).join('')+end+'</div>';
else h='<div class="hd"><div class="cap all" data-id="pill">'+mark()+name+'<div class="hair"></div>'+(ART||few?G.map(g=>one(g,'seg')).join(''):each(G[0],'seg'))+'</div><div class="gap"></div>'+end+'</div>';
const was=q('.rowtwo')?.scrollLeft;top.innerHTML=h;if(was)q('.rowtwo').scrollLeft=was;const l=q('.name p');return q('.hd').scrollWidth<=q('.hd').clientWidth+1&&(!l||l.scrollWidth<=l.clientWidth+1)};
if(!put(false))put(true);document.body.style.setProperty('--head',(V.dir==='a'&&ART?112:60)+'px')}
const place=head,shut=()=>q('.menu')?.remove();
addEventListener('click',e=>{const open=q('.menu'),p=e.target.closest('[data-g]');if(open){const m=e.target.closest('.menu button');shut();if(m){G.find(g=>g.id===m.dataset.m).v=+m.dataset.v;pickd()}e.stopPropagation();e.preventDefault();return}
if(!p)return;const g=G.find(g=>g.id===p.dataset.g);if(p.dataset.v){g.v=+p.dataset.v;pickd();return}
const r=p.getBoundingClientRect(),x=Math.min(r.left,innerWidth-212);document.body.insertAdjacentHTML('beforeend','<div class="menu" role="menu" data-id="menu" style="top:'+(r.bottom+8)+'px;left:'+x+'px">'+g.n.map((n,i)=>'<button role="menuitemradio" data-m="'+g.id+'" data-v="'+i+'" data-id="menu-'+slug(n)+'" aria-checked="'+(i===g.v)+'"><span>'+n+'</span>'+(i===g.v?TICK:'')+'</button>').join('')+'</div>')},true);
function pickd(){if(!ART)fil=G[0].n[G[0].v];head();draw();q('.list').scrollTop=0}
const SPACE='<svg viewBox="0 0 24 24"><rect x="2" y="4" width="20" height="16" rx="2"/><path d="M2 9h20M6 4v5M10 4v5"/></svg>',REP='<svg viewBox="0 0 24 24"><path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7zM14 2v5h6M8 9h2M8 13h8M8 17h8"/></svg>',CARD='<svg viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="7" rx="1"/><rect x="3" y="14" width="9" height="7" rx="1"/><rect x="16" y="14" width="5" height="7" rx="1"/></svg>';
const THINGS=[['Pinned',1,'Cabin weekend, what to pack',0,2],['Pinned',1,'Observing log',2,1],['Today',3,'Your week',0,1],['Today',2,'Quiet dehumidifiers under $250',0,2],['Today',1,'Quadrantids on Sunday',0,1,1],['Yesterday',1,'Split keyboard parts',1,2],['Yesterday',3,'Weather for the weekend',1,1],['Yesterday',2,'Light lost since August, by filter',1,2],['Earlier',1,'Tornado gallery',3,1],['Earlier',2,'Train to the canyon',4,2],['Earlier',3,'Monthly payments',5,1],['Earlier',1,'Flats to check',6,2]];
function wall(l,w){const d=[99,0,7,30][G[1].v],s=THINGS.filter(t=>(!G[0].v||t[1]===G[0].v)&&t[3]<=d&&(!G[2].v||t[4]===G[2].v)&&(!w||t[2].toLowerCase().includes(w)));
l.innerHTML=s.length?[...new Set(s.map(t=>t[0]))].map(k=>'<p class="sec">'+k+'</p><div class="wall">'+s.filter(t=>t[0]===k).map(t=>'<div class="tile" data-as-is="opens it, as today"><i'+(t[5]?' class="ph"':'')+'>'+(t[5]?'':[,SPACE,REP,CARD][t[1]])+'</i>'+t[2]+'</div>').join('')+'</div>').join(''):'<p class="none">Nothing found</p>'}
'''
def page(d,v):
    j=js
    def sub(a,b,n=1):
        nonlocal j
        assert j.count(a)==n,(j.count(a),a[:70]); j=j.replace(a,b)
    i=j.index("const chips=["); k=j.index("document.body.insertAdjacentHTML('beforeend','<div class=\"sys\""); j=j[:i]+j[k:]
    i=j.index('<header class="top"'); k=j.index('</header>'); j=j[:i]+'<header class="top" data-id="header">'+j[k:]
    i=j.index("const c=document.createElement('div')"); k=j.index('function draw(){'); j=j[:i]+HEAD+j[k:]
    sub("w=words.toLowerCase().trim(),","w=words.toLowerCase().trim();if(ART){wall(l,w);return}const ")
    i=j.index("c.querySelectorAll('.chip')"); k=j.index("addEventListener('click',e=>{const b"); j=j[:i]+'}\n'+j[k:]
    sub("if(b.dataset.n){fil=b.dataset.n;draw();q('.list').scrollTop=0}","")
    sub("document.body.style.setProperty('--more',Math.min(18,q('.list').scrollTop)+'px')","document.body.classList.toggle('moved',q('.list').scrollTop>2)")
    sub("new ResizeObserver(()=>place()).observe(q('.ttl h1'));","new ResizeObserver(()=>place()).observe(q('.dock input'));let ts='';setInterval(()=>{const n=getComputedStyle(document.documentElement).getPropertyValue('--ts');if(n!==ts){ts=n;place()}},300);")
    if v.get('page'):
        sub('data-id="tab-artifacts" aria-selected="false"'.replace('"','\\"'),'data-id="tab-artifacts" aria-selected="true"'.replace('"','\\"'))
        sub('data-id="tab-feed" aria-selected="true"'.replace('"','\\"'),'data-id="tab-feed" aria-selected="false"'.replace('"','\\"'))
        j=j.replace('Search your feed','Search your artifacts')
    return '<!-- Written by src/build.py -->\n<style>\n'+css+('\n:root{--ts:1}' if v.pop('std',0) else '')+'\n</style>\n<script>window.V='+json.dumps(dict(v,dir=d))+'</script>\n'+j
theme=open('../feed-filters-in-header/a/theme.css').read().replace('--page:','--hi:#fffcf0;--page:')
for d in 'cd':
    os.makedirs(d,exist_ok=True)
    open(f'{d}/theme.css','w').write(theme)
    for n,v in {'scrolled':{'scroll':306},'rest':{},'narrow':{'std':1,'scroll':120},'artifacts':{'page':'artifacts','scroll':96},'fold':{'scroll':60}}.items():
        open(f'{d}/{n}.html','w').write(page(d,v))
