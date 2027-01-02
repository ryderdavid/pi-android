# Writes a/. Everything but the header comes from board changes-kanban (signed off, built in 155 and later); the pill's
# sizes, sheen and fade come from board floating-page-headers, as built in PiPlacePill and PiFloatingPage(floating = true).
import json,os,re,subprocess
os.chdir(os.path.dirname(os.path.abspath(__file__))+'/..')
OLD='origin/main:design/boards/changes-kanban/'
def raw(p):return subprocess.check_output(['git','show',OLD+p])
def sub(s,a,b,n=1):
    assert s.count(a)>=1,a[:80]
    return s.replace(a,b)
def scale(css):  # his phone draws text at 87 %: every size follows --ts
    css=re.sub(r'(font-size:|--(?:title|small-text|link|meta|body|head|label):)(\d+(?:\.\d+)?)px',r'\1calc(\2px*var(--ts))',css)
    return re.sub(r'(font:\d+ )(\d+)px',r'\1calc(\2px*var(--ts))',css)
for f in ('roboto.woff2','geist-mono.woff2'):open('assets/'+f,'wb').write(raw('assets/'+f))
for f in ('kanban.css','sessions.css'):open('src/parts/'+f,'w').write(scale(raw('a/'+f).decode()))
t=scale(raw('a/theme.css').decode())
t=re.sub(r'@import [^;]*;\n?','',t)
t=sub(t,':root{--rail:0px;',':root{--ts:.87;--rail:0px;')
# kanban.css and sessions.css came before the theme's own rules.
open('a/theme.css','w').write(''.join(open('src/parts/'+f).read()+'\n' for f in ('kanban.css','sessions.css'))+t)
open('src/parts/examples.js','w').write(raw('a/examples.js').decode())

j=raw('a/frame.js').decode()
a=j.index('<header data-id="top-bar">');b=j.index('</header>',a)
j=j[:a]+'''<header data-id="top-bar">
 <div class="top"><div class="pill" data-id="pill"></div><button class="round" aria-label="Search changes" aria-expanded="false" data-id="search">${icon('search')}</button></div>
'''+j[b:]
j=sub(j," close:'M18 6"," status:'M4 6h16M7 12h10M10 18h4',\n close:'M18 6")
open('src/parts/frame.js','w').write(j)

j=raw('a/board.js').decode()
j=re.sub(r"  for\(const k of \['open','needs','closed'\]\).*\n",'',j)
j=re.sub(r"  \$\('#count'\)\.textContent=(.*);\n",r"  needed=\1;drawPill();\n",j)
j=re.sub(r"  const filter=byId\('filter-project'\).*\n",'',j)
j=re.sub(r"  if\(id==='filter-project'\).*\n",'',j);j=re.sub(r"  if\(id\.startsWith\('filter-'\)\).*\n",'',j)
j=sub(j,"let scope=","let needed=0;\nlet scope=")
j=sub(j,"if(id==='changes'||id==='reset'){reset();return}","if(id==='reset'){reset();return}")
open('src/parts/board.js','w').write(j)

j=raw('a/sessions.js').decode()
j=sub(j,"const project=chosenStart||repo||'reader';","const starts=chosenStart||repo||'reader';");j=sub(j,"esc(project)","esc(starts)")
j=sub(j,"let repo='',term=''","let term=''")
j=sub(j,",filters=$('.filters',heads),changeFilters=filters.innerHTML","")
j=re.sub(r"function drawFilters\(\)\{.*?\n\}\n",'',j,flags=re.S)
j=re.sub(r"  for\(const key of \['sessions','changes'\]\).*\n",'',j)
j=sub(j,"statusBox.hidden=true;filters.scrollLeft=0;","statusBox.hidden=true;")
j=sub(j,"if(list){drawFilters();drawLibrary()}","if(list){drawLibrary();drawPill()}")
j=sub(j,"filters.innerHTML=changeFilters;render()","render()")
j=re.sub(r"  if\(b\.hasAttribute\('data-project-filter'\)\)\{.*?\n  \}\n",'',j,flags=re.S)
j=sub(j,"repo='';drawFilters()","repo='';drawPill()")
j=re.sub(r"(?<![.\w'\"-])repo(?![\w:'\"-])",'project',j)
# The search field stands in the place of the pill, so Project moves into it.
a=j.index("  if(open)heads.insertAdjacentHTML");b=j.index("  drawLibrary();byId('session-query')",a)
j=j[:a]+'''  if(open)heads.insertAdjacentHTML('afterbegin',`<div class="search-sessions">${button('leave-search',icon('back'),'plain','aria-label="Close search"')}<div class="sfield" data-id="session-field">${icon('search')}<input type="text" placeholder="Search sessions, content, or projects" aria-label="Search sessions" data-id="session-query"><span class="hair"></span><span class="slot"></span></div>${button('filter-menu',icon('sliders'),'plain','data-as-is="Session display options" aria-label="Display options"')}</div>`);
  drawPill();
'''+j[b:]
j=re.sub(r"if\(\['recent'[^\n]*\n",'''window.Sessions={names:repos,open:()=>!library.hidden,finding:()=>searching,
  choose(){chosenStart='';expanded=false;scrollY=0;detail=false;drawLibrary()}};
const start=JSON.parse(root.dataset.start||'{}');
if(start.project)project=start.project;if(start.scope)scope=start.scope;
if(start.page==='changes')render(start.scope?'first':'delivered');else selectPage(true);
if(start.find){findSession(true);const f=byId('session-query');f.value=term=start.find;drawRows(true)}
if(start.scroll)document.fonts.ready.then(()=>{$('.sessionlist').scrollTop=start.scroll});
if(start.menu)document.fonts.ready.then(()=>openMenu(start.menu));
''',j)
open('src/parts/sessions.js','w').write(j)
P=lambda n:open('src/parts/'+n).read()
W={'sessions':{},'menu':{'menu':'project'},'project':{'project':'pi-android'},'changes':{'page':'changes'},'filter':{'page':'changes','menu':'filter'},'narrowfilter':{'page':'changes','project':'flats-evaluator','menu':'filter'},'search':{'find':'re'},'narrow':{'page':'changes','project':'flats-evaluator'},'dark':{'scroll':150},'fold':{}}
for n,s in W.items():
    open(f'a/{n}.html','w').write(f'''<!-- Written by src/build.py -->
<style>
{P('pill.css')}</style>
<main class="scr{'' if n=='dark' else ' light'}" data-id="screen" data-view="coding" data-start='{json.dumps(s)}'>
  <div class="board" data-id="board" aria-label="Changes by stage"></div>
  <div class="overlay" hidden></div>
  <div class="status" role="status" hidden></div>
</main>
'''+''.join('<script>\n'+P(x+'.js')+'</script>\n' for x in ('frame','examples','pill','board','sessions')))
