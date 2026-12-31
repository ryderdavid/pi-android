// Standalone preview. Stages come from simulated events, never from dragging a card.
const board=$('.board'),overlay=$('.overlay'),statusBox=$('.status');
const reduced=matchMedia('(prefers-reduced-motion: reduce)');
const motion=()=>reduced.matches?'instant':'smooth';
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
let scope=['approve','narrow','empty'].includes(view)?'needs':'open',project='',query='',noticeTimer,returnFocus;
const needs=c=>c.stage==='delivered'&&c.review==='required'&&!c.closing;
if(view==='script')scope='closed';
const destination=c=>c.targets.map(t=>t.name).join(' + ');
const where=c=>c.targets.map(t=>t.name+' · '+t.want).join(' / ');
function button(id,inside,cls='',attrs=''){
  return `<button data-id="${id}" class="${cls}" ${attrs}>${inside}</button>`;
}
function link(c,key,kind,n,label){
  const title=n?`${n} ${label}${n>1?'s':''}`:label;
  const text=n?`<span class="long">${title}</span><span class="short">${kind==='session'?n+(n===1?' chat':' chats'):title}</span>`:'<span class="long">OpenSpec</span><span class="short">Spec</span>';
  return button(`${key}-${c.id}`,icon(kind)+text,'',`aria-label="${title} · ${c.title}" data-detail="${key}"`);
}
function review(c){
  const id=c.id,checks=c.checks;
  const works=checks.filter(r=>r.mark==='ok').length,problems=checks.filter(r=>r.mark==='bad').length;
  const left=checks.length-works-problems;
  const summary=[works&&`close ${works}`,problems&&`fix ${problems}`,left&&`leave ${left}`].filter(Boolean).join(', ');
  const label=c.sending?'Sending…':!works&&!problems?'Answer at least one':works===checks.length?'Everything works, close it out':summary[0].toUpperCase()+summary.slice(1);
  const off=c.sending?'disabled':'';
  const rows=checks.map(r=>{
    const mark=(kind,glyph,text)=>button(`${kind}-${id}-${r.i}`,icon(glyph),kind,`aria-pressed="${r.mark===kind}" data-mark="${kind}" data-index="${r.i}" aria-label="${text}: ${r.label}" ${off}`);
    return `<div class="try" data-id="check-${id}-${r.i}"><div>${r.label}<small>${r.tip}</small></div><div class="verdict">${mark('bad','close','Problem')}${mark('ok','check','Works')}</div>${r.mark==='bad'?`<textarea data-id="note-${id}-${r.i}" data-index="${r.i}" aria-label="What’s wrong? ${r.label}" placeholder="What’s wrong?" maxlength="2000" rows="2" ${off}>${esc(r.note)}</textarea>`:''}</div>`;
  }).join('');
  return `<div class="review" data-id="review-${id}"><small class="context">${where(c)} · ${works+problems} of ${checks.length} answered</small>${rows}${button(`submit-${id}`,label,'primary',`data-send ${off||(!works&&!problems?'disabled':'')}`)}<small ${c.failed?'class="error" role="alert"':''}>${c.failed?'Couldn’t send it. Your answers are kept.':`Goes to “${c.sessions[0]}”. Unmarked items stay open.`}</small></div>`;
}
function action(c){
  const id=c.id;
  const note=(text,kind='',glyph='time')=>`<div data-id="state-${id}" class="state ${kind}">${icon(glyph)}${text}</div>`;
  if(c.closing)return note('Sent · waiting for closure');
  if(c.fix)return note('Fix requested','problem','session');
  if(c.busy)return note(c.busy);
  if(c.stage==='work'){
    if(c.tests==='failed')return note('Tests failed','problem','close');
    if(c===practice&&c.tests==='running')return button('tests-'+id,'Check tests'+icon('next'),'action','data-test-result');
    return '';
  }
  if(needs(c)){
    if(!c.checks.length)return button('request-'+id,'Get checklist'+icon('next'),'action','data-request');
    return button('signoff-'+id,`<span>Sign off</span><span>${destination(c)}</span>${icon('down')}`,'action',`data-open aria-expanded="${c.open}"`)+(c.open?review(c):'');
  }
  if(c.stage==='pending'){
    if(c===practice)return button('pending-'+id,c.reason+icon('next'),'action','data-deployment');
    if(c.buildable)return button('select-'+id,`<i class="tick">${icon('check')}</i>Ready to build`,'action pick',`data-pick aria-pressed="${!!c.picked}"`)+(c.picked?`<div class="build"><small>${c.project} · All of main included</small>${button('build-'+id,'Build this one','primary','data-build')}</div>`:'');
    return button('pending-'+id,`<span>${icon('time')}${c.reason}</span>${icon('next')}`,'action explain','data-detail="delivery"');
  }
  if(c.stage==='closed')return button('proof-'+id,`<span>${icon('check')}${destination(c)}</span>${icon('next')}`,'action explain','data-detail="delivery"');
  if(c.stage==='delivered')return note('Verified · closing records');
  return '';
}
function card(c){
  const title=`<strong>${c.title}</strong><span class="meta"><span class="project">${c.project}</span><span class="branch">${icon('branch')}<span>${c.branch}</span></span></span>`;
  return `<article class="ticket" data-id="card-${c.id}" data-change="${c.id}">${button('change-'+c.id,title,'summary',`data-detail="change" aria-label="${c.title} · Change details"`)}<div class="links" data-id="links-${c.id}">${link(c,'sessions','session',c.sessions.length,'session')}${link(c,'beads','beads',c.beads.length,'Bead')}${link(c,'spec','doc',0,'OpenSpec')}</div>${action(c)}</article>`;
}
const mainDisplay=matchMedia('(min-width:640px)');
const folded=new Set((root.dataset.folded||'closed').split(' '));
const places=new Map();
function lane(s,rows){
  const arrows=['prev','next'].map(k=>button(k+'-'+s,icon(k),'navbtn',`hidden data-nav="${k}" aria-label="${k==='prev'?'Previous':'Next'} stage"`)).join('');
  const toggle=button('fold-'+s,'','fold-toggle',`hidden data-fold="${s}" aria-controls="stack-${s}"`);
  return `<section class="lane ${rows.some(needs)?'attention':''}" data-id="lane-${s}" data-stage="${s}"><h2 data-id="heading-${s}"><span class="stage-label">${stages[s]}</span><span class="number">${rows.length}</span>${arrows}${toggle}</h2><div class="stack" tabindex="0" aria-label="${stages[s]}" id="stack-${s}" data-id="list-${s}"><div class="pile">${rows.map(card).join('')}</div></div></section>`;
}
// Keep the card under the header in place, even when the other cards rewrap.
function rememberPlaces(){
  for(const list of $$('.stack:not([hidden])',board)){
    const top=list.scrollTop;
    const card=top ? $$('.ticket',list).find(el=>el.offsetTop+el.offsetHeight>top+48) : null;
    places.set(list.id,{top,id:card?.dataset.id,offset:card?card.offsetTop-top:0});
  }
}
function arrange(){
  const cols=$$('.lane',board),wide=mainDisplay.matches&&cols.length>1;
  board.classList.toggle('foldable',wide);
  const open=cols.filter(col=>!wide||!folded.has(col.dataset.stage));
  // A filter must always reveal its results, without rewriting the full board's layout.
  if(!open.length&&cols.length)open.push(cols[0]);
  for(const col of cols){
    const s=col.dataset.stage,bar=!open.includes(col),toggle=$('[data-fold]',col);
    col.classList.toggle('folded',bar);
    $('.stack',col).hidden=bar;
    toggle.hidden=!wide||(!bar&&open.length===1);
    toggle.setAttribute('aria-expanded',String(!bar));
    toggle.setAttribute('aria-label',(bar?'Expand ':'Collapse ')+stages[s]+' · '+$('.number',col).textContent);
    toggle.innerHTML=icon(bar?'unfold':'fold');
  }
  depth();
  for(const list of $$('.stack:not([hidden])',board)){
    const place=places.get(list.id);if(!place)continue;
    const card=place.id&&byId(place.id);
    list.scrollTop=card&&list.contains(card)?card.offsetTop-place.offset:place.top;
    list.classList.toggle('scrolled',list.scrollTop>1);
  }
}
function toggleLane(s){
  const wasBar=byId('lane-'+s).classList.contains('folded');
  const before=$$('.lane',board).map(col=>[col,col.getBoundingClientRect().left]);
  rememberPlaces();
  if(wasBar){
    for(const col of $$('.lane:not(.folded)',board))folded.delete(col.dataset.stage);
    folded.delete(s);
  }else folded.add(s);
  arrange();
  // Animate after measuring at the final widths, not through intermediate card layouts.
  for(const [col,x] of before){
    const dx=x-col.getBoundingClientRect().left;
    if(dx||col.dataset.stage===s)animate(col,[{transform:'translateX('+dx+'px)',opacity:col.dataset.stage===s ? .35 : 1},{transform:'none',opacity:1}]);
  }
}
mainDisplay.addEventListener('change',()=>{if(!board.hidden){rememberPlaces();arrange()}});
function arrows(){
  const columns=$$('.lane'),box=board.getBoundingClientRect();
  if(board.classList.contains('foldable')){for(const b of $$('[data-nav]',board))b.hidden=true;return}
  const visible=columns.filter(col=>{const r=col.getBoundingClientRect();return (r.left+r.right)/2>box.left&&(r.left+r.right)/2<box.right});
  for(const col of columns){
    $('[data-nav="prev"]',col).hidden=col!==visible[0]||col===columns[0];
    $('[data-nav="next"]',col).hidden=col!==visible.at(-1)||col===columns.at(-1);
  }
}
board.addEventListener('scroll',arrows,{passive:true});
function depth(){
  arrows();
  for(const col of $$('.lane:not(.folded)')){
    const pile=$('.pile',col),list=$('.stack',col);
    col.style.setProperty('--depth',Math.min(col.clientHeight,pile.offsetHeight+56)+'px');
    const room=col.clientHeight-48-parseFloat(getComputedStyle(list).paddingBottom);
    list.classList.toggle('fits',pile.offsetHeight<=room);
    list.classList.toggle('scrolled',list.scrollTop>1);
  }
}
function jump(stage,smooth=true){
  const col=byId('lane-'+stage);if(!col)return;
  board.scrollTo({left:col.offsetLeft-parseFloat(getComputedStyle(board).paddingLeft),behavior:smooth?motion():'instant'});
}
function render(stage){
  if(board.hidden)return;
  const previous=board.scrollLeft;
  rememberPlaces();
  for(const k of ['open','needs','closed'])byId('filter-'+k).setAttribute('aria-pressed',scope===k);
  const matches=items.filter(c=>(!project||c.project===project)&&(!query||[c.title,c.project,c.branch,c.spec,where(c),c.reason,...c.sessions,...c.beads.flatMap(b=>[b.label,b.key])].join(' ').toLowerCase().includes(query)));
  $('#count').textContent=matches.filter(needs).length;
  const filter=byId('filter-project');$('span',filter).textContent=project||'All projects';filter.setAttribute('aria-pressed',!!project);
  const rows=matches.filter(c=>scope==='needs'?needs(c):scope==='closed'?c.stage==='closed':true);
  const empty=scope==='needs'&&!query?'Nothing needs you':'No matching changes';
  const html=Object.keys(stages).map(s=>{
    const group=rows.filter(c=>c.stage===s);
    if(!group.length)return '';
    return lane(s,group);
  }).join('');
  board.innerHTML=html||`<div class="blank" data-id="empty"><h2>${empty}</h2>${button('reset','Show all changes','textbtn')}</div>`;
  $$('.stack').forEach(el=>{el.onscroll=()=>el.classList.toggle('scrolled',el.scrollTop>1)});
  arrange();board.scrollLeft=stage?0:previous;if(stage)jump(stage,false);arrows();
}
function animate(el,frames,time=240){if(el&&!reduced.matches)el.animate(frames,{duration:time,easing:'cubic-bezier(.2,0,0,1)'})}
function replace(c,expand=false){
  const el=byId('card-'+c.id);if(board.hidden||!el)return;
  const list=el.closest('.stack'),y=list.scrollTop,before=el.offsetHeight;
  const focus=el.contains(document.activeElement)?document.activeElement.dataset.id:null;
  el.innerHTML=card(c).split(/<article[^>]*>/)[1].replace(/<\/article>$/,'');
  const after=el.offsetHeight;list.scrollTop=y;depth();
  if(expand){
    el.style.overflow='clip';animate(el,[{height:before+'px'},{height:after+'px'}]);
    if(c.open){animate($('.review',el),[{opacity:0},{opacity:1}]);list.scrollTo({top:el.offsetTop-48,behavior:motion()})}
  }
  if(focus)byId(focus)?.focus({preventScroll:true});
}
function notice(text,link='',go){
  if(board.hidden)return;
  clearTimeout(noticeTimer);statusBox.hidden=false;statusBox.textContent=text;
  if(link){statusBox.insertAdjacentHTML('beforeend',button('notice-link',link));byId('notice-link').onclick=()=>{statusBox.hidden=true;go()}}
  noticeTimer=setTimeout(()=>statusBox.hidden=true,4200);
}
function reset(){scope='open';project='';query='';$('.searchbox')?.remove();byId('search').setAttribute('aria-expanded','false');render('work')}
function showCard(c){
  if(board.hidden)return;
  if(mainDisplay.matches&&c.stage!=='closed')folded.delete(c.stage);
  project='';if(query)reset();scope=c.stage==='closed'?'closed':'open';render(c.stage);
  const el=byId('card-'+c.id);el?.scrollIntoView({block:'nearest',inline:'nearest',behavior:motion()});
  animate(el,[{opacity:.28,transform:'translateY(12px)'},{opacity:1,transform:'none'}]);
}
function submit(c){
  if(c.sending||!needs(c)||!c.checks.some(r=>r.mark))return;
  c.failed=false;c.sending=true;replace(c);
  setTimeout(()=>{
    c.sending=false;const fix=c.checks.some(r=>r.mark==='bad');
    c.checks=c.checks.filter(r=>r.mark!=='ok');c.fix=fix;c.open=false;
    if(fix){render();notice('Fix requested · '+c.title,'In progress',()=>showCard(c));return}
    if(c.checks.length){render();notice(`Sent · ${c.checks.length} left to try`);return}
    // Model the owner's reply first and a separate verified close from the session later.
    c.review='accepted';c.closing=true;render();notice('Sent · waiting for the session to close it');
    setTimeout(()=>{
      const el=byId('card-'+c.id);animate(el,[{opacity:1,transform:'none'},{opacity:0,transform:'translateX(25px)'}]);
      setTimeout(()=>{c.closing=false;finishRecords(c);render();notice('Signed off · '+c.title,'View closed',()=>showCard(c))},reduced.matches?0:220);
    },1200);
  },520);
}
function finishRecords(c){
  if(delivered(c)&&['accepted','not required'].includes(c.review)){
    c.beads.forEach(b=>b.done=true);
    c.archived=true;
  }
}
// These buttons read simulated evidence. They do not run tests or publish anything.
function checkPractice(c,tests){
  if(c!==practice||c.busy||(tests?c.tests!=='running':c.stage!=='pending'))return;
  c.busy=tests?'Checking test results…':'Checking TestFlight…';replace(c);
  setTimeout(()=>{
    if(tests)c.tests='passed';
    else {
      const t=c.targets[0];t.seen=t.want;
      t.detail='The beta group can now download build 150 with the export change.';
    }
    c.busy='';
    showCard(c);
  },650);
}
function build(c){
  if(!c.buildable||!c.picked||c.busy)return;
  const t=c.targets[0];c.busy='Building the APK…';replace(c);
  setTimeout(()=>{c.busy='Built · checking the phone…';replace(c)},1400);
  setTimeout(()=>{
    t.seen=t.want;t.detail='The Fold8 reports version 158 after installation.';c.busy='';c.buildable=false;
    showCard(c);notice('Deployed to the Fold8','Sign off',()=>{c.open=true;showCard(c)});
  },3200);
}
function request(c){
  if(!needs(c)||c.busy||!c.request)return;
  c.busy='Getting checks from the session…';replace(c);
  setTimeout(()=>{c.checks=c.request.map(([label,tip],i)=>({label,tip,i,note:'',mark:''}));c.open=true;c.busy='';replace(c,true)},550);
}
function refresh(c){
  if(c.busy||!c.refresh)return;
  dismiss();c.busy='Checking the run log…';replace(c);
  setTimeout(()=>{
    const t=c.targets[0];t.seen=t.want;t.detail=c.refresh;c.refresh='';c.reason='';c.busy='';
    finishRecords(c);render();notice('Backup verified · closed','View proof',()=>sheet('delivery',c));
  },850);
}
function evidence(c){
  const count=c.targets.filter(confirmed).length;
  if(!ready(c)){
    const reason=c.fix?'Fix requested. The updated change must pass tests and be deployed again.':c.tests==='failed'?'Tests failed. Waiting for a fix.':!c.landed?'Not landed yet.':c.tests==='running'?'Landed. Tests are still running.':'No passing test result for the landed change.';
    return `<h3>In progress</h3><p class="follow">${reason}</p>`;
  }
  const state=delivered(c)?'Deployment verified':!c.targets.length?'Destination unknown':count?count+' of '+c.targets.length+' destinations verified':c.targets.some(t=>!t.seen)?'Deployment unverified':'Not deployed';
  const detail=c.targets.map((t,i)=>entry('target-'+c.id+i,confirmed(t)?'check':'time',t.name+' · '+t.want,t.detail,'',confirmed(t)?'done':'')).join('');
  let next=c.next;
  if(c.buildable)next='Build, install and check the version on the Fold8.';
  if(delivered(c))next=c.review==='not required'?'No sign-off required. The automated checks passed and the change was closed.':c.review==='accepted'?'Signed off.':c.checks.length?'Ready for your sign-off on the card.':'Get the missing checklist from the linked session on the card.';
  return `<h3>${state}</h3>${detail}<p class="follow">${next||''}</p>${c.refresh?button('refresh-'+c.id,'Check run log','primary','data-refresh'):''}`;
}
// Detail sheets leave the board and any draft answers in place.
function entry(id,ico,title,line='',attrs='',cls=''){
  const content=icon(ico)+`<span><b>${title}</b>${line?`<small>${line}</small>`:''}</span>`;
  return attrs?button(id,content+icon('next'),'entry '+cls,attrs):`<div class="entry ${cls}" data-id="${id}">${content}</div>`;
}
function sheet(kind,c,index){
  if(overlay.hidden)returnFocus=document.activeElement;
  let title,sub=c?.title||'',content='',back='';
  if(kind==='projects'){
    title='All projects';content=['',...new Set(items.map(t=>t.project))].map((p,i)=>button('project-'+i,`<span>${p||'All projects'}</span>${p===project?icon('check'):''}`,'entry current',`data-project="${p}"`)).join('');
  }else if(kind==='change'){
    title=c.title;sub=c.project+' · '+c.branch;
    content=`<p>${c.summary}</p>${evidence(c)}`+
      entry('details-spec','doc',c.spec,'OpenSpec','data-detail="spec"')+entry('details-sessions','session','Sessions',c.sessions.join(' · '),'data-detail="sessions"')+entry('details-beads','beads','Beads',c.beads.map(b=>b.key).join(' · '),'data-detail="beads"');
  }else if(kind==='delivery'){
    title='Deployment';content=evidence(c);
  }else if(kind==='sessions'){
    title='Sessions';content=c.sessions.map((t,i)=>entry('session-'+c.id+i,'session',t,i===0?'Main session':'Linked session',`data-detail="chat" data-index="${i}"`)).join('');
  }else if(kind==='chat'){
    title=c.sessions[index];sub='Session · '+c.project;back='sessions';
    content=`<h3>${c.title}</h3><p>${c.summary}</p><p class="info">${index===0?'Tracking this change':'Linked to this change'} · ${c.stage==='closed'?'Closed':stages[c.stage]}</p>`;
  }else if(kind==='beads'){
    title='Beads';content=c.beads.map((b,i)=>entry('bead-'+b.key,b.done?'check':'beads',b.label,`${b.key} · ${b.done?'Closed':'Open'}`,`data-detail="issue" data-index="${i}"`,b.done?'done':'')).join('');
  }else if(kind==='issue'){
    const b=c.beads[index];title=b.key;sub=c.project;back='beads';content=`<h3>${b.label}</h3><p>${b.done?'Closed':'Open'} · ${c.title}</p><p>${c.summary}</p>`+entry('issue-spec','doc',c.spec,'OpenSpec','data-detail="spec"');
  }else if(kind==='spec'){
    title='OpenSpec';content=`<div class="slug">${c.spec}</div><p>${c.summary}</p><h3>Tasks</h3>`+c.beads.map(b=>entry('task-'+b.key,b.done?'check':'beads',b.label,b.done?'Done':'Open')).join('');
  }
  overlay.innerHTML=`<section class="sheet" role="dialog" aria-modal="true" aria-labelledby="heading" data-id="sheet-${kind}" data-change="${c?.id||''}"><header><h2 id="heading">${title}${button('dismiss',icon('close'),'plain','aria-label="Close"')}</h2>${sub?`<div class="info">${sub}</div>`:''}</header>${content}${back?button('back',icon('prev')+(back==='beads'?'Beads':'Sessions'),'textbtn',`data-detail="${back}"`):''}</section>`;
  overlay.hidden=false;for(const el of [board,$('main>header'),$('.tabs')])el.inert=true;
  const dialog=$('.sheet');dialog.classList.toggle('fits',dialog.scrollHeight<=dialog.clientHeight);
  if(document.activeElement!==document.body)byId('dismiss').focus({preventScroll:true});
}
function dismiss(){overlay.hidden=true;overlay.replaceChildren();for(const el of [board,$('main>header'),$('.tabs')])el.inert=false;returnFocus?.focus({preventScroll:true})}
function searchBox(){
  const box=$('.searchbox');byId('search').setAttribute('aria-expanded',!box);
  if(box){box.remove();query='';render();return}
  $('main>header').insertAdjacentHTML('beforeend',`<div class="searchbox"><input type="text" data-id="query" aria-label="Search changes, issues or destinations" placeholder="Search changes, issues or destinations" maxlength="200">${button('clear',icon('close'),'plain','aria-label="Clear search"')}</div>`);
  byId('query').focus();depth();
}
function clicked(e){
  if(e.target===overlay){dismiss();return}
  const b=e.target.closest('button');if(!b||b.disabled||b.hasAttribute('data-as-is'))return;
  const {id,detail,index,mark}=b.dataset;
  const c=items.find(t=>t.id===b.closest('[data-change]')?.dataset.change);
  if(b.dataset.fold){toggleLane(b.dataset.fold);return}
  if(b.dataset.nav){board.scrollBy({left:(b.dataset.nav==='prev'?-1:1)*($('.lane').offsetWidth+12),behavior:motion()});return}
  if(detail){sheet(detail,c,+index);return}
  if(id==='dismiss'){dismiss();return}
  if(id==='filter-project'){sheet('projects');return}
  if(b.hasAttribute('data-project')){project=b.dataset.project;dismiss();render('first');return}
  if(id.startsWith('filter-')){scope=id.slice(7);render(scope==='open'?'work':'first');return}
  if(id==='changes'||id==='reset'){reset();return}
  if(id==='search'){searchBox();return}
  if(id==='clear'){if(query){query='';byId('query').value='';byId('query').focus();render('first')}else searchBox();return}
  if(!c||c.sending)return;
  if(mark){let r=c.checks.find(v=>v.i===+index);r.mark=r.mark===mark?'':mark;c.failed=false;replace(c);return}
  if(b.hasAttribute('data-open')){if(!needs(c))return;c.open=!c.open;replace(c,true);return}
  if(b.hasAttribute('data-send')){submit(c);return}
  if(b.hasAttribute('data-test-result')||b.hasAttribute('data-deployment')){checkPractice(c,b.hasAttribute('data-test-result'));return}
  if(b.hasAttribute('data-request')){request(c);return}
  if(b.hasAttribute('data-refresh')){refresh(c);return}
  if(b.hasAttribute('data-pick')){c.picked=!c.picked;replace(c,true);return}
  if(b.hasAttribute('data-build'))build(c);
}
root.addEventListener('click',clicked);
// Keep the field above the Android IME. Desktop preview reserves the same space.
function keyboard(){
  const el=document.activeElement,editing=el?.matches('input,textarea');
  const preview=editing&&matchMedia('(pointer:fine)').matches;
  root.classList.toggle('editing',!!editing);root.classList.toggle('preview-keys',!!preview);
  $('.keys')?.remove();
  if(preview){
    const keys=['qwertyuiop','asdfghjkl','zxcvbnm'].map(row=>'<div>'+[...row].map(k=>'<i>'+k+'</i>').join('')+'</div>').join('');
    root.insertAdjacentHTML('beforeend','<div class="keys" data-as-is="System keyboard" aria-hidden="true">'+keys+'<div><i>123</i><i>,</i><i class="space">English</i><i>.</i><i>↵</i></div></div>');
  }
  depth();
  if(editing)requestAnimationFrame(()=>el.scrollIntoView({block:'nearest',inline:'nearest'}));
}
root.addEventListener('focusin',e=>{if(e.target.matches('input,textarea'))keyboard()});
root.addEventListener('focusout',e=>{if(e.target.matches('input,textarea'))requestAnimationFrame(keyboard)});
root.addEventListener('input',({target:t})=>{
  if(t.dataset.id==='query'){query=t.value.trim().toLowerCase();render('first')}
  if(board.contains(t)&&t.matches('textarea[data-index]')){
    const c=items.find(c=>c.id===t.closest('[data-change]').dataset.change);
    c.checks.find(r=>r.i===+t.dataset.index).note=t.value;
  }
});
document.addEventListener('keydown',e=>{
  if(e.key==='Escape'){if(!overlay.hidden)dismiss();else if($('.searchbox'))searchBox();return}
  if(board.hidden||!overlay.hidden||/INPUT|TEXTAREA/.test(e.target.tagName)||!['ArrowLeft','ArrowRight'].includes(e.key))return;
  e.preventDefault();board.scrollBy({left:(e.key==='ArrowLeft'?-1:1)*(($('.lane')?.clientWidth||0)+12),behavior:motion()});
});
// Touch and trackpad have native two-axis scrolling. Also support pulling the board with a mouse.
let drag;
board.addEventListener('pointerdown',e=>{if(e.pointerType==='mouse'&&!e.button&&!e.target.closest('textarea'))drag={x:e.clientX,at:board.scrollLeft}});
board.addEventListener('pointermove',e=>{
  if(!drag||!e.buttons)return;const dx=e.clientX-drag.x;
  if(!drag.active&&Math.abs(dx)<6)return;
  drag.active=true;board.classList.add('drag');board.setPointerCapture(e.pointerId);board.scrollLeft=drag.at-dx;
});
function release(){
  if(drag?.active){const w=($('.lane')?.offsetWidth||0)+12;const at=board.scrollLeft;const n=Math.abs(drag.at-at)>w*.18?Math.round(drag.at/w)+Math.sign(at-drag.at):Math.round(at/w);board.classList.remove('drag');board.scrollTo({left:n*w,behavior:motion()})}
  drag=null;
}
window.addEventListener('pointerup',release);window.addEventListener('pointercancel',release);
window.addEventListener('resize',depth);document.fonts.ready.then(depth);
render(['fold','focus','progress'].includes(view)?'work':['pending','proof'].includes(view)?'pending':'delivered');
if(view==='sessions')sheet('sessions',service);
if(view==='proof')sheet('delivery',mixed);
if(view==='script')sheet('delivery',cleanup);
