# Writes a/. Coding: board coding-floating-pill. Research: board research-floating-header. New: the names. Redacted: invented titles.
import json,re,os,subprocess
H=os.path.dirname(os.path.abspath(__file__));os.chdir(H)
def show(p,b='coding-floating-pill'):return subprocess.check_output(['git','show',f'origin/main:design/boards/{b}/{p}'])
def sub(s,a,b):
    assert a in s,a[:90]
    return s.replace(a,b)
# Everything here is invented; only the lengths and the ages are those of a real list.
# word, the rest, name as it is today, project, minutes ago
C=[('NAMING', 'Sort the garden photos by a single plant name', 'Sort garden photos by single plant name', 'reader', 1),
('FIDELITY', 'Recipe cards that stay true to the book', 'Recipe cards that stay true to the book', 'recipe-box-helpers', 1),
('SHELF', 'Drawer and filter reading list layout', 'Drawer shelf and filter reading list layout', 'reader', 3),
('IDLE', "Save the reader's unfinished chapter before the battery limit forces a stop", "Save the reader's unfinished chapter while it is idle, before the battery limit forces a stop", 'recipe-box-helpers', 8),
('TOOLKIT', 'Print tooling for recipe-box-helpers', 'Print kit tooling for recipe-box-helpers', 'reader', 15),
('PIPELINE', 'Nightly book imports', 'Nightly Book Import Pipeline', 'reader', 40),
('LABELS', 'Jars for the pantry show numbers instead of what is inside', 'Labels for pantry jars show numbers instead of what is inside', 'recipe-box-helpers', 45),
('CHARTS', 'Page gap and loading bug', 'Chart page gap and loading bug', 'reader', 343),
('SEARCHBAR', 'Shelf and Notes placement', 'Shelf and Notes search bar placement', 'reader', 566),
('CALENDAR', 'Month view fixes', 'Month view calendar fixes', 'reader', 800),
('SWIPE', 'Menu on the notes tab', 'Swipe menu on notes tab', 'reader', 807),
('COVERS', 'Shelf tab and picture feedback', 'Shelf tab and picture covers feedback', 'reader', 1297),
('DICTATE', 'Button saves, for the voice notes', 'Dictate button save accessibility for voice', 'reader', 1681),
('COUPON', 'Does not recognize "Ten for a friend" as a code that saves', 'coupon_check does not recognize "Ten for a friend" as a code that saves', 'recipe-box-helpers', 1741),
('MISSPELLING', 'Debug made-up words in scanned pages', 'Debug scan cleanup misspelled words', 'notes-keyboard', 1744),
('PROMPTS', 'Reduce excessive reading reminders', 'Reduce excessive reading reminders', 'reader', 1752),
('MARGINS', 'Tighten spacing of chapter numbers', 'Tighten spacing of chapter number margins', 'reader', 1802),
('WATERCOLOUR', 'Enable pictures with a page guard', 'Enable watercolour pictures', 'garden-journal', 1809),
('WEEKLY', 'Shelf and reminder settings for My page', 'Shelf and reminder settings for My page', 'reader', 1814),
('SCANNER', 'Old page pictures and fixes', 'Scanner page pictures and fixes', 'reader', 1844),
('HYPHEN', 'Strip line breaks from copied text', 'Strip hyphen line breaks from copied text', 'notes-keyboard', 1873),
('BOOKMARK', 'Fix alignment with text', 'Fix bookmark alignment with text', 'reader', 1967),
('FOOTNOTE', 'Fix the duplicate after a long page', 'Fix duplicate long footnote in page', 'reader', 2036),
('ICONS', 'Weather pictures for rain, snow, fog', 'Weather picture icons for rain snow fog', 'notes-keyboard', 2128),
('LINEN', 'Mock up a finely woven cover', 'Mock up finely woven linen cover for', 'reader', 2233),
('ARCHIVE', 'How the shelf stores old books', 'Shelf and old book archiving', 'reader', 12900)]
# word, the rest, name as it is today, what was found, minutes ago
R=[('KETTLE', 'Best quiet kettles, ranked', 'Best Quiet Kettles Leaderboard', 'Three models are tied at the top', 2),
('OCTOPUS', 'Giant Pacific, with pictures', 'Explain giant Pacific octopus with pictures', 'It has three hearts, and two of them stop when it swims.', 85),
('PUPPIES', 'Most popular names this decade', 'Most popular puppy names this decade', 'Luna and Max lead the list', 211),
('THURSDAY', 'Pine Lake canoe weather', 'Pine Lake canoe weather tomorrow', 'Skip Sunday, aim for Thursday morning', 306),
('HARBOUR', 'Weather for tomorrow', 'Check harbour weather for tomorrow', 'The worst is over before sunrise Sunday', 573),
('KEEL', 'How sailing boats stay up', 'Sailing boat keel explanation', 'The weight low down pulls the boat upright again.', 590),
('AURORA', 'Gallery of real photos', 'Real aurora photo gallery', 'Eight real pictures, from a thin green arc to a red curtain.', 602),
('ESCAPEMENT', 'How pendulum clocks work', 'Explain how pendulum clocks work', 'Each swing lets one tooth of the wheel go by.', 637),
('SHUTTLE', 'How looms work', 'Explaining how looms work', 'The thread runs across between two raised layers.', 700),
('DOORMAT', 'Best three for a muddy hall', 'Best muddy hall doormats', 'Each coir mat lasts about two winters.', 756),
('BELLOWS', 'How accordions work', 'Explain how accordions work', 'The player pushes air past reeds, and the reeds sound.', 800),
('KILN', 'How clay is fired', 'Explain how clay kilns work', 'Simple, with great heat, but no way back once it is hard.', 1328),
('FOG', 'Pine Lake paddling weather', 'Check paddling weather for Pine Lake', 'Best window is about 7 to 10 am: calm, no rain, though foggy.', 1661),
('MOBYDICK', 'Who wrote it', 'Author of Moby-Dick', 'Herman Melville, first published in 1851.', 2008),
('TULIPS', 'Holland with fewer crowds', 'Best time for Holland tulips with fewer crowds', 'Go midweek, in the second half of April', 2009),
('CHOIR', 'Standing order and reasons', 'Choir standing order and reasons', 'Each section stands close enough to hear the next.', 2010),
('MORTGAGE', 'Fifteen, twenty or thirty years', 'Compare mortgage terms of 15, 20, 30 years', 'It depends on how long you stay', 2012),
('CASTLING', 'The rule in chess', 'Explain castling rule in chess', 'What counts is that neither piece has moved before.', 2015),
('WINDMILL', 'How sails turn the stone', 'How windmill sails turn the stone', 'Each turn of the sails moves the stone about five times.', 2016),
('SOURDOUGH', 'What is left after a cold night', 'Sourdough rise after a cold night', 'The rise halves about every ten degrees.', 2018),
('MOZART', 'Who lived at the same time', "Mozart's Contemporaries", 'He met the young Beethoven, perhaps, in 1787.', 2020),
('COMPOST', 'Kitchen scraps, and when', 'Kitchen scraps compost calendar', 'Windows for a cool garden, in half-month steps.', 2022),
('TYPEWRITER', 'Ribbon comparison', 'Typewriter ribbon comparison', 'The cotton or nylon one makes more sense as a spare.', 2057),
('PINELAKE', 'Paddling forecast, day by day', 'Pine Lake paddling weather forecast', 'Essentially no wind in the morning in three models.', 2089),
('HERONS', 'Pine Lake on Monday morning', 'Pine Lake birds Monday morning', 'When each bird is out, and how much fog.', 2094),
('SUNDIAL', 'Is it right all year?', 'Check if a sundial is right all year', 'No, it is up to sixteen minutes off in November.', 2281)]
words=[x[0] for x in C+R];assert len(words)==len(set(words))
ASK='The jars in the pantry all show a number, such as 104, where the name should be. I have to open each one to see what is in it. Is there a good reason that these labels look so messy? I see a fair number of them like this. Should this not be handled with the name from the list, and the date below it in small letters? Please look at the big jars on the top shelf first, they are the worst.'
REPLY='There was nothing left to do: the names were already in the list. The readable labels are finished.\n'+'\n'.join(['The name now stands first, in the largest letters, and the date below it.','The top shelf was printed again. The other two follow the same way.','Two jars had no name in the list. They say what is inside, and a question mark.','If a jar is filled with something else, change the list. The label follows the next time it is printed.'])
rows=[dict(id=w.lower(),word=w,title=r,old=o,repo=p,age=m,ask=ASK,reply=REPLY,state='working' if w in('NAMING','FIDELITY') else '') for w,r,o,p,m in C]

NEW='''
/* NEW. The word is the start of the name: same size and colour, bolder; the rest is lighter and gives way first. */
:root{--rest:400}
.w{font-style:normal;font-weight:700;letter-spacing:.35px;margin-right:2px}.named{font-weight:var(--rest)!important}
.w.fresh{position:static;width:auto;height:auto;border-radius:0;background:none;animation:word 220ms cubic-bezier(.2,0,0,1)}@keyframes word{from{opacity:0}}
@media(prefers-reduced-motion:reduce){.w.fresh{animation:none}}
'''
# Practice only: in the app the small naming model picks the word. Here: the longest free word of the message.
CLAIM='''
const taken=new Set(%s);
const claim=t=>{const free=[...new Set((t.match(/[A-Za-z]{3,}/g)||[]).map(w=>w.toUpperCase()))].filter(w=>!taken.has(w)&&!/^(THE|AND|FOR|WITH|THAT|THIS|WHAT|WHEN|WHERE|WHICH|HOW|WHY|DOES|CAN|COULD|WOULD|SHOULD|PLEASE|LIKE|WANT|FROM|ABOUT|INTO|HAVE|MAKE|THERE|TOMORROW|TODAY)$/.test(w)).sort((a,b)=>b.length-a.length);const w=free[0]||'TOPIC'+taken.size;taken.add(w);return w};
'''%json.dumps(words)
P={n:show('src/parts/'+n).decode() for n in('frame.js','examples.js','pill.js','pill.css','board.js','sessions.js')}
p=P['pill.js']
p=sub(p,"[...new Set([...seen,...items.map(c=>c.project)])]","seen");p=sub(p,'let seenChanges=false','let seenChanges=true')
p=sub(p,'''<button class="seg" data-id="${id}"''','''<button class="seg" data-id="${id}" ${id==='changes'?'data-as-is="opens Changes, as today"':''}''');P['pill.js']=p
s=P['sessions.js']
a=s.index("addRow('fold',0");b=s.index("let term=''");s=s[:a]+CLAIM+'for(const r of '+json.dumps(rows).replace('</','<\\/')+''')sessionRows.set(r.id,{...r,log:[],index:0});
const oldNames=JSON.parse(root.dataset.start||'{}').old;
const nameOf=r=>!oldNames&&r.word?`<i class="w ${r.fresh?'fresh':''}">${esc(r.word)}</i> ${esc(r.title)}`:esc(oldNames&&r.old||r.title);
'''+s[b:]
s=sub(s,"['reader',...new Set([...sessionRows.values()].filter(r=>r.repo!=='reader')","['reader',...new Set([...sessionRows.values()].filter(r=>r.repo!=='reader')")
s=s.replace("'reader'","'reader'");s=sub(s,"chosen='quote-0'","chosen='labels'")
s=sub(s,"<b>${esc(r.title)}</b>${icon('bookmark')}","<b class=\"${r.word&&!oldNames?'named':''}\" data-id=\"name-${r.id}\">${nameOf(r)}</b>${icon('bookmark')}")
s=sub(s,"[r.title,r.repo","[r.word,r.title,r.repo")
s=sub(s,'<b>${esc(r.title)}</b><small>','<b class="${r.word?\'named\':\'\'}" data-id="chat-name">${nameOf(r)}</b><small>')
a=s.index("const line=r.c?.summary");b=s.index("  const history=",a)
s=s[:a]+"const line='',response='',sample=r.ask?`<div class=\"mytext\">${esc(r.ask)}</div>${r.reply.split(/\\n+/).map(t=>`<p>${esc(t)}</p>`).join('')}`:' ';\n"+s[b:]
s=sub(s,"if(id==='sessions'||(id==='changes'&&!library.hidden)){","if(id==='changes'){e.stopPropagation();return}\n  if(id==='sessions'){")
s=sub(s,"detail=true;scrollY=0;drawLibrary();\n}","detail=true;scrollY=0;drawLibrary();\n  if(newChat)setTimeout(()=>{r.word=claim(msg);r.fresh=true;drawRows();const n=byId('chat-name');if(n&&chosen===r.id){n.className='named';n.innerHTML=nameOf(r)}setTimeout(()=>r.fresh=false,400)},1500);\n}")
s=sub(s,"if(start.find)","if(start.open){chosen=start.open;detail=true;drawLibrary()}\nif(start.find)")
P['sessions.js']=s
css=show('a/theme.css').decode();open('a/theme.css','w').write(css+NEW)
for f in('roboto.woff2','geist-mono.woff2'):open('assets/'+f,'wb').write(show('assets/'+f))
for n,st in {'sessions':{},'chat':{'open':'labels'},'today':{'old':1},'narrow':{},'fold':{}}.items():
    open(f'a/{n}.html','w').write(f'''<!-- Written by build.py -->
<style>
{P['pill.css']}</style>
<main class="scr light" data-id="screen" data-view="coding" data-start='{json.dumps(st)}'>
  <div class="board" data-id="board" aria-label="Changes by stage"></div>
  <div class="overlay" hidden></div>
  <div class="status" role="status" hidden></div>
</main>
'''+''.join('<script>\n'+P[x+'.js']+'</script>\n' for x in('frame','examples','pill','board','sessions')))
# Research
t=show('a/home.html','research-floating-header').decode()
def ago(m):return 'now' if m<1 else f'{m}m' if m<60 else f'{m//60}h' if m<1440 else f'{m//1440}d'
data=[dict(id=i,g='Today' if m<22*60+52 else 'This week',w=w,t=r,a=ago(m),c=c,n=w=='KETTLE') for i,(w,r,o,c,m) in enumerate(R)]
a=t.index('let R=[[');b=t.index("const count=V.dir",a)
t=t[:a]+CLAIM+'let R='+json.dumps(data)+';\n'+t[b:]
t=sub(t,"<b>'+r.t+'</b>","<b'+(r.w?' class=\"named\"':'')+' data-id=\"name-'+r.id+'\">'+(r.w?'<i class=\"w'+(r.f?' fresh':'')+'\">'+r.w+'</i> ':'')+r.t+'</b>")
t=sub(t,"(r.t+r.c)","((r.w||'')+' '+r.t+r.c)")
t=sub(t,"q('.list').scrollTop=0;setTimeout","q('.list').scrollTop=0;setTimeout(()=>{const r=R.find(r=>r.id===id);r.w=claim(t);r.f=1;draw();r.f=0},1500);setTimeout")
t=re.sub(r'else if\(!V\.still\)setTimeout\(\(\)=>done\(2\),12000\);',';',t)
t=sub(t,'</style>',NEW+'</style>')
t=sub(t,'23 older than a week','Older than a week')
t=sub(t,'if(V.scroll)','if(V.find){finding=true;draw();q(".find input").value=words=V.find;draw()}if(V.scroll)')
rt=show('a/theme.css','research-floating-header').decode()
for n,v in {'research':{'dir':'a'},'dark':{'dir':'a','dark':1,'find':'pine'}}.items():
    open(f'a/{n}.html','w').write(re.sub(r'window\.V=\{.*?\}','window.V='+json.dumps(v),t,count=1).replace('<style>','<style>\n'+rt+'\n',1))
print('ok',[ (d['w'],d['a']) for d in data][:5],[(r['word'],r['age']) for r in rows][:8])
