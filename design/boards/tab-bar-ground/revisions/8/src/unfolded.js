// The list beside it has a header and a place of its own.
{const side=q('.left'),list=q('.list',side),pill=q('.pk-pill',side),mark=q('.pk-mark',side);const lift=()=>all('.pk-pill,.pk-round',side).forEach(e=>e.dataset.lifted=list.scrollTop>2),begin=y=>{list.scrollTop=y;lift()};list.addEventListener('scroll',lift);const V={now:3,scroll:0};
LIST}
const grip=q('.grip');let from;grip.onpointerdown=e=>{grip.setPointerCapture(e.pointerId);from=e.clientX-q('.left').offsetWidth;grip.classList.add('held')};grip.onpointermove=e=>{if(from!==undefined)scr.style.setProperty('--list',Math.max(240,Math.min(innerWidth-80-400,e.clientX-from))+'px')};grip.onpointerup=grip.onpointercancel=()=>{from=undefined;grip.classList.remove('held')};
q('[data-id=research-list-button]').onclick=()=>{const hide=q('.left').hidden=!q('.left').hidden;scr.style.setProperty('--list',hide?'0px':'320px');grip.hidden=hide};
