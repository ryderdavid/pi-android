// ---- the etching. One light for the whole app, as in the carved pi: from above, a little from the left
{const KIND=document.currentScript?.dataset.kind||KINDOF,SUN=[-.52,-.854],W=v=>getComputedStyle(scr).getPropertyValue(v).trim();
const cv=document.createElement('canvas');cv.className='etch';cv.setAttribute('aria-hidden','true');scr.prepend(cv);
const g=cv.getContext('2d'),dark=!scr.classList.contains('light'),CUT=dark?.62:.46,GLINT=dark?.26:1;
const rgb=v=>{const c=document.createElement('canvas');c.width=c.height=1;const x=c.getContext('2d');scr.style.setProperty('outline-color',`var(${v})`);x.fillStyle=getComputedStyle(scr).outlineColor;scr.style.removeProperty('outline-color');x.fillRect(0,0,1,1);return [...x.getImageData(0,0,1,1).data].slice(0,3)};
let seed=7;const rnd=()=>((seed=Math.imul(seed^seed>>>15,seed|1)+0x6D2B79F5|0)^seed>>>13)/4294967296+.5;
const size=(l,t,w,h,d)=>{cv.style.left=l+'px';cv.style.top=t+'px';cv.style.width=w+'px';cv.style.height=h+'px';cv.width=Math.round(w*d);cv.height=Math.round(h*d);g.setTransform(d,0,0,d,0,0)};
const DRAW={
// shallow pits in an even surface: noise of one size only, cut off above the surface, lit from the side
matte(cut,shine,k,w,h,d){size(0,0,w,h,d);const n=Math.round(200*d),N=n*n;seed=7;
const blur=(a,r)=>{for(let pass=0;pass<2;pass++)for(const [s,t] of [[1,n],[n,1]]){const o=new Float32Array(N);for(let i=0;i<n;i++){let sum=0;for(let j=-r;j<=r;j++)sum+=a[i*t+((j+n)%n)*s];for(let j=0;j<n;j++){o[i*t+j*s]=sum/(2*r+1);sum+=a[i*t+((j+r+1)%n)*s]-a[i*t+((j-r+n)%n)*s]}}a=o}return a};
let a=new Float32Array(N);for(let i=0;i<N;i++)a[i]=Math.random2();const r=Math.max(1,Math.round(.42*d*k)),lo=blur(a,r),hi=blur(a,r*3+1);let dev=0;for(let i=0;i<N;i++){a[i]=lo[i]-hi[i];dev+=a[i]*a[i]}dev=Math.sqrt(dev/N);
const z=a.map(v=>-Math.max(0,v/dev+.1)),im=new ImageData(n,n),slope=new Float32Array(N);let top=0;
for(let y=0;y<n;y++)for(let x=0;x<n;x++){const i=y*n+x,dx=z[y*n+(x+1)%n]-z[y*n+(x+n-1)%n],dy=z[((y+1)%n)*n+x]-z[((y+n-1)%n)*n+x];slope[i]=dx*SUN[0]+dy*SUN[1];top+=slope[i]**2}
top=Math.sqrt(top/N)*2.4;for(let i=0;i<N;i++){const s=slope[i]/top,c=s>0?cut:shine,A=Math.min(1,Math.abs(s))*(s>0?CUT:GLINT);im.data.set([c[0],c[1],c[2],A*255],i*4)}
const t=document.createElement('canvas');t.width=t.height=n;t.getContext('2d').putImageData(im,0,0);g.setTransform(1,0,0,1,0,0);g.fillStyle=g.createPattern(t,'repeat');g.fillRect(0,0,cv.width,cv.height)},
// a comb drawn once across the clay: all teeth waver together, each a little for itself
combed(cut,shine,k,w,h,d){size(0,0,w,h,d);seed=11;const gap=4.5*k,off=.5;g.lineWidth=.62;const own=[...Array(Math.ceil(h/gap)+8)].map(()=>[(rnd()-.5)*.5,.72+rnd()*.28]);
own.forEach(([o,deep],i)=>{const y0=(i-3)*gap+o*gap*.3,p=new Path2D();for(let x=-4;x<=w+8;x+=8){const y=y0+1.5*Math.sin(x/171+y0/260)+.8*Math.sin(x/67-y0/143+1);x<0?p.moveTo(x,y):p.lineTo(x,y)}
for(const [c,A,s] of [[cut,CUT,-off/2],[shine,GLINT,off/2+.12]]){g.save();g.translate(0,s);g.strokeStyle=`rgba(${c},${A*deep})`;g.stroke(p);g.restore()}})},
// rings around the message box. Where a groove runs towards the light it vanishes, as on real turned clay
turned(cut,shine,k,w,h,d){const pad=320;size(-pad,0,w+2*pad,h,d);cv.style.transform='translateX(calc((var(--rail) + var(--lw) - var(--rp))/2))';seed=5;
const b=cmp.getBoundingClientRect(),s=scr.getBoundingClientRect(),cx=w/2+pad,cy=b.top-s.top+b.height/2,far=Math.hypot(w/2+pad,cy)+10,sun=Math.atan2(SUN[1],SUN[0]);g.lineWidth=.66;
const wall=(c,A,sign)=>{const q=g.createConicGradient(sun,cx,cy);for(let i=0;i<=24;i++){const f=Math.max(0,sign*Math.cos(i/24*Math.PI*2));q.addColorStop(i/24,`rgba(${c},${A*(.1+.9*f)})`)}return q};
const S=[[wall(cut,CUT,1),.3],[wall(shine,GLINT,-1),.3],[wall(cut,CUT,-1),-.3],[wall(shine,GLINT,1),-.3]];
for(let r=34*k;r<far;r+=5*k){const deep=.7+rnd()*.3,q=r+(rnd()-.5)*.7*k;g.globalAlpha=deep;for(const [c,o] of S){g.strokeStyle=c;g.beginPath();g.arc(cx,cy,q+o,0,Math.PI*2);g.stroke()}}g.globalAlpha=1}};
Math.random2=()=>rnd()-.5;
let was='';const draw=()=>{const k=+W('--fine')||1,w=scr.clientWidth,h=scr.clientHeight,d=Math.min(3,devicePixelRatio||1),now=[k,w,h,d].join();if(now===was||!w)return;was=now;DRAW[KIND](rgb('--cut'),rgb('--glint'),k,w,h,d)};
draw();setInterval(draw,250);addEventListener('resize',()=>{if(!scr.classList.contains('real'))draw()})}
