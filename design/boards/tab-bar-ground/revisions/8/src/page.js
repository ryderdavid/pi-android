const q=(s,e=document)=>e.querySelector(s),all=(s,e=document)=>[...e.querySelectorAll(s)],scr=q('.scr'),page=q('.page'),list=q('.list'),mark=q('.pk-mark'),pill=q('.pk-pill'),field=q('.pk-box input');
const I=n=>'<svg viewBox="0 0 24 24" aria-hidden="true">'+n+'</svg>',safe=t=>t.replace(/[&<>"]/g,c=>'&#'+c.charCodeAt(0)+';');
let quiet;const note=(t,undo)=>{q('.note')?.remove();page.insertAdjacentHTML('beforeend','<div class="note" role="status" data-id="note"><span>'+t+'</span>'+(undo?'<button>Undo</button>':'')+'</div>');if(undo)q('.note button').onclick=()=>{undo();q('.note').remove()};clearTimeout(quiet);quiet=setTimeout(()=>q('.note')?.remove(),undo?6000:2200)};
const lift=()=>{const on=list.scrollTop>2;all('.pk-pill,.pk-round').forEach(e=>e.dataset.lifted=on)};list.addEventListener('scroll',lift);
const home=q('.pk-tabs').dataset.selected;document.addEventListener('kit:tab',e=>{note('Opens '+e.detail[0].toUpperCase()+e.detail.slice(1)+', as today');e.target.dataset.selected=home});
const begin=y=>{list.scrollTop=y;lift()};
