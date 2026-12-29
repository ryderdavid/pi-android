// One uneven, simulated arrival; two ways of drawing it.
const TEXT=[['p','It’s an illusion. The Moon is **the same size** all night, and a photo proves it: take one at moonrise and one at midnight, and the two discs match.'],
['p','What changes is how your brain judges distance:'],
['li','**Near the horizon** you see it beside trees, roofs and hills, so it seems far away. Something far away that still looks this wide must be huge.'],
['li','**High in the sky** there is nothing to compare it with, so it seems closer, and smaller.'],
['p','You can break the effect yourself. Look at the rising Moon through a rolled-up sheet of paper, so the landscape disappears. It shrinks at once.'],
['p','The orange colour is real, though. Low on the horizon its light passes through far more air, which scatters the blue away and leaves the **warm tones** you see.']];
if(window.LONG)TEXT.push(['p','People have puzzled over this for more than two thousand years. An old explanation says the air acts as a lens and magnifies the Moon. It does not: the air bends the light only enough to **flatten the disc** slightly, so a rising Moon is a touch shorter than it is wide.'],
['p','Three easy ways to test it tonight:'],
['li','**Hold out a small coin** at arm’s length and cover the Moon with it. Do the same again when the Moon is high. The coin covers it just as well both times.'],
['li','**Take two photos** with the same zoom, a few hours apart, and lay one over the other.'],
['li','**Turn around, bend over** and look at the Moon between your legs. It sounds silly, but for many people the upside-down landscape weakens the illusion.'],
['p','There is one real difference in size, but it has nothing to do with the horizon. The Moon’s path is not a perfect circle, so at its nearest it looks about **14 percent wider** than at its farthest. That change takes about two weeks, not one evening, and most people never notice it.'],
['p','So enjoy the big Moon when it rises. The picture is in your head, but it is a very good one.']);
const PLAIN=TEXT.map(b=>b[1].replaceAll('**','')).join('');
const SPEED={slow:70,normal:170,fast:450};
function rng(s){return()=>{s=(s*1664525+1013904223)>>>0;return s/4294967296}}
function arrivals(cps){ // words arrive in clumps with irregular gaps
  const r=rng(7),words=PLAIN.match(/\S+\s*|\s+/g),out=[];let t=150,n=0,i=0;
  while(i<words.length){const k=r()<.3?5+Math.floor(r()*5):1+Math.floor(r()*3);let c=0;
    for(let j=0;j<k&&i<words.length;j++)c+=words[i++].length;
    n+=c;out.push({t,n});t+=c/cps*1000*(.35+r()*1.3)}
  return out}
const ms=v=>parseFloat(getComputedStyle(document.documentElement).getPropertyValue(v))||0;
class Reply{
  constructor(view,style,note,calm=false){this.calm=calm;this.view=view;this.inner=view.querySelector('.inner');this.el=view.querySelector('.reply');this.style=style;this.note=note;
    this.cur=document.createElement('i');this.cur.className='cur';this.chars=[];this.blocks=[];
    for(const[k,src]of TEXT){const b=document.createElement(k==='li'?'div':'p');b.hidden=true;this.el.append(b);
      src.split('**').forEach((run,i)=>{const h=i%2?b.appendChild(document.createElement('b')):b;
        for(const c of run){const s=document.createElement('span');s.textContent=c;s.hidden=true;h.append(s);this.chars.push(s);this.blocks.push(b)}})}
    this.reset()}
  reset(){this.now=0;this.got=0;this.pos=0;this.laid=0;this.lit=0;this.v=0;this.rate=0;this.y=0;this.i=0;this.born=[];this.came=[];this.late=0;this.ended=0;this.lastCame=0;
    this.chars.forEach(s=>{s.hidden=true;s.style.opacity=''});this.blocks.forEach(b=>b.hidden=true);this.cur.remove();this.move(0);if(this.note)this.note.textContent=''}
  move(y){this.y=y;this.inner.style.transform=`translateY(${-y}px)`}
  lay(n){for(;this.laid<n;this.laid++){this.chars[this.laid].hidden=false;this.blocks[this.laid].hidden=false}}
  step(dt,feed,lag,fade,top=200){
    this.now+=dt;const s=dt/1000,before=this.got,N=this.chars.length;
    while(this.i<feed.length&&feed[this.i].t<=this.now){this.got=feed[this.i++].n;this.lastCame=this.now}
    for(let k=before;k<this.got;k++)this.came[k]=this.now;
    const all=this.got>=N;let shown;
    if(this.style==='today'){shown=this.got;this.lay(shown)}
    else{
      // Only whole words, so a word never starts on one line and jumps to the next.
      let limit=this.got;if(!all&&this.now-this.lastCame<250)while(limit>this.pos&&!/\s/.test(PLAIN[limit-1]))limit--;
      this.rate+=((this.got-before)/s-this.rate)*(1-Math.exp(-s/.8));
      const back=Math.max(0,this.got-this.pos);
      let want=this.rate+(back-this.rate*lag/1000)/.35;
      if(all)want=Math.max(want,this.rate,back/.3);
      let ease=.12;
      if(this.calm){ // A comfortable top speed; the further behind, the more of it is given up, up to about a second.
        const behind=back?(this.now-this.came[Math.floor(this.pos)])/1000:0,x=Math.min(1,Math.max(0,(behind-.45)/.55)),give=x*x*(3-2*x);
        const keep=Math.max(this.rate+(back-this.rate*.9)/.8,all?back/.7:0);
        want=Math.min(want,top)+Math.max(0,keep-top)*give;ease=.3;
        if(all)want=Math.max(want,this.v,Math.min(top,90));
      }
      this.v+=(Math.max(back?14:0,want)-this.v)*(1-Math.exp(-s/ease));
      this.pos=Math.min(limit,this.pos+this.v*s);shown=Math.floor(this.pos+1e-6);
      // Words: once the pace reaches a word, all of it starts to fade in together.
      if(this.style==='words')while(shown>0&&shown<this.got&&!/\s/.test(PLAIN[shown-1]))shown++;
      let end=shown;while(end<this.got&&shown>0&&!/\s/.test(PLAIN[end-1]))end++;
      const old=this.laid;this.lay(end);for(let k=old;k<end;k++)this.chars[k].style.opacity=0;
      for(let k=this.born.length;k<shown;k++)this.born[k]=this.now;
      const f=this.style==='letters'?0:fade;
      for(let k=this.lit;k<shown;k++){const a=f?Math.min(1,(this.now-this.born[k]+dt)/f):1;this.chars[k].style.opacity=a;if(a===1&&k===this.lit)this.lit++}
      if(shown&&shown<N)this.late+=(this.now-this.came[shown]||0)>0?((this.now-this.came[shown])-this.late)*(1-Math.exp(-s/.5)):0;
      if(this.note)this.note.textContent=shown?`about ${(this.late/1000).toFixed(1)} s behind`:'';
    }
    if(shown>=N){this.cur.remove();if(!this.ended)this.ended=this.now}
    else if(shown){const c=this.chars[shown-1];if(c.nextSibling!==this.cur)c.after(this.cur)}
    const max=Math.max(0,this.inner.offsetHeight-this.view.clientHeight);
    this.move(this.style==='today'?max:Math.abs(max-this.y)<.2?max:this.y+(max-this.y)*(1-Math.exp(-s/.11)));
  }}
function run(replies){
  let speed=document.querySelector('[data-speed][aria-pressed=true]').dataset.speed,feed=arrivals(SPEED[speed]),last=0,lag=ms('--lag'),fade=ms('--fade'),top=ms('--calm'),tick=0;
  const still=matchMedia('(prefers-reduced-motion:reduce)').matches;
  const tickAll=dt=>replies.forEach(r=>r.step(dt,feed,lag,fade,top));
  const again=()=>{feed=arrivals(SPEED[speed]);replies.forEach(r=>r.reset())};
  const mark=(k,v)=>document.querySelectorAll(`[data-${k}]`).forEach(b=>b.setAttribute('aria-pressed',b.dataset[k]===v));
  document.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;
    if(b.dataset.speed){speed=b.dataset.speed;mark('speed',speed)}
    if(b.dataset.style){replies[0].style=b.dataset.style;mark('style',b.dataset.style)}
    if(b.dataset.pace){replies[0].calm=b.dataset.pace==='calm';mark('pace',b.dataset.pace)}
    again()});
  for(let t=0;t<(still?20000:1700);t+=16)tickAll(16); // so the first picture is not empty
  const loop=t=>{const dt=Math.min(50,t-last||16);last=t;
    if(tick++%20===0){lag=ms('--lag');fade=ms('--fade');top=ms('--calm')}
    tickAll(dt);
    if(!still&&replies.every(r=>r.ended&&r.now-r.ended>2500))again();
    requestAnimationFrame(loop)};
  requestAnimationFrame(loop)}
