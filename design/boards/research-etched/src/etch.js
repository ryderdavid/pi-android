// ---- the etching. One light for the whole app, as in the carved pi: from above, a little from the left
{const [KIND,TOOTH]=KINDOF,SUN=[-.52,-.854],W=v=>getComputedStyle(scr).getPropertyValue(v).trim();
const cv=document.createElement('canvas');cv.className='etch';cv.setAttribute('aria-hidden','true');scr.prepend(cv);
const g=cv.getContext('2d'),dark=!scr.classList.contains('light'),CUT=dark?.62:.46,GLINT=dark?.26:1;
const rgb=v=>{const c=document.createElement('canvas');c.width=c.height=1;const x=c.getContext('2d');scr.style.setProperty('outline-color',`var(${v})`);x.fillStyle=getComputedStyle(scr).outlineColor;scr.style.removeProperty('outline-color');x.fillRect(0,0,1,1);return [...x.getImageData(0,0,1,1).data].slice(0,3)};
let seed=7;const rnd=()=>((seed=Math.imul(seed^seed>>>15,seed|1)+0x6D2B79F5|0)^seed>>>13)/4294967296+.5;
const size=(l,t,w,h,d)=>{cv.style.left=l+'px';cv.style.top=t+'px';cv.style.width=w+'px';cv.style.height=h+'px';cv.width=Math.round(w*d);cv.height=Math.round(h*d);g.setTransform(d,0,0,d,0,0)};
const DRAW={
// a fine, even tooth: noise of one size only, cut off above the surface, lit from the side. TOOTH is the size of a pit in dp
matte(cut,shine,k,w,h,d){size(0,0,w,h,d);const n=Math.round(200*d),N=n*n;seed=7;
const blur=(a,sigma)=>{const R=Math.ceil(sigma*3),q=[];let all=0;for(let j=-R;j<=R;j++){const v=Math.exp(-j*j/2/sigma/sigma);q.push(v);all+=v}for(const [s,t] of [[1,n],[n,1]]){const o=new Float32Array(N);for(let i=0;i<n;i++)for(let j=0;j<n;j++){let v=0;for(let m=-R;m<=R;m++)v+=q[m+R]*a[i*t+((j+m+n)%n)*s];o[i*t+j*s]=v/all}a=o}return a};
let a=new Float32Array(N);for(let i=0;i<N;i++)a[i]=rnd()-.5;const sg=Math.max(.3,TOOTH*k*d),lo=blur(a,sg),hi=blur(a,sg*2);let dev=0;for(let i=0;i<N;i++){a[i]=lo[i]-hi[i];dev+=a[i]*a[i]}dev=Math.sqrt(dev/N);
const z=a.map(v=>-Math.max(0,v/dev+.2)),im=new ImageData(n,n),slope=new Float32Array(N);let top=0;
for(let y=0;y<n;y++)for(let x=0;x<n;x++){const i=y*n+x,dx=z[y*n+(x+1)%n]-z[y*n+(x+n-1)%n],dy=z[((y+1)%n)*n+x]-z[((y+n-1)%n)*n+x];slope[i]=dx*SUN[0]+dy*SUN[1];top+=slope[i]**2}
top=Math.sqrt(top/N)*2.6;for(let i=0;i<N;i++){const v=slope[i]/top,c=v>0?cut:shine,A=Math.min(1,Math.abs(v))*(v>0?CUT:GLINT)*(dark?.7:.46);im.data.set([c[0],c[1],c[2],A*255],i*4)}
const t=document.createElement('canvas');t.width=t.height=n;t.getContext('2d').putImageData(im,0,0);g.setTransform(1,0,0,1,0,0);g.fillStyle=g.createPattern(t,'repeat');g.fillRect(0,0,cv.width,cv.height)},
// the canvas behind a design board (BoardViewer.kt): dots of 1 dp radius, 22 dp apart, in outlineVariant. Equal margins left and right
grid(w,h,k,each){const gap=22*k,from=(w%gap)/2;for(let y=gap/2;y<h;y+=gap)for(let x=from;x<w;x+=gap)each(x,y)},
dots(cut,shine,k,w,h,d){size(0,0,w,h,d);g.fillStyle=W('--dot');this.grid(w,h,k,(x,y)=>{g.beginPath();g.arc(x,y,1,0,7);g.fill()})},
// the same grid as small dimples: the wall near the light lies in shadow, the far one catches it
dimples(cut,shine,k,w,h,d){size(0,0,w,h,d);const r=1.35,F=dark?1:.8;this.grid(w,h,k,(x,y)=>{const q=g.createLinearGradient(x+SUN[0]*r,y+SUN[1]*r,x-SUN[0]*r,y-SUN[1]*r);
q.addColorStop(0,`rgba(${cut},${CUT*F})`);q.addColorStop(.55,`rgba(${cut},${CUT*F*.35})`);q.addColorStop(.56,`rgba(${shine},${GLINT*F*.3})`);q.addColorStop(1,`rgba(${shine},${GLINT*F})`);g.fillStyle=q;g.beginPath();g.arc(x,y,r,0,7);g.fill()})}};
let was='';const draw=()=>{const k=+W('--fine')||1,w=scr.clientWidth,h=scr.clientHeight,d=devicePixelRatio>=2?Math.min(4,devicePixelRatio):3,now=[k,w,h,d].join();if(now===was||!w)return;was=now;DRAW[KIND](rgb('--cut'),rgb('--glint'),k,w,h,d)};
draw();setInterval(draw,250);addEventListener('resize',()=>{if(!scr.classList.contains('real'))draw()})}
