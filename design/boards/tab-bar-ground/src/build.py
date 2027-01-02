# Writes the screens from the mockup kit (design/kit): message box, tab bar, pill, header, round button, fades, colours and type.
# What the kit does not have (the Feed's card, Research's rows and its level) is in src/*.css, from FeedCard, SlimSessionRow and PiQuietPill.
# Everything in the lists is invented.
import json,os
os.chdir(os.path.dirname(os.path.abspath(__file__))+'/..')
rd=lambda p:open('src/'+p).read()
GOLDEN=[ # the words of the golden feed/stream, so that the screen can be held against a picture of the app
 dict(k='news',f='compose.example',t='5 min',h='Compose gets blur and backdrop tools',b='The last alpha of the year adds them, along with 2D particles.',w='You draw glass controls.'),
 dict(k='idea',f='Idea',t='42 min',h='Your telescope has passed about 15% less light since August',b='Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.',w='Found while comparing your images.',g='Plot it'),
 dict(k='news',s=1,f='sky.example',t='2 h',h='Quadrantid meteors peak Sunday evening',b='The peak is at 8:25 PM on January 3.'),
 dict(k='check',f='Your release',t='3 h',h='A release waits for you',b='Still to try: the feed opens, the dot goes away.',w='The checklist is in the chat that released it.'),
 dict(k='idea',f='Idea',t='1 d',h='Your backups have not been tried since spring',b='I can restore one file into an empty folder and compare it.',w='From your notes on storage.',g='Start')]
FEED=[dict(k='news',n=1,f='deepsky.example',t='1 h',h='Twenty hours on one galaxy, and the thousands behind it',b='An observatory shares a 20-hour picture and the faint galaxies around it. It comes with a short story about an apprentice cataloger and is listed as a two-minute read.',w='It shows what long exposure of a single target reveals, which matches your preference for very deep data.'),
 dict(k='news',n=1,p=1,f='sky.example',t='1 h',h='Quadrantid meteors peak Sunday evening',b='The peak is at 8:25 PM on January 3, with no Moon in the sky until after midnight.',w='You planned to watch them.'),
 dict(k='check',n=1,f='Your release',t='3 h',h='A release waits for you: your check is missing',b='Still to try: The search bar on Feed and Artifacts looks like the message box on the other pages; Things disappear behind it as on the other pages; Search on Feed finds what you look for; Search on Artifacts finds names and what is inside.',w='The checklist is in the chat that released it.')]+[dict(x,n=1) for x in (GOLDEN[1],GOLDEN[0])]+[GOLDEN[4]]
ROWS=[['Pinned','Which eyepiece for the small telescope?','','The 10 mm gives 80 times. The 6 mm only on steady nights.'],['Pinned','Flying with spare batteries','','In the cabin, under 100 Wh each, with the contacts covered.'],['Today','A quiet dishwasher for an open kitchen','now','Under 42 dB, three are worth a look. The cheapest is as quiet.',0,14],['Today','Heat pump water heater in a cold garage','12m','Yes, above about 40 °F. Below that it heats like a plain one.',1],['Today','What did we decide about the fence?','3h','Cedar, six feet high, after the last frost. From your notes.'],['This week','How long does opened olive oil keep?','1d','Best within about three months, dark and cool.',1],['This week','Why does the sky turn green before some storms?','2d','Not settled. Low red sunlight through a deep, wet cloud is likely.'],['This week','A paper on screens and sleep in plain words','3d','A small study. It shows a delay in falling asleep, not why.'],['This week','Is the canyon road open in January?','4d','The south rim is, the north rim road is closed until May.'],['This week','ZMK or QMK for a wireless split','5d','ZMK. QMK has no Bluetooth for these boards.'],['This week','Dew heater for an eight-inch tube','6d','A 20 W strap is enough above freezing.']]
ROWS=[r+[0]*(6-len(r)) for r in ROWS]
ic=lambda p:'<svg viewBox="0 0 24 24" aria-hidden="true">'+p+'</svg>'
TUNE=ic('<path d="M21 4h-7M10 4H3M21 12h-9M8 12H3M21 20h-5M12 20H3M14 2v4M8 10v4M16 18v4"/>');FIND=ic('<circle cx="11" cy="11" r="8"/><path d="m21 21-4.34-4.34"/>')
SEGS=''.join(f'<button class="pk-seg" data-id="filter-{n.lower().replace(" ","-")}" aria-pressed="{str(n=="All").lower()}">{n}</button>' for n in('All','For you','News','Saved'))+'<button class="pk-seg pick" data-id="filter" aria-haspopup="menu" aria-pressed="false"><b style="font-weight:inherit"><span>All</span>'+ic('<path d="m6 9 6 6 6-6"/>')+'</b></button>'
KEYS='<div class="keys" data-as-is="the phone\'s own keys">'+ic('<path d="M5 4v16M12 4v16M19 4v16"/>')+ic('<rect x="4" y="4" width="16" height="16" rx="5"/>')+ic('<path d="m16 4-9 8 9 8"/>')+'</div>'
def screen(kind,V,top=36,bottom=47,ts=None,dark=False):
    if kind=='answer': return answer(V,top,bottom,ts,dark)
    feed=kind=='feed'; data=(GOLDEN if V.get('golden') else FEED) if feed else ROWS
    head=f'<kit-part name="header-pill" title="Feed" line="{"Updated 5 min ago" if V.get("golden") else "Updated 1 h ago"}" icon="feed">{SEGS}</kit-part><kit-part name="round-button" label="What it follows" id="settings" as-is="opens What it follows, as today">{TUNE}</kit-part>' if feed else f'<kit-part name="header-pill" title="Research" icon="research"></kit-part><kit-part name="round-button" label="Search" id="search" as-is="opens the search, as today">{FIND}</kit-part>'
    box='<kit-part name="message-box" hint="Search your feed" leading="search" button="none" id="search-box"></kit-part>' if feed else '<kit-part name="message-box" hint="Look something up" leading="attach" button="send"></kit-part>'
    return f'''<!-- Written by src/build.py -->
<style>
:root{{--safe-top:{top}px;--safe-bottom:{bottom}px{f";--ts:{ts}" if ts else ""}}}
{rd('page.css')}{rd(kind+'.css')}</style>
<main class="scr {'flat' if feed else 'paper'}" data-theme="{'dark' if dark else 'light'}" data-id="screen">
<div class="page"><div class="list" data-id="list"></div>
<kit-part name="fade-top" header="{top+82}" clock="{top}"></kit-part><kit-part name="fade-bottom" dock="62" under="8"></kit-part>
<kit-part name="header">{head}</kit-part>{box}</div>
<kit-part name="tab-bar" selected="{kind}"></kit-part>
<div class="sys" data-as-is="the phone's status bar"><span>10:00</span><i>79</i></div>{KEYS}
</main>
<script>(()=>{{const V={json.dumps(V)},{'ITEMS' if feed else 'ROWS'}={json.dumps(data,ensure_ascii=False)};
{rd('page.js')}{'' if feed else rd('level.js')}{rd(kind+'.js')}}})()</script>
'''
def answer(V,top,bottom,ts,dark,beside=False):
    c=lambda *n:' '.join(f'<button class="cite" data-src="{i}" aria-label="Source {i}">{i}</button>' for i in n)
    G=ic('<circle cx="12" cy="12" r="10"/><path d="M12 2a14.500 14.500 0 0 0 0 20 14.500 14.500 0 0 0 0-20M2 12h20"/>')
    body=f'''<div class="ask" data-id="question"><span>Do heat pump water heaters work in a garage that gets cold?</span></div>
<button class="reading" data-id="research-reading" aria-expanded="false">{G}<span>Read 4 pages and a note · Claude, Deep</span>{ic('<path d="m9 6 6 6-6 6"/>')}</button>
<div class="reads" data-id="reads" hidden><p><b>Heat pump water heaters</b><span>energy.example</span></p><p><b>Installation manual, 50 gallon</b><span>maker.example</span></p><p><b>Lowest air temperatures</b><span>other-maker.example</span></p><p><b>Two winters in an unheated garage</b><span>forum.example</span></p><p><b>Garage</b><span>your notes</span></p><button class="steps" data-id="research-steps" data-as-is="shows every step, as today">All steps</button></div>
<div class="md" data-id="answer"><p data-id="short-answer"><b>Yes, as long as the garage stays above about 40 °F.</b> Below that you still have hot water, but it is made by plain electric heating, and the saving is gone for as long as the cold lasts. {c(1,2)}</p>
<div class="tb" data-id="table"><div tabindex="0"><table><tr><th>Garage</th><th>What heats the water</th><th>Power it takes</th></tr><tr><td>Above 40 °F</td><td>Heat pump</td><td>A half to a third</td></tr><tr><td>Below 40 °F</td><td>Electric element</td><td>As much as a plain electric one</td></tr></table></div></div>
<p>Three things to look at in yours:</p>
<ol><li><i>1.</i><div><b>Air.</b> It needs about 1,000 cubic feet around it. {c(1)} A one-car garage has more than that.</div></li><li><i>2.</i><div><b>Cold.</b> It blows out cool, dry air, so the garage gets a little colder in winter.</div></li><li><i>3.</i><div><b>Water.</b> It takes moisture out of the air, which needs a drain or a small pump. {c(2)}</div></li></ol>
<p data-id="from-notes">Your own note says that the garage was down to 34 °F one morning in January. {c(3)} Expect some days on the electric element, and a normal saving for the rest of the year.</p>
<div class="srcs" data-id="sources"><button class="chip" data-src="1">{G}<span>Heat pump water heaters</span></button><button class="chip" data-src="2">{G}<span>Installation manual, 50 gallon</span></button><button class="chip" data-id="all-sources" data-as-is="opens all sources, as today">+1</button></div></div>
<div class="after" data-id="research-after"><button data-id="research-deeper" data-say="Go deeper.">{ic('<path d="m7 6 5 5 5-5M7 13l5 5 5-5"/>')}Go deeper</button><button data-id="research-second" data-as-is="opens the other services, as today">{ic('<path d="M14 9a2 2 0 0 1-2 2H6l-4 4V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z"/><path d="M18 9h2a2 2 0 0 1 2 2v11l-4-4h-6a2 2 0 0 1-2-2v-1"/>')}Second opinion</button><button data-id="research-copy">{ic('<rect x="8" y="8" width="14" height="14" rx="2"/><path d="M4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2"/>')}Copy</button></div>'''
    more=ic('<path d="M5 12h.01M12 12h.01M19 12h.01" stroke-width="4"/>')
    LISTB='<kit-part name="round-button" label="Hide the list" id="research-list-button" as-is="">'+ic('<rect x="3" y="3" width="18" height="18" rx="2"/><path d="M9 3v18"/>')+'</kit-part>'
    # The rows of the list, without what research.css says about the page and the message box.
    rest=''.join(l+'\n' for l in rd('research.css').splitlines() if not l.startswith(('/* PiDotPaper','.paper{','.scr .pk-box','/* ResearchBox','.scr .pk-name p')))+'.left .pk-name p{color:var(--color-success)}\n'+rd('unfolded.css')
    left=f'<section class="left" data-id="research-side"><div class="list" data-id="research-list"></div><kit-part name="fade-top" header="{top+82}" clock="{top}"></kit-part><kit-part name="fade-bottom" dock="{bottom+22}" under="{bottom}"></kit-part><kit-part name="header" id="list-header"><kit-part name="header-pill" id="place-pill" title="Research" icon="research"></kit-part><kit-part name="round-button" label="Search" id="research-search-open" as-is="opens the search, as today">{FIND}</kit-part></kit-part></section><div class="grip" data-id="pane-handle" data-label="Width of the list"></div>'
    unf=rd('unfolded.js').replace('LIST','const ROWS='+json.dumps(ROWS,ensure_ascii=False)+';\n'+rd('research.js'),1)
    return f'''<!-- Written by src/build.py -->
<style>
:root{{--safe-top:{top}px;--safe-bottom:{bottom}px{f";--ts:{ts}" if ts else ""}}}
{rd('page.css')}{rd('answer.css')}{rest if beside else ''}</style>
<main class="scr {'unf' if beside else 'paper'}" data-theme="{'dark' if dark else 'light'}" data-id="screen">
<div class="page{' paper' if beside else ''}"><div class="list" data-id="chat">{body}</div>
<kit-part name="fade-top" header="{top+82}" clock="{top}"></kit-part><kit-part name="fade-bottom" dock="{62+(bottom if beside else 0)}" under="{8+(bottom if beside else 0)}"></kit-part>
<kit-part name="header">{LISTB if beside else ""}<kit-part name="header-pill" id="chat-title" title="Heat pump water heater in a cold garage" icon="research"></kit-part><kit-part name="round-button" label="More actions" id="chat-more" as-is="opens the menu, as today">{more}</kit-part><button class="orb" data-id="new" data-as-is="starts a new question, as today" aria-label="New question">{ic('<path d="M5 12h14M12 5v14"/>')}</button></kit-part>
<kit-part name="message-box" id="research-box" hint="Ask a follow-up" leading="attach" button="send"></kit-part></div>
{left if beside else ""}<template id="wait"><div class="reading"><kit-part name="spinner" size="16"></kit-part><span>Thinking</span></div></template>
<kit-part name="tab-bar" selected="research"></kit-part>
<div class="sys" data-as-is="the phone's status bar"><span>10:00</span><i>79</i></div>{KEYS}
</main>
<script>(()=>{{const V={json.dumps(V)};
{rd('page.js')}{rd('level.js')}{rd('answer.js')}{unf if beside else ''}}})()</script>
'''
NEW={'now':'/* As the app is today. */\n',
'b':'''/* NEW: PiTabBar on the page's own colour. Its line stays. */
.scr .pk-tabs{background-color:var(--color-page-bg)}
/* The side of the tabs on an unfolded phone is page as well */
.scr.unf>.pk-tabs{--ground:transparent}
/* Research is dot paper, so its dots go on behind the tabs. */
.scr.paper .pk-tabs{background:var(--dots),var(--color-page-bg)}
'''}
NEW['a']=NEW['b'].replace('Its line stays.','Without PiDivider.')+'.scr .pk-tabs{border-top-color:transparent}\n.scr.unf>.pk-tabs{--edge:transparent}\n'
NEW['c']=NEW['a'].split('/* Research is')[0]+'''.scr .pk-tabs{border-top-color:transparent}
.scr.unf>.pk-tabs{--edge:transparent}
/* NEW: the dots belong to what scrolls. They move with the rows, and the fades are the plain page, so dots and rows go out together.
   Where nothing scrolls, under the message box and behind the tabs, there are none. */
.paper.paper,.paper.paper .pk-fade-top,.paper.paper .pk-fade-bottom{background:var(--color-page-bg)}
.paper.paper .list{background:radial-gradient(circle at 11px 11px,var(--scheme-outline-variant) .8px,transparent 1.2px) calc(mod(100vw,22px)/2 - 11px) 0/22px 22px local}
'''
if __name__=='__main__':
    agents='<!-- Written by src/build.py -->\n'+rd('agents.html')
    for d,css in NEW.items():
        os.makedirs(d,exist_ok=True)
        open(d+'/theme.css','w').write(css)
        for n,h in dict(feed=screen('feed',dict(scroll=300)),agents=agents,research=screen('research',dict(scroll=120)),answer=screen('answer',{}),darkanswer=screen('answer',dict(scroll=150),dark=True),unfolded=answer(dict(scroll=60),36,47,None,False,True),darkunfolded=answer(dict(scroll=60),36,47,None,True,True),dark=screen('research',dict(scroll=60),dark=True),narrow=screen('feed',dict(golden=1),36,48,1)).items():
            open(f'{d}/{n}.html','w').write(h)
