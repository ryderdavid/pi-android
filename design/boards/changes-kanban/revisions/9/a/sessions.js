// SessionsScreen: working vs recent is a partition, not a set of overlapping folders.
(()=>{
Object.assign(symbols,{
  bookmark:'M5 21V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v17l-7-4-7 4z',dots:'M5 12h.01M12 12h.01M19 12h.01',
  archive:'M2 4h20v4H2zM4 8v12h16V8M10 12h4',send:'M12 20V4m-6 6 6-6 6 6',plus:'M12 5v14M5 12h14',
  sliders:'M4 8h8m4 0h4M4 16h3m4 0h9M13 5v6M9 13v6',back:'M20 12H4m7-7-7 7 7 7',
  terminal:'M5 6l6 6-6 6M13 18h6',folderClosed:'M3 5h6l2 3h10v12H3z',clip:'M18 12l-7 7a5 5 0 1 1-7-7l9-9a4 4 0 0 1 6 6l-8 8a2 2 0 0 1-3-3l7-7',
  rename:'M4 16 16 4l4 4L8 20l-5 1zM13 7l4 4',pin:'M8 3h8l-1 7 4 4v1H5v-1l4-4zM12 15v6',trash:'M4 6h16M10 3h4M6 6l1 15h10l1-15M10 10v7M14 10v7'
});
const library=document.createElement('div');library.className='library';library.hidden=true;library.dataset.id='session-library';
root.append(library);
const heads=$('main>header'),filters=$('.filters',heads),changeFilters=filters.innerHTML;
const wideList=matchMedia('(min-width:760px) and (orientation:landscape)');
const sessionRows=new Map();
const ageOf=t=>t<1?'now':t<60?t+'m':t<1440?Math.floor(t/60)+'h':Math.floor(t/1440)+'d';
// Coding and waiting are attributes of the same session. A checklist can change the pill,
// never the session's place. Last activity (minutes ago), newest first.
function addRow(id,age,state='',index=0){
  const c=items.find(t=>t.id===id),key=id+'-'+index;
  sessionRows.set(key,{id:key,title:c.sessions[index],repo:c.project,age,c,state,index,log:[]});
}
addRow('fold',0,'working');addRow('compare',2,'working');addRow('quote',3);addRow('daemon',5,'check');addRow('export',8);
addRow('sync',12,'',1);addRow('mic',17);addRow('rename',23,'question');addRow('web',38,'check');addRow('fold',52,'',1);
addRow('draft',74);addRow('recent',135);addRow('backup',183);addRow('search',240,'check');addRow('clean',370);addRow('paths',450);
addRow('voice',960);addRow('retry',1500);addRow('sync',3600);addRow('audit',11520);addRow('map',18800);
let repo='',term='',searching=false,expanded=false,chosen='quote-0',detail=false,scrollY=0,boardX=0,chosenStart='',draft='',writing=false,sessionSerial=0;
const repos=()=>['reader',...new Set([...sessionRows.values()].filter(r=>r.repo!=='reader').map(r=>r.repo))];
function waiting(r){
  if(r.state==='question')return 'Needs you';
  if(r.c&&r.index===0&&needs(r.c)&&r.c.checks.length)return r.c.checks.length+' to check';
  return '';
}
function slim(r){
  const wait=waiting(r),pill=r.state==='working'?'<span class="smark working">Working</span>':wait?`<span class="smark">${wait}</span>`:'';
  const content=`<span class="line"><b>${esc(r.title)}</b>${icon('bookmark')}<time>${ageOf(r.age)}</time></span><span class="bits"><span class="sproject">${icon('folder')}<span>${esc(r.repo)}</span></span>${pill}</span>`;
  return `<div class="slim ${chosen===r.id?'chosen':''}" data-id="row-${r.id}">${button('open-'+r.id,content,'row',`data-row="${r.id}"`)}${button('more-'+r.id,icon('dots'),'dots',`aria-label="More for ${esc(r.title)}" data-as-is="Unchanged session actions: pin, archive, rename or fork"`)}</div>`;
}
function group(key,title,rows){return rows.length?`${title?`<h2 data-id="${key}-heading">${title}</h2>`:''}<div class="sessiongroup" data-id="${key}">${rows.map(slim).join('')}</div>`:''}
function startbar(){
  const project=chosenStart||repo||'reader';
  const place=button('start-place','<span>'+esc(project)+'</span>'+icon('down'),'place','aria-label="Choose start project"');
  const send=button('new-send',icon('send'),'sendbtn','aria-label="Start session" '+(draft.trim()?'':'disabled'));
  return `<div class="startbar ${writing?'composing':''}" data-id="start-bar">${writing?`<div class="tools"><span class="model" data-as-is="Model picker">Orion Large</span>${place}</div><textarea data-id="new-draft" placeholder="Message pi" aria-label="Start a session" rows="2">${esc(draft)}</textarea><div class="tools">${button('cancel-new',icon('close'),'plain','aria-label="Cancel"')}${send}</div>`:button('begin','Start something new in','start-in')+place+send}</div>`;
}
function drawRows(top=false){
  const list=$('.sessionlist'),q=term.toLowerCase().trim();list.classList.remove('fits');
  const rows=[...sessionRows.values()].filter(r=>(!repo||r.repo===repo)&&(!q||[r.title,r.repo,r.c?.summary,r.c?.branch,...r.log].join(' ').toLowerCase().includes(q))).sort((a,b)=>a.age-b.age);
  const running=[],recent=[],old=[];
  for(const r of rows){
    if(r.state==='working')running.push(r);
    else if(!repo&&!q&&r.age>7*1440)old.push(r);
    else recent.push(r);
  }
  const more=old.length?button('older',icon('archive')+`${old.length} older than a week`+icon(expanded?'down':'next'),'older',`aria-expanded="${expanded}"`):'';
  list.innerHTML=group('working','Working now',running)+group('recent',running.length?'Recent':'',recent)+more+(expanded?group('old','',old):'')||'<p class="info">No sessions to show</p>';
  if(top)list.scrollTop=0;
  list.classList.toggle('fits',list.scrollHeight<=list.clientHeight);
}
function drawFilters(){
  const opts=['',...repos()];
  filters.innerHTML=opts.map((name,i)=>`<div class="f">${button('project-filter-'+i,name||'All','',`aria-pressed="${repo===name}" data-project-filter="${i}"`)}</div>`).join('');
}
function drawLibrary(){
  library.innerHTML=`<div class="sessionlist" data-id="session-list"></div>${searching?'':startbar()}${button('new-wide',icon('plus'),'sendbtn','aria-label="New session"')}<section class="thread" data-id="session-detail"></section>`;
  root.classList.toggle('finding',searching);root.classList.toggle('writing',writing);
  drawRows();$('.sessionlist').scrollTop=scrollY;drawThread();
}
function drawThread(){
  const r=sessionRows.get(chosen),thread=$('.thread');
  root.classList.toggle('reading',detail&&!wideList.matches);
  thread.hidden=!detail&&!wideList.matches;
  if(thread.hidden)return;
  const line=r.c?.summary||'This is a practice session. Nothing leaves this preview.';
  const response=r.state==='question'?'Should the script run on the Mac, or should I just save it for you?':r.state==='working'?'Working…':waiting(r)?'The change is deployed and ready to try.':r.c?.title;
  const sample=r.id==='quote-0'?`<div class="mytext">Can I quote just one line from a long answer?</div><p>Select the line you want to reply to, then choose Quote. The selected words go into the message box.</p><div class="mytext">What happens if I already started a reply?</div><p><b>Your draft stays in place.</b> The quote goes above it, separated by a blank line. You can edit both before sending.</p><div class="mytext">And it doesn’t send anything when I tap Quote?</div><p>Right. It only fills in the message box. You still choose when to send.</p>`:'';
  const history=r.log.map(m=>`<div class="mytext">${esc(m)}</div><p>Message added to this practice session.</p>`).join('');
  thread.innerHTML=`<div class="session-top">${button('session-back',icon('back'),'plain','aria-label="Back to Sessions"')}<div class="thread-label"><b>${esc(r.title)}</b><small>${esc(r.repo)} · Computer</small></div><div class="thread-tools" data-as-is="Terminal, files and more">${icon('terminal')}${icon('folderClosed')}${icon('dots')}</div>${button('thread-new',icon('plus'),'sendbtn','aria-label="New session"')}</div><div class="conversation">${sample||`<p>${esc(line)}</p>${response?`<p>${esc(response)}</p>`:''}`}${history}</div><div class="reply"><span class="model" data-as-is="Model picker">Orion Large</span><textarea data-id="reply-field" aria-label="Message pi" rows="2" placeholder="Message pi · / commands · @ files · ! bash"></textarea><div class="tools"><span class="model" data-as-is="Commands">/ Commands</span><span data-as-is="Attach files">${icon('clip')}</span>${button('reply-send',icon('send'),'sendbtn','disabled aria-label="Send"')}</div></div>`;
  const log=$('.conversation');log.scrollTop=log.scrollHeight;
  const fade=()=>log.classList.toggle('earlier',log.scrollTop>0);log.onscroll=fade;fade();
}
function selectPage(list){
  if(list===!library.hidden)return;
  if(list){boardX=board.scrollLeft;$('.searchbox')?.setAttribute('hidden','');}
  else{scrollY=$('.sessionlist').scrollTop;$('.searchbox')?.removeAttribute('hidden');library.replaceChildren();root.classList.remove('finding','writing','reading')}
  root.classList.toggle('in-sessions',list);board.hidden=list;library.hidden=!list;
  if(!list){$('.search-sessions')?.remove();searching=false;term='';detail=false}
  for(const key of ['sessions','changes']){const el=byId(key),current=list===(key==='sessions');el.classList.toggle('current',current);if(current)el.setAttribute('aria-current','page');else el.removeAttribute('aria-current')}
  byId('search').setAttribute('aria-label',list?'Search sessions':'Search changes');
  byId('search').setAttribute('aria-expanded',list?searching:!!$('.searchbox'));
  statusBox.hidden=true;filters.scrollLeft=0;
  if(list){drawFilters();drawLibrary()}
  else{filters.innerHTML=changeFilters;render();board.scrollLeft=boardX;depth()}
  animate(list?library:board,[{opacity:0,transform:`translateX(${list?'-':'+'}8%)`},{opacity:1,transform:'none'}],170);
}
function findSession(open){
  searching=open;term='';scrollY=0;
  $('.search-sessions')?.remove();
  if(open)heads.insertAdjacentHTML('afterbegin',`<div class="search-sessions">${button('leave-search',icon('back'),'plain','aria-label="Close search"')}<input type="search" placeholder="Search sessions, content, or projects" aria-label="Search sessions" data-id="session-query">${button('filter-menu',icon('sliders'),'plain','data-as-is="Session display options" aria-label="Display options"')}</div>`);
  drawLibrary();byId('session-query')?.focus();
}
function compose(open){
  scrollY=$('.sessionlist').scrollTop;writing=open;detail=false;
  if(searching)findSession(false);else drawLibrary();
  if(open)byId('new-draft').focus();
}
function sendLocal(newChat){
  const msg=(newChat?draft:byId('reply-field').value).trim();if(!msg)return;
  if(newChat){
    chosen='sample-'+(++sessionSerial);sessionRows.set(chosen,{id:chosen,title:msg,repo:chosenStart||repo||'reader',age:0,state:'',log:[]});
    if(repo&&repo!==sessionRows.get(chosen).repo){repo='';drawFilters()}
    draft='';writing=false;
  }
  const r=sessionRows.get(chosen);r.log.push(msg);r.age=-Date.now();if(r.state==='question')r.state='';detail=true;scrollY=0;drawLibrary();
}
function projectMenu(){
  const list=repos().map((name,i)=>button('start-project-'+i,name,'entry',`data-start-project="${i}"`)).join('');
  overlay.innerHTML=`<section class="sheet" role="dialog" aria-label="Start in"><header><h2>Start in${button('dismiss-start',icon('close'),'plain','aria-label="Close"')}</h2></header>${list}</section>`;
  overlay.hidden=false;
}
root.addEventListener('click',e=>{
  const b=e.target.closest('button'),id=b?.dataset.id;
  if(id==='sessions'||(id==='changes'&&!library.hidden)){e.stopPropagation();selectPage(id==='sessions');return}
  if(library.hidden)return;
  e.stopPropagation();
  if(e.target===overlay||id==='dismiss-start'){overlay.hidden=true;overlay.replaceChildren();return}
  if(!b)return;
  if(id==='search'||id==='leave-search'){findSession(id==='search');return}
  if(b.hasAttribute('data-project-filter')){
    const p=['',...repos()][+b.dataset.projectFilter];repo=repo===p?'':p;chosenStart='';expanded=false;scrollY=0;drawFilters();drawLibrary();
    $('[aria-pressed=true]',filters)?.scrollIntoView({block:'nearest',inline:'nearest'});return;
  }
  if(b.hasAttribute('data-row')){
    chosen=b.dataset.row;detail=true;scrollY=$('.sessionlist').scrollTop;drawRows();drawThread();return;
  }
  if(id==='older'){expanded=!expanded;drawRows();if(expanded)$('.sessionlist').scrollTo({top:$('.sessionlist').scrollHeight,behavior:motion()});return}
  if(id==='session-back'){detail=false;drawThread();return}
  if(id==='start-place'){projectMenu();return}
  if(b.hasAttribute('data-start-project')){chosenStart=repos()[+b.dataset.startProject];overlay.hidden=true;overlay.replaceChildren();compose(writing);return}
  if(['begin','new-wide','thread-new','cancel-new'].includes(id)){compose(id!=='cancel-new');return}
  if(id==='new-send'||id==='reply-send')sendLocal(id==='new-send');
},true);
root.addEventListener('input',({target:t})=>{
  if(t.dataset.id==='session-query'){term=t.value;drawRows(true)}
  if(t.dataset.id==='new-draft'){draft=t.value;byId('new-send').disabled=!draft.trim()}
  if(t.dataset.id==='reply-field')byId('reply-send').disabled=!t.value.trim();
});
document.addEventListener('keydown',e=>{
  if(library.hidden||e.key!=='Escape')return;e.stopImmediatePropagation();
  if(!overlay.hidden){overlay.hidden=true;overlay.replaceChildren()}
  else if(writing)compose(false);else if(detail){detail=false;drawThread()}else if(searching)findSession(false);
},true);
wideList.addEventListener('change',()=>{if(!library.hidden)drawThread()});
if(['recent','recent-small','recent-fold'].includes(view))selectPage(true);
})();
