/* A page that he watches being written (openspec graphics-library D16, D17). The app says pi.grow(text, ended) with all that is written so far; once ended, the text has its script, and may come again with corrections. Answers 'again' when only loading the page anew will do. */
(()=>{const calm=matchMedia('(prefers-reduced-motion:reduce)').matches,SHAPE=/^(path|rect|circle|line|ellipse|polygon|polyline|use|text|image)$/;
const tree=h=>{const t=document.createElement('template');t.innerHTML=h;return t.content},split=h=>{const i=h.search(/<script\b/);return i<0?[h,'']:[h.slice(0,i),h.slice(i)]};
/* What is new: lines draw themselves, shapes and words come up. */
const arrive=n=>{if(calm||n.nodeType!==1)return;for(const e of[n,...n.querySelectorAll('*')]){if(e.closest('defs,clipPath,mask,pattern,linearGradient,radialGradient'))continue;
if(SHAPE.test(e.tagName)&&e instanceof SVGElement){const c=getComputedStyle(e);if(e.tagName!=='text'&&c.fill==='none'&&c.stroke!=='none'&&c.strokeDasharray==='none'&&e.getTotalLength){let l=0;try{l=e.getTotalLength()}catch{}if(l>8){e.animate([{strokeDasharray:'0 '+l},{strokeDasharray:l+' 0'}],{duration:Math.min(900,260+l*1.6),easing:'cubic-bezier(.3,0,.1,1)'});continue}}e.animate([{opacity:0},{}],{duration:380,easing:'ease-out'})}
else if(e===n&&!(e instanceof SVGElement)&&e.tagName!=='STYLE')e.animate([{opacity:0,transform:'translateY(8px)'},{}],{duration:420,easing:'cubic-bezier(.2,0,0,1)'})}};
/* Takes over what is new and leaves what stands alone. */
const sync=(a,b)=>{[...b.childNodes].forEach((n,i)=>{const o=a.childNodes[i];if(!o){const c=document.importNode(n,true);a.append(c);arrive(c);return}if(o.nodeName!==n.nodeName){o.replaceWith(document.importNode(n,true));return}
if(n.nodeType===3){if(o.data!==n.data)o.data=n.data;return}if(n.nodeType!==1)return;for(const t of n.attributes)if(o.getAttribute(t.name)!==t.value)o.setAttribute(t.name,t.value);sync(o,n)})};
/* Same form, other values: only what the correction changed is touched, so that what the script moved stays. */
const like=(a,b)=>a.nodeName===b.nodeName&&a.childNodes.length===b.childNodes.length&&[...a.childNodes].every((c,i)=>like(c,b.childNodes[i]));
const patch=(a,o,n)=>{[...n.childNodes].forEach((x,i)=>{const h=a.childNodes[i],w=o.childNodes[i];if(!h||h.nodeName!==x.nodeName)return;if(x.nodeType===3){if(w.data!==x.data)h.data=x.data;return}if(x.nodeType!==1)return;let moved=x.childNodes.length===1&&x.firstChild.nodeType===3&&w.textContent!==x.textContent;
for(const t of x.attributes)if(w.getAttribute(t.name)!==t.value){h.setAttribute(t.name,t.value);moved=true}for(const t of w.attributes)if(!x.hasAttribute(t.name)){h.removeAttribute(t.name);moved=true}if(moved&&!calm&&x.tagName!=='STYLE')h.animate([{opacity:0},{}],{duration:520,easing:'ease-out'});patch(h,w,x)})};
/* Its script runs as if the page had just been loaded. */
const run=code=>{const back=[window,document].map(t=>{const add=t.addEventListener;t.addEventListener=function(n,f,o){if(n!=='load'&&n!=='DOMContentLoaded')return add.call(this,n,f,o);setTimeout(()=>typeof f==='function'?f.call(t,new Event(n)):f?.handleEvent(new Event(n)))};return()=>{delete t.addEventListener}});
try{for(const m of code.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)){const s=document.createElement('script');s.textContent=m[1];document.body.append(s)}}finally{back.forEach(f=>f())}setTimeout(()=>window.pi.guard?.(),200)};
let was=null;window.pi.arrive=arrive;
/* A chart that Research composes (D21) is drawn by its script from the values that are written so far. */
const CHART=/^<script>pi\.chart\(document\.getElementById\('c'\),([\s\S]*)\)<\/script>\s*$/,values=code=>{const m=CHART.exec(code);if(!m)return null;try{return JSON.parse(m[1])}catch{return null}};
window.pi.grow=(text,ended)=>{const b=document.body;document.getElementById('pi-wait')?.remove();const [still,code]=split(text),spec=values(code);
if(spec&&(document.getElementById('c')||!b.querySelector('script'))){sync(b,tree(still));if(was?.code!==code)window.pi.chart(document.getElementById('c'),spec);window.pi.steps=(window.pi.steps||0)+1;was={still,code,ended};if(ended)setTimeout(()=>window.pi.guard?.(),320);return'ok'}
if(!was&&b.querySelector('script'))return'again';
if(was?.ended){if(was.still===still&&was.code===code)return'ok';const o=tree(was.still),n=tree(still);if(was.code!==code||!like(o,n))return'again';patch(b,o,n);was={still,code,ended};return'ok'}
sync(b,tree(still));if(ended&&code)run(code);was={still,code,ended};return'ok'}})();
