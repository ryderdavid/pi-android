// A page as his phone shows it, before he sees it (openspec graphics-library D9): drawn by the Chrome of this Mac in his colours
// and at his width, opened, and its first control used. Without Chrome there is no look, and the page goes on without one.
import { readFile } from 'node:fs/promises'
import type { Library, Look } from './graphics-library.ts'

const KIT=new URL('../../app/src/main/assets/page/',import.meta.url), FONT=new URL('../assets/roboto.woff2',import.meta.url)
/** Until his phone has said how it looks. */
export const PLAIN:Look={dark:true,width:391,vars:'--ground:#1d2130;--page:#141821;--text:#e4e8f5;--soft:#9097b2;--accent:#6fc0bf;--on:#10201f;--line:rgba(130,140,175,0.24);--well:#2a2d3c;--raised:#3a3f52'}
export type Seen={images:string[],faults:string[],high:number}
type Load=(file:string)=>Promise<{base64:string}|null>

/** As A2uiPage.document in the app, with the typeface that the phone has of its own. */
export async function pageDoc(html:string,look:Look):Promise<string>{
  const [css,chartCss,js,chartJs,font]=await Promise.all([...['kit.css','chart.css','kit.js','chart.js'].map(f=>readFile(new URL(f,KIT),'utf8')),readFile(FONT,'base64')])
  return `<!doctype html><html class="${look.dark?'dark':'light'}"><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:"><meta name="viewport" content="width=device-width,initial-scale=1"><style>${css}</style><style>${chartCss}</style><script>${js}</script><script>${chartJs}</script><style>@font-face{font-family:Phone;font-weight:100 900;src:url(data:font/woff2;base64,${font})}:root,:root.dark{${look.vars};--font:Phone,sans-serif}</style></head><body>${html}</body></html>`
}
/** What can be measured: words on words, words cut off, a page wider than the phone. */
const MEASURE=`(()=>{const out=[],all=[];const w=document.createTreeWalker(document.body,4);let n;while(n=w.nextNode()){const t=n.data.trim(),e=n.parentElement;if(!t||/^(STYLE|SCRIPT)$/.test(e.tagName))continue;const s=getComputedStyle(e);if(s.visibility==='hidden'||+s.opacity<.2||e.closest('[style*="display: none"]'))continue;const r=document.createRange();r.selectNodeContents(n);const b=r.getBoundingClientRect();if(b.width<1)continue;all.push([t.slice(0,40),b,e]);if(b.left<-1||b.right>innerWidth+1)out.push('cut off at the edge: "'+t.slice(0,40)+'"')}
for(let i=0;i<all.length;i++)for(let j=i+1;j<all.length;j++){const a=all[i][1],b=all[j][1],x=Math.min(a.right,b.right)-Math.max(a.left,b.left),y=Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top);if(x>1&&y>4&&!(all[i][2].contains(all[j][2])||all[j][2].contains(all[i][2])))out.push('words on words: "'+all[i][0]+'" and "'+all[j][0]+'"');else if(y>8&&x>-1.5&&x<=1&&all[i][2]!==all[j][2]&&all[i][2].tagName==='text')out.push('words touch: "'+all[i][0]+'" and "'+all[j][0]+'"')}
for(const g of document.querySelectorAll('svg [id]')){const svg=g.ownerSVGElement;if(!svg||g.closest('defs,symbol')||!svg.querySelector('use[href="#'+CSS.escape(g.id)+'"]'))continue;const b=g.getBoundingClientRect(),v=svg.getBoundingClientRect();if(b.width>6&&b.left<v.left-4&&b.top<v.top-4&&b.right<v.left+v.width/3)out.push('a part that is only there to be used elsewhere is seen in the corner: #'+g.id+'. Put it into <defs>')}if(document.documentElement.scrollWidth>innerWidth+1)out.push('wider than the phone');return {faults:[...new Set(out)].slice(0,12),high:Math.round(document.body.getBoundingClientRect().height)}})()`
/** Uses the first control he would see: a slider, or else the last choice that is not made. */
const USE=`(()=>{const r=[...document.querySelectorAll('input[type=range]')].find(x=>x.getClientRects().length);if(r){const a=+r.min||0,b=+r.max||100;r.value=a+(b-a)*(+r.value>a+(b-a)/2?.12:.88);r.dispatchEvent(new Event('input',{bubbles:true}));r.dispatchEvent(new Event('change',{bubbles:true}));return 1}const s=[...document.querySelectorAll('.seg [aria-pressed=false],.chips [aria-pressed=false]')].filter(x=>x.getClientRects().length).at(-1);if(s){s.click();return 1}return 0})()`

let chrome:Promise<any>|null=null
/** One Chrome for all pages of this session. It starts with the first one. */
const browser=()=>chrome??=import('playwright-core').then(p=>p.chromium.launch({channel:'chrome'})).then(b=>{ b.on('disconnected',()=>{ chrome=null }); return b }).catch(e=>{ chrome=null; throw e })
export const shut=async()=>{ const b=chrome; chrome=null; await b?.then(x=>x.close(),()=>{}) }

export async function seePage(html:string,look:Look,load:Load,use=true):Promise<Seen>{
  for(const file of new Set([...html.matchAll(/pictures\/([a-z0-9][a-z0-9-]*\.jpg)/g)].map(m=>m[1]))){ const p=await load(file).catch(()=>null); if(p)html=html.replaceAll('pictures/'+file,`data:image/jpeg;base64,${p.base64}`) }
  const room=await (await browser()).newContext({viewport:{width:look.width,height:760},deviceScaleFactor:2,hasTouch:true,isMobile:true}), errors:string[]=[]
  try {
    const page=await room.newPage(); page.setDefaultTimeout(8000); page.on('pageerror',(e:Error)=>errors.push('script error: '+e.message))
    await page.setContent(await pageDoc(html,look)); await page.waitForTimeout(600)
    const shot=async()=>(await page.screenshot({fullPage:true,type:'jpeg',quality:82})).toString('base64')
    const first=await page.evaluate(MEASURE), images=[await shot()], faults:string[]=first.faults
    if(use&&await page.evaluate(USE)){ await page.waitForTimeout(700); images.push(await shot()); for(const f of (await page.evaluate(MEASURE)).faults)if(!faults.includes(f))faults.push(f+' (after using the control)') }
    return {images,faults:[...errors,...faults],high:first.high}
  } finally { await room.close().catch(()=>{}) }
}
/** In the look of his phone, or null when it cannot be drawn here. */
export async function seeAsHe(html:string,library:Library,load:Load,use=true):Promise<Seen|null>{
  const look=await library.look()??PLAIN
  return seePage(html,look,load,use).catch(()=>null)
}
