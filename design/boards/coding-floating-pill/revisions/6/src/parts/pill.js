// NEW. The pill of Sessions and Changes: PiPlacePill with the switch in the place of the title. One project for both views.
let seenChanges=false;
window.chosenProject=()=>project;
const SCOPES=[['open','All'],['needs','Needs you'],['closed','Closed']];
const inSessions=()=>!!window.Sessions?.open();
const projectNames=()=>{const seen=window.Sessions?Sessions.names():[];return [...new Set([...seen,...items.map(c=>c.project)])]};
const projectSeg=(project=window.chosenProject())=>`<button class="seg drop project ${project?'named':''}" data-id="pick-project" aria-haspopup="menu" aria-pressed="${!!project}" aria-label="Project: ${project||'all'}"><span>${project||'Project'}</span>${icon('down')}</button>`;
const needBadge=(n=needed)=>n?`<b class="need">${n}</b>`:'';
function statusSeg(key=scope,n=needed){
  const word=key==='open'?'Status':SCOPES.find(s=>s[0]===key)[1];
  return `<button class="seg drop" data-id="pick-status" aria-haspopup="menu" aria-pressed="${key!=='open'}" aria-label="Status: ${key==='open'?'all':word}, ${n} need you"><span>${word}</span>${key==='closed'?'':needBadge(n)}${icon('down')}</button>`;
}
// Where Project and Status do not fit: both in one menu. One choice shows its name, two show how many there are.
function filterSeg(){
  const on=[project,scope!=='open'&&SCOPES.find(s=>s[0]===scope)[1]].filter(Boolean),word=on.length===2?'2 filters':on[0]||'Filter';
  return `<button class="seg drop project ${on.length===1?'named':''}" data-id="pick-filter" aria-haspopup="menu" aria-pressed="${!!on.length}" aria-label="Filter: ${on.join(', ')||'none'}"><span>${word}</span>${icon('down')}</button>`;
}
function drawPill(){
  const pill=$('.pill'),list=inSessions(),slot=$('.slot');
  root.classList.toggle('moved',list&&$('.sessionlist')?.scrollTop>2);
  if(slot){slot.innerHTML=projectSeg();pill.innerHTML='';return}
  if(!list&&window.Sessions)seenChanges=true;
  const side=(id,text,on,dot='')=>`<button class="seg" data-id="${id}" aria-pressed="${on}"><span>${text}</span>${dot}</button>`;
  const views=side('sessions','Sessions',list)+side('changes','Changes',!list,list&&!seenChanges?'<i class="fresh" role="img" aria-label="New"></i>':'')+'<span class="hair"></span>'+'';
  if(list){pill.innerHTML=views+projectSeg();return}
  // Decided with the longest status and a count, not with what is chosen: a choice never changes the form. A long project gives way.
  pill.innerHTML=views+projectSeg('')+statusSeg('needs',Math.max(needed,6));
  pill.innerHTML=views+(pill.scrollWidth>pill.clientWidth+1?filterSeg():projectSeg()+statusSeg());
}
function closeMenu(){$('.veil')?.remove();$('.menu')?.remove()}
// The status stands in a PiSeg at the top, as in the list's own View menu.
function menuRows(kind){
  const status=kind==='filter'?`<div class="status-seg" role="group" aria-label="Status">${SCOPES.map(([v,t])=>`<button data-kind="status" data-value="${v}" data-id="status-${v}" aria-pressed="${v===scope}"><span>${t}</span>${v==='needs'?needBadge():''}</button>`).join('')}</div>`:'';
  if(kind==='status')return SCOPES.map(([v,t])=>`<button role="menuitemradio" data-kind="status" data-value="${v}" data-id="status-${v}" aria-checked="${v===scope}"><span>${t}</span>${v==='needs'?needBadge():''}${v===scope?icon('check'):''}</button>`).join('');
  return status+[['','All projects'],...projectNames().map(n=>[n,n])].map(([v,t],i)=>(i===1?'<hr>':'')+`<button role="menuitemradio" data-kind="project" data-value="${v}" data-id="menu-${v||'all'}" aria-checked="${v===project}"><span>${t}</span>${v===project?icon('check'):''}</button>`).join('');
}
function openMenu(kind){
  const from=byId('pick-'+kind).getBoundingClientRect();
  root.insertAdjacentHTML('beforeend',`<div class="veil"></div><div class="menu of-${kind}" role="menu" data-id="menu-${kind}">${menuRows(kind)}</div>`);
  const menu=$('.menu'),top=from.bottom+8;
  menu.style.top=top+'px';menu.style.left=Math.max(8,Math.min(from.left,innerWidth-menu.offsetWidth-8))+'px';
  menu.style.maxHeight=innerHeight-top-8-parseFloat(getComputedStyle($('.nav')).height)+'px';
  const edges=()=>{menu.classList.toggle('above',menu.scrollTop>1);menu.classList.toggle('below',menu.scrollTop+menu.clientHeight<menu.scrollHeight-1)};menu.onscroll=edges;
  if(project)$('[aria-checked=true]',menu)?.scrollIntoView({block:'nearest'});edges();
}
window.addEventListener('click',e=>{
  const row=e.target.closest('.menu button'),pick=e.target.closest(".drop");
  if($('.menu')){
    e.stopPropagation();
    // Filter stays open, so that both can be set; a tap beside it closes it.
    const stays=row&&$('.menu.of-filter'),at=$('.menu').scrollTop;
    if(!stays){if(!row&&e.target.closest('.menu'))return;closeMenu();if(!row)return}
    if(row.dataset.kind==='project')project=row.dataset.value;else scope=row.dataset.value;
    if(inSessions()){Sessions.choose();drawPill()}else render(scope==='open'?'delivered':'first');
    if(stays){const m=$('.menu');m.innerHTML=menuRows('filter');m.scrollTop=at}
  }else if(pick){e.stopPropagation();openMenu(pick.dataset.id.slice(5))}
},true);
window.addEventListener('keydown',e=>{if(e.key==='Escape'&&$('.menu')){e.stopPropagation();closeMenu()}},true);
window.addEventListener('scroll',e=>{if(e.target.classList?.contains('sessionlist'))root.classList.toggle('moved',e.target.scrollTop>2)},true);
window.addEventListener('resize',()=>{closeMenu();drawPill()});document.fonts.ready.then(()=>drawPill());
