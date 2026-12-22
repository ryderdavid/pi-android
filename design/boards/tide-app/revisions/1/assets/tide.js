// Height through the day in metres, from the turning points.
const T=[[0,2.9],[4.05,0.9],[10.3,4.6],[16.53,1.1],[22.8,4.4],[24,4.2]];
const H=h=>{for(let i=1;i<T.length;i++)if(h<=T[i][0]){const[a,x]=T[i-1],[b,y]=T[i],t=(h-a)/(b-a);return x+(y-x)*(1-Math.cos(Math.PI*t))/2}return T.at(-1)[1]};
function curve(el,{w,h,pad=8,max=5.2,fill}={}){const X=t=>t/24*w,Y=m=>h-pad-m/max*(h-2*pad);let d='';for(let i=0;i<=96;i++)d+=(i?'L':'M')+X(i/4).toFixed(1)+' '+Y(H(i/4)).toFixed(1);
const n=12.25,safe=2.4;el.setAttribute('viewBox',`0 0 ${w} ${h}`);el.innerHTML=(fill?`<path d="${d}L${w} ${h}L0 ${h}Z" fill="var(--water)"/>`:'')+`<line x1="0" x2="${w}" y1="${Y(safe)}" y2="${Y(safe)}" stroke="var(--rule)" stroke-dasharray="3 4"/><path d="${d}" fill="none" stroke="var(--line)" stroke-width="2.5"/><circle cx="${X(n)}" cy="${Y(H(n))}" r="6" fill="var(--mark)" stroke="var(--bg)" stroke-width="2.5"/>`}
document.querySelectorAll('svg[data-curve]').forEach(e=>curve(e,JSON.parse(e.dataset.curve)));
