// The way back stands where a page has its icon.
mark.innerHTML=I('<path d="m12 19-7-7 7-7M19 12H5"/>');pill.setAttribute('role','button');pill.tabIndex=0;pill.onclick=()=>note('Goes back to the list, as today');
const names=['','Heat pump water heaters, energy.example','Installation manual, maker.example','Garage, in your notes'];
const reading=q('.reading'),end=()=>begin(1e6);
reading.onclick=()=>{const on=reading.getAttribute('aria-expanded')!=='true';reading.setAttribute('aria-expanded',on);q('.reads').hidden=!on};
list.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;if(b.dataset.src)note('Opens '+names[b.dataset.src]);if(b.dataset.id==='research-copy')note('Copied');if(b.dataset.say)ask(b.dataset.say)});
const tb=q('.tb>div');tb.onscroll=()=>tb.parentElement.classList.toggle('end',tb.scrollLeft+tb.clientWidth>=tb.scrollWidth-1);tb.onscroll();
function ask(t){q('.after')?.remove();list.insertAdjacentHTML('beforeend','<div class="ask" style="margin-top:22px"><span>'+safe(t)+'</span></div>');const w=q('#wait').content.firstElementChild.cloneNode(true);list.append(w);field.blur();end();setTimeout(()=>{w.remove();list.insertAdjacentHTML('beforeend','<div class="md"><p>A 50-gallon one needs a clear path for the cold air it blows out. In a one-car garage, leave the side with the outlet free for about three feet, and the room does the rest.</p></div>');end()},2600)}
document.addEventListener('kit:send',e=>ask(e.detail));
const place=()=>V.scroll===undefined?end():begin(V.scroll);place();document.fonts.ready.then(place);
