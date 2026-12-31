const $=(q,r=document)=>r.querySelector(q),scr=$('.scr'),duo=scr.classList.contains('duo'),start=scr.dataset.start;
const MAKERS=[['ChatGPT','openai',['Sol · low','Sol · medium','Astra · medium','Astra · high']],['Claude','claude',['Sonnet · low','Sonnet · medium','Opus · medium','Opus · high']],['Gemini','gemini',['Hydrogen · low','Neon · medium','Carbon · medium','Carbon · high']]];
const LEVELS=[['Quick','Straight answer'],['Standard','Looks it up'],['Deep','Compares several sources'],['Deepest','Keeps digging, tells you when done']];
let fam=1,lvl=2,busy=0,view='home',cur=null,timers=[];
const readOf=rows=>{const n=rows.filter(r=>/\.md$/.test(r[0])).length,p=rows.length-n;return `Read ${p} page${p===1?'':'s'}${n?' and a note':''}`};
const esc=s=>s.replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
const c=n=>`<button class="cite" data-id="cite" data-cite="${n}" aria-label="Source ${n}">${n}</button>`;
const SOURCES=[['globe','Heat pump water heaters','https://energy.example/water/heat-pump','Works between 40 and 90 °F, with 1,000 cubic feet of air around it.'],['file','Installation manual, 50 gallon','https://maker.example/50g/manual.pdf','Below its lowest air temperature it changes to the electric elements.'],['note','Garage','House/Garage.md','Your note from March: 34 °F on the coldest morning in January.']];
const HEAT=`<p><b>Yes, as long as the garage stays above about 40 °F.</b> Below that you still have hot water, but it is made by plain electric heating, and the saving is gone for as long as the cold lasts.${c(1)}${c(2)}</p>
<div class="tbl" data-id="table"><table><tr><th>Garage</th><th>What heats the water</th><th>Power it takes</th></tr><tr><td>Above 40 °F</td><td>Heat pump</td><td>A half to a third</td></tr><tr><td>Below 40 °F</td><td>Electric element</td><td>As much as a plain electric one</td></tr></table></div>
<p>Three things to look at in yours:</p><ol><li><b>Air.</b> It needs about 1,000 cubic feet around it.${c(1)} A one-car garage has more than that.</li><li><b>Cold.</b> It blows out cool, dry air, so the garage gets a little colder in winter.</li><li><b>Water.</b> It takes moisture out of the air, which needs a drain or a small pump.${c(2)}</li></ol>
<p>Your own note says that the garage was down to 34 °F one morning in January.${c(3)} Expect some days on the electric element, and a normal saving for the rest of the year.</p>`;
const HEATREAD=[['energy.example','Heat pump water heaters'],['maker.example','Installation manual, 50 gallon'],['other-maker.example','Lowest air temperatures'],['forum.example','Two winters in an unheated garage'],['House/Garage.md','Your note from March']];
const DEEPER=`<p><b>The 40 °F holds, but it differs from maker to maker.</b> In the five manuals I read, the heat pump stops somewhere between 37 and 45 °F.${c(2)}</p><p>At 34 °F, all of them would use the electric element for that morning. A duct that brings in air from the house avoids it, and cools the house a little instead.</p>`;
const SECOND=`<p><b>I agree about the 40 °F.</b> One thing I would add is noise: the fan and the compressor run for hours at a time, so look at which room is on the other side of that wall.</p><p>I would also check the height. Many of these are taller than the tank they replace.${c(2)}</p>`;
const GROUPS=[['Pinned',[['Which eyepiece for the small telescope?','','The 10 mm gives 80 times. The 6 mm only on steady nights.'],['Flying with spare batteries','','In the cabin, under 100 Wh each, with the contacts covered.']]],
['Today',[['A quiet dishwasher for an open kitchen','now',null],['Heat pump water heater in a cold garage','12m','Yes, above about 40 °F. Below that it heats like a plain electric one.'],['What did we decide about the fence?','3h','Cedar, six feet high, after the last frost. From your notes.']]],
['This week',[['How long does opened olive oil keep?','1d','Best within about three months, dark and cool.'],['Why does the sky turn green before some storms?','2d','Not settled. Low red sunlight through a deep, wet cloud fits best.'],['A paper on screens and sleep in plain words, with what the authors say it does not show','3d','A small study. It shows a delay in falling asleep, not worse sleep.'],['Sync or backup?','4d','Sync copies your mistakes too. A backup still has yesterday.'],['Can the old router do Wi-Fi 6?','5d','No. It is a Wi-Fi 5 router, and an update can’t change that.'],['What is a curate’s egg?','6d','Something bad that is politely called good in parts.']]]];
const gone=new Set();
function list(){let n=0;$('#rows').innerHTML=GROUPS.map(([g,rows])=>{const h=rows.filter(r=>!gone.has(r[0]));return h.length?`<div class="grp">${g}</div><div class="card">`+h.map(([t,a,s])=>`<div class="r${duo&&cur===t?' now':''}" data-id="row-${++n}" data-label="${esc(t)}"><button class="go" data-row="${esc(t)}"><span class="l1"><b>${esc(t)}</b><time>${a}</time></span><span class="gist${s?'':' run'}">${s?esc(s):'Digging, 14 pages so far'}</span></button><button class="more" aria-label="More" data-as-is="opens the chat's actions, as in Coding">${I.dots}</button></div>`).join('')+'</div>':''}).join('')+`<button class="old" data-id="older" data-as-is="opens the older ones, as in Coding">${I.archive}<span>23 older than a week</span>${I.right}</button>`}
const allRows=()=>GROUPS.flatMap(g=>g[1]);
function show(v){view=v;$('#list').classList.toggle('off',!duo&&v!=='home');$('#chat').classList.toggle('off',!duo&&v==='home');if(duo){$('.void').hidden=v!=='home';$('#talk').hidden=v==='home';$('.ttl').style.visibility=$('#dots').style.visibility=v==='home'?'hidden':''}box();list()}
// ---- message box
const ta=$('textarea'),cmp=$('.cmp');
let forced=start==='typing';
function box(){const text=ta.value.trim(),foc=document.activeElement===ta||forced;cmp.classList.toggle('up',foc||!!text);cmp.classList.toggle('foc',foc);
const touch=matchMedia('(pointer:coarse)').matches;scr.classList.toggle('kbd',forced||foc&&!touch);scr.classList.toggle('real',foc&&!forced&&touch);
ta.placeholder=view==='home'?'Look something up':'Ask a follow-up';ta.style.height='24px';if(cmp.classList.contains('up'))ta.style.height=Math.min(ta.scrollHeight,144)+'px';
const s=$('.send');s.classList.toggle('stop',!!busy&&!text);s.classList.toggle('can',!!text);s.setAttribute('aria-label',busy&&!text?'Stop':'Send');
const m=MAKERS[fam];$('.lvl').innerHTML=I[m[1]]+`<span>${LEVELS[lvl][0]}</span>`+I.down;$('.lvl').setAttribute('aria-label',`${m[0]}, ${LEVELS[lvl][0]}`);
scr.style.setProperty('--box',cmp.offsetHeight+'px');scr.style.setProperty('--foot',`calc(var(--under) + ${cmp.offsetHeight+16}px)`)}
ta.oninput=box;ta.onfocus=()=>{forced=false;box()};ta.onblur=()=>{forced=false;box()};
ta.onkeydown=e=>{if(e.key==='Enter'&&!e.shiftKey){e.preventDefault();send()}};
// ---- thinking
// as PiMenu does: the keyboard goes while the menu is open, and comes back after it
let wrote=false;
function think(open=!$('.think')){$('.think')?.remove();$('.veil')?.remove();if(open&&(forced||document.activeElement===ta)){wrote=true;forced=false;ta.blur();box()}$('.lvl').setAttribute('aria-expanded',open);if(!open){if(wrote){wrote=false;ta.focus()}return}
const m=MAKERS[fam];scr.insertAdjacentHTML('beforeend',`<div class="veil"></div><div class="menu think" data-id="think-menu" role="menu"><div class="seg" role="radiogroup" data-id="services">${MAKERS.map((x,i)=>`<button role="radio" data-fam="${i}" data-id="service-${x[1]}" aria-checked="${i===fam}">${I[x[1]]}${x[0]}</button>`).join('')}</div>${LEVELS.map((l,i)=>`<button class="mi" role="menuitemradio" data-lvl="${i}" data-id="level-${i+1}" aria-checked="${i===lvl}"><span><b>${l[0]}</b><small>${l[1]}</small></span><em>${m[2][i]}</em></button>`).join('')}<hr><button class="mi s" data-id="other-models" data-as-is="opens the list of all models, as in Coding"><span><b>Other models</b></span>${I.right}</button></div>`)}
// ---- talk
const talk=$('#talk'),end=()=>{const s=$('#chat .scroll');s.scrollTo({top:s.scrollHeight,behavior:'smooth'})};
const add=h=>{talk.insertAdjacentHTML('beforeend',h);return talk.lastElementChild};
const who=(f,l)=>`${MAKERS[f][0]}, ${LEVELS[l][0]}`;
const lookHtml=(t,done)=>`<button class="look" data-id="looked" aria-expanded="false">${done?I.globe:'<i class="spin"></i>'}<span>${t}</span>${I.right}</button>`;
const readHtml=(rows,hide)=>`<div class="read" data-id="read"${hide?' hidden':''}>${rows.map(r=>`<div><b>${r[1]}</b>${r[0]}</div>`).join('')}</div>`;
const acts=l=>`<div class="acts" data-id="after">${l<3?`<button data-id="deeper" data-deeper="${l}">${I.deeper}Go deeper</button>`:''}<button data-id="second" data-second>${I.second}Second opinion</button><button class="q" data-id="copy" data-copy aria-label="Copy">${I.copy}</button></div>`;
function answer(html,rows,f,l){return `<div class="ans" data-id="answer" data-f="${f}" data-l="${l}">${html}${/data-cite/.test(html)?`<div class="from" data-id="from"><button data-cite="1">${I.globe}<span>Heat pump water heaters</span></button><button data-cite="2">${I.globe}<span>Installation manual, 50 gallon</span></button><button data-cite="3">+1</button></div>`:''}</div>${acts(l)}`}
function whole(q,html,rows,f=1,l=2){talk.innerHTML=`<div class="me" data-id="question">${esc(q)}</div>${lookHtml(`${readOf(rows)} · ${who(f,l)}`,1)}${readHtml(rows,1)}${answer(html,rows,f,l)}`}
function stop(){timers.forEach(clearTimeout);timers=[];busy=0}
function run(html,rows,f,l){stop();talk.querySelectorAll('.acts').forEach(a=>a.remove());busy=1;const look=add(lookHtml('Looking for sources',0)),read=add(readHtml([],1));box();end();
rows.forEach((r,i)=>timers.push(setTimeout(()=>{$('span',look).textContent=`Reading ${i+1} of ${rows.length} · ${r[0]}`;read.insertAdjacentHTML('beforeend',`<div><b>${r[1]}</b>${r[0]}</div>`)},700+i*850)));
timers.push(setTimeout(()=>{busy=0;$('span',look).textContent=`${readOf(rows)} · ${who(f,l)}`;$('.spin',look).outerHTML=I.globe;add(answer(html,rows,f,l));add('<i></i>').remove();box();const s=$('#chat .scroll');s.scrollTo({top:look.offsetTop-20+0*s.scrollTop,behavior:'smooth'})},900+rows.length*850))}
function send(){const q=ta.value.trim();if(!q){if(busy){stop();const s=$('.spin');if(s){s.parentNode.querySelector('span').textContent='Stopped';s.outerHTML=I.globe}box()}return}
if(view==='home'){talk.innerHTML='';cur=q;$('.ttl span').textContent=q;show('chat')}ta.value='';ta.blur();add(`<div class="me" data-id="question">${esc(q)}</div>`);
if(/heat|garage|water/i.test(q))run(HEAT,HEATREAD,fam,lvl);else run(`<p><b>This is a practice answer.</b> The mock knows one real one: ask about the water heater in the garage.</p><p>In the app the answer starts with the conclusion, then says what it rests on, with a number for each source.${c(1)}</p>`,HEATREAD.slice(0,2),fam,lvl)}
function open(t){closeSources();stop();cur=t;const r=allRows().find(x=>x[0]===t);$('.ttl span').textContent=t;if(/^Heat pump/.test(t))whole('Do heat pump water heaters work in a garage that gets cold?',HEAT,HEATREAD);else if(r&&r[2])whole(t,`<p>${esc(r[2])}</p>`,HEATREAD.slice(0,2));else{talk.innerHTML='<div class="me" data-id="question">Which dishwasher is quiet enough for an open kitchen? Read real measurements, not only the makers.</div>';busy=1;add(lookHtml('Digging, 14 pages so far · Claude, Deepest',0));add(readHtml(HEATREAD.slice(0,1).map(()=>['lab.example','Measured noise, 32 dishwashers']).concat([['forum.example','The hum at night'],['maker.example','Data sheet']]),1))}
show('chat');$('#chat .scroll').scrollTop=0}
function home(f){closeSources();if(!duo||view!=='home')stop();cur=null;show('home');if(f)ta.focus()}
function closeSources(){$('.sheet')?.remove();$('.scrim')?.remove();scr.style.setProperty('--rp','0px')}
function sources(n){closeSources();const room=scr.clientWidth-rail()-lw,pane=duo&&room>=640;scr.insertAdjacentHTML('beforeend',`${pane?'':'<div class="scrim"></div>'}<div class="sheet${pane?' pane':''}" data-id="sources"><h2>Sources<i>${SOURCES.length}</i><button class="x" data-id="close-sources" aria-label="Close">${I.x}</button></h2><p>What this answer rests on.</p>${SOURCES.map((s,i)=>`<button class="src${i+1===n?' lit':''}" data-id="source-${i+1}" data-as-is="opens the page or the note, as today"><i>${I[s[0]]}</i><span><b>${i+1}. ${s[1]}</b><code>${s[2]}</code>${s[3]}</span>${I.out}</button>`).join('')}</div>`);if(pane)scr.style.setProperty('--rp',Math.min(420,Math.max(320,room-390))+12+'px')}
function toast(t,undo){$('.toast')?.remove();scr.insertAdjacentHTML('beforeend',`<div class="toast" role="status">${t}${undo?'<button data-undo>Undo</button>':''}</div>`);const x=$('.toast');if(undo)$('[data-undo]').onclick=()=>{undo();x.remove()};setTimeout(()=>x.remove(),3500)}
let pinned=false;
function dots(){scr.insertAdjacentHTML('beforeend',`<div class="veil"></div><div class="menu dots" data-id="chat-menu" role="menu"><button class="mi s" data-do="pin">${I.pin}<span>${pinned?'Unpin':'Pin to top'}</span></button><button class="mi s" data-as-is="renames, as today">${I.edit}<span>Rename</span></button><button class="mi s" data-id="save-note" data-do="note">${I.note}<span>Save to notes</span></button><button class="mi s" data-id="to-coding" data-as-is="asks for the project and goes on there, as Move to project does today">${I.pi}<span>Continue in Coding</span></button><button class="mi s" data-do="arch">${I.archive}<span>Archive</span></button><hr><button class="mi s" data-id="all-tools" data-as-is="opens the menu that every chat has today">${I.tune}<span>All chat tools</span>${I.right}</button></div>`)}
const shut=()=>{if($('.think'))return think(false);$('.veil')?.remove();$('.menu')?.remove();$('.lvl').setAttribute('aria-expanded',false)};
// a press on these does not take the text field's focus
scr.addEventListener('pointerdown',e=>{if(e.target.closest('.lvl,.think,.veil,.send,.clip'))e.preventDefault()});scr.addEventListener('mousedown',e=>{if(e.target.closest('.lvl,.think,.veil,.send,.clip'))e.preventDefault()});
scr.addEventListener('click',e=>{const b=e.target.closest('button,.veil,.scrim');if(!b)return;const d=b.dataset;
if(b.matches('.veil'))shut();else if(b.matches('.scrim,.x'))closeSources();else if(b.id==='panel')split(lw?0:last)
else if(d.row)open(d.row);else if(b.matches('.lvl'))think();else if(d.fam!==undefined){fam=+d.fam;box();think(true)}else if(d.lvl!==undefined){lvl=+d.lvl;box();setTimeout(()=>think(false),140);b.parentNode.querySelectorAll('.mi').forEach(m=>m.setAttribute('aria-checked',m===b))}
else if(b.matches('.send'))send();else if(b.matches('.ttl')){if(!duo)home()}else if(b.id==='new')home(true);else if(b.id==='dots')dots();
else if(b.matches('.look')){const r=b.nextElementSibling,o=r.hidden;r.hidden=!o;b.setAttribute('aria-expanded',o)}
else if(d.cite)sources(+d.cite);else if(d.copy!==undefined)toast('Copied');
else if(d.deeper!==undefined){lvl=+d.deeper+1;box();run(DEEPER,[['maker.example','Manual, 50 gallon'],['other-maker.example','Manual, 65 gallon'],['third-maker.example','Manual, 40 gallon'],['fourth-maker.example','Manual, 80 gallon'],['fifth-maker.example','Manual, 50 gallon'],['energy.example','Ducts for heat pump heaters']],fam,lvl)}
else if(d.second!==undefined){const f=[...talk.querySelectorAll('.ans')].pop();const from=f?+f.dataset.f:fam;shut();const o=MAKERS.map((m,i)=>i).filter(i=>i!==from);const r=b.getBoundingClientRect(),s=scr.getBoundingClientRect();scr.insertAdjacentHTML('beforeend',`<div class="veil"></div><div class="menu" data-id="second-menu" style="width:210px;left:${Math.min(r.left-s.left,s.width-222)}px;bottom:${s.bottom-r.top+6}px">${o.map(i=>`<button class="mi s" data-ask="${i}">${I[MAKERS[i][1]]}<span>Ask ${MAKERS[i][0]}</span></button>`).join('')}</div>`)}
else if(d.ask!==undefined){shut();fam=+d.ask;const lim=$('.lim');if(lim){lim.remove();run(HEAT,HEATREAD,fam,lvl)}else run(SECOND,HEATREAD.slice(0,4),fam,lvl)}
else if(d.again!==undefined)toast('Still at its limit until 2:00 PM');
else if(d.do){shut();if(d.do==='pin'){pinned=!pinned;toast(pinned?'Pinned to the top':'Unpinned')}if(d.do==='note')toast('Saved to your notes');if(d.do==='arch'){const t=cur;gone.add(t);home();toast('Archived',()=>{gone.delete(t);list()})}}
else if(d.tab==='research'){if(view==='home')ta.focus();else home()}});
// ---- list and answer beside each other, or the answer alone
const rail=()=>scr.classList.contains('railed')?80:0,most=()=>scr.clientWidth-rail()-320,normal=()=>Math.min(most(),scr.clientWidth-rail()>=840?380:320);
let lw=0,last=0;
function split(w){lw=w;if(w>=280)last=w;scr.style.setProperty('--lw',w+'px');scr.classList.toggle('full',!w);const g=$('.grip'),b=$('#panel');g.setAttribute('aria-valuenow',Math.round(w));b.setAttribute('aria-label',w?'Hide the list':'Show the list');b.setAttribute('aria-expanded',!!w);if($('.sheet.pane')&&scr.clientWidth-rail()-w<640)closeSources()}
if(duo){const g=$('.grip');let from=null;const rest=()=>split(lw<190?0:Math.max(280,Math.min(most(),lw)));
g.addEventListener('pointerdown',e=>{e.preventDefault();from=[e.clientX,lw];g.setPointerCapture(e.pointerId);scr.classList.add('drag')});
g.addEventListener('pointermove',e=>{if(from)split(Math.max(0,Math.min(most(),from[1]+e.clientX-from[0])))});
for(const t of['pointerup','pointercancel'])g.addEventListener(t,()=>{if(!from)return;from=null;scr.classList.remove('drag');rest()});
g.addEventListener('keydown',e=>{const d={ArrowLeft:-40,ArrowRight:40}[e.key];if(!d)return;e.preventDefault();split(d<0?(lw-40<280?0:lw-40):Math.min(most(),lw?lw+40:280))});
scr.style.transition='none';split(normal());if(start==='wide')split(0);requestAnimationFrame(()=>requestAnimationFrame(()=>scr.style.transition=''))}
// ---- where this screen begins
const title='Heat pump water heater in a cold garage';
show('home');
if(['answer','unfolded','wide','upright','light'].includes(start))open(title);
if(start==='typing'){ta.value='Do heat pump water heaters work in a garage that gets cold in January? Check my notes too.';box()}
if(start==='level'||start==='narrow')think(true);
if(start==='working'){cur=title;$('.ttl span').textContent=title;talk.innerHTML='<div class="me" data-id="question">Do heat pump water heaters work in a garage that gets cold in January? Check my notes too.</div>';busy=1;const l=add(lookHtml('Reading 3 of 5 · other-maker.example',0));l.setAttribute('aria-expanded',true);add(readHtml(HEATREAD.slice(0,3)));show('chat');timers.push(setTimeout(()=>{},0))}
if(start==='limit'){cur=title;$('.ttl span').textContent=title;talk.innerHTML=`<div class="me" data-id="question">Do heat pump water heaters work in a garage that gets cold in January? Check my notes too.</div><div class="lim" data-id="at-limit"><b>${I.warn}Claude is at its limit</b><p>It can answer again at 2:00 PM. Your question is kept.</p><div class="acts"><button data-id="ask-chatgpt" data-ask="0">${I.openai}Ask ChatGPT</button><button data-id="ask-gemini" data-ask="2">${I.gemini}Ask Gemini</button><button class="q" data-id="try-again" data-again>Try again</button></div></div>`;show('chat')}
document.fonts?.ready.then(box);addEventListener('resize',box);
