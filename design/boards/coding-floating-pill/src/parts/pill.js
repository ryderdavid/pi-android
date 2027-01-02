// NEW. The pill of Sessions and Changes: PiPlacePill with the switch in the place of the title. One project for both views.
let seenChanges=false;
const SCOPES=[['open','All'],['needs','Needs you'],['closed','Closed']];
const inSessions=()=>!!window.Sessions?.open();
const projectNames=()=>{const seen=window.Sessions?Sessions.names():[];return [...new Set([...seen,...items.map(c=>c.project)])]};
const projectSeg=()=>`<button class="seg drop project ${project?'named':''}" data-id="pick-project" aria-haspopup="menu" aria-pressed="${!!project}" aria-label="Project: ${project||'all'}"><span>${project||'Project'}</span>${icon('down')}</button>`;
function drawPill(){
  const pill=$('.pill'),list=inSessions(),slot=$('.slot');
  root.classList.toggle('moved',list&&$('.sessionlist')?.scrollTop>2);
  if(slot){slot.innerHTML=projectSeg();pill.innerHTML='';return}
  if(!list&&window.Sessions)seenChanges=true;
  const side=(id,text,on,dot='')=>`<button class="seg" data-id="${id}" aria-pressed="${on}"><span>${text}</span>${dot}</button>`;
  const word=scope==='open'?'Status':SCOPES.find(s=>s[0]===scope)[1];
  pill.innerHTML=side('sessions','Sessions',list)+side('changes','Changes',!list,list&&!seenChanges?'<i class="fresh" role="img" aria-label="New"></i>':'')+'<span class="hair"></span>'+projectSeg()
    +(list?'':`<button class="seg drop" data-id="pick-status" aria-haspopup="menu" aria-pressed="${scope!=='open'}" aria-label="Status: ${word}, ${needed} need you"><span class="status-word">${word}</span>${needed&&scope!=='closed'?`<b class="need">${needed}</b>`:icon('status').replace('<svg','<svg class="status-icon"')}${icon('down')}</button>`);
  pill.classList.remove('tight');
  if(pill.scrollWidth>pill.clientWidth+1)pill.classList.add('tight');
}
function closeMenu(){$('.veil')?.remove();$('.menu')?.remove()}
function openMenu(kind){
  const from=byId('pick-'+kind).getBoundingClientRect(),now=kind==='project'?project:scope;
  const rows=kind==='project'?[['','All projects'],...projectNames().map(n=>[n,n])]:SCOPES;
  root.insertAdjacentHTML('beforeend',`<div class="veil"></div><div class="menu" role="menu" data-id="menu-${kind}">${rows.map(([v,t],i)=>(kind==='project'&&i===1?'<hr>':'')+`<button role="menuitemradio" data-kind="${kind}" data-value="${v}" data-id="menu-${v||'all'}" aria-checked="${v===now}"><span>${t}</span>${v==='needs'&&needed?`<small>${needed}</small>`:''}${v===now?icon('check'):''}</button>`).join('')}</div>`);
  const menu=$('.menu'),top=from.bottom+8;
  menu.style.top=top+'px';menu.style.left=Math.max(8,Math.min(from.left,innerWidth-menu.offsetWidth-8))+'px';
  menu.style.maxHeight=innerHeight-top-8-parseFloat(getComputedStyle($('.nav')).height)+'px';
  $('[aria-checked=true]',menu)?.scrollIntoView({block:'nearest'});
}
window.addEventListener('click',e=>{
  const row=e.target.closest('.menu button'),pick=e.target.closest(".drop");
  if($('.menu')){
    e.stopPropagation();closeMenu();if(!row)return;
    if(row.dataset.kind==='project')project=row.dataset.value;else scope=row.dataset.value;
    if(inSessions()){Sessions.choose();drawPill()}else render(scope==='open'?'delivered':'first');
  }else if(pick){e.stopPropagation();openMenu(pick.dataset.id.slice(5))}
},true);
window.addEventListener('keydown',e=>{if(e.key==='Escape'&&$('.menu')){e.stopPropagation();closeMenu()}},true);
window.addEventListener('scroll',e=>{if(e.target.classList?.contains('sessionlist'))root.classList.toggle('moved',e.target.scrollTop>2)},true);
window.addEventListener('resize',()=>{closeMenu();drawPill()});document.fonts.ready.then(()=>drawPill());
