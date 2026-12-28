// Things the assistant of the lab made earlier (openspec made-things-gallery), in a conversation that was cleared. All of it is invented.
import { copyFileSync, mkdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'

const DAY=86_400_000
const fence=(kind:string,o:object)=>'```'+kind+'\n'+JSON.stringify(o)+'\n```'
const a2ui=(id:string,root:object,dataModel?:object)=>fence('a2ui',{version:'1.0',createSurface:{surfaceId:id,catalogId:'pi.chat/v1',components:[{id:'root',...root}],...(dataModel?{dataModel}:{})}})
const list=(bg:string,ink:string,tone:string,head:string,save='')=>`<style>body{background:${bg};color:${ink};font:19px/1.35 system-ui;padding:24px 20px}h1{font-size:46px;line-height:1;letter-spacing:-.03em;margin:0 0 16px}p{display:flex;gap:14px;align-items:center;margin:0;min-height:54px;border-bottom:1px solid color-mix(in srgb,currentColor 18%,transparent)}i{width:26px;height:26px;border-radius:8px;border:3px solid ${tone}}.d i{background:${tone}}.d{opacity:.6}</style><h1>${head}</h1><div id="l"></div><script>pi.space.data.items.forEach(t=>{const p=document.createElement('p');if(t.done)p.className='d';p.append(document.createElement('i'),t.name);l.append(p)});${save}</script>`
/** [own]: his folder. [pictures]: a folder with saturn.jpg, or none. */
export function seedMade(own:string,pictures?:string){
  const now=Date.now()
  const space=(id:string,title:string,days:number,html:string,data:object={},files:string[]=[])=>{
    const dir=join(own,'spaces',id), at=new Date(now-days*DAY).toISOString()
    mkdirSync(join(dir,'pictures'),{recursive:true,mode:0o700})
    writeFileSync(join(dir,'space.json'),JSON.stringify({id,title,summary:'',rev:1,created:at,updated:at})); writeFileSync(join(dir,'page.html'),html); writeFileSync(join(dir,'data.json'),JSON.stringify(data))
    if(files.length)writeFileSync(join(dir,'pictures','pictures.json'),JSON.stringify(files.map(file=>({file,credit:'',url:''}))))
    if(pictures)for(const f of files)copyFileSync(join(pictures,f.replace(/-[0-9a-f]{4}\.jpg$/,'.jpg')),join(dir,'pictures',f))
  }
  const items=(...names:string[])=>({items:names.map((n,i)=>({id:'i'+i,name:n.replace('+',''),done:n.startsWith('+')}))})
  // This one saves when it starts: making its picture must not change it.
  space('shopping-0a1b','Shopping list',0,list('#EFF4E6','#1F2B1A','#4E8A3E','11 to get',"pi.space.save([{op:'set',path:'/opened',value:true}])"),items('Oat milk','+Lemons','Light bulbs','Tape','Rice','Soap'))
  space('packing-0a1b','Packing list for the cabin',2,list('#F6E9DA','#3A2115','#A34E24','7 to pack'),items('+Rain jackets','Warm socks','Card games','Headlamps','Coffee'))
  space('plants-0a1b','Plant care',9,'<style>body{background:#1F3B2C;color:#E9F3DF;font:22px system-ui;padding:24px}h1{font-size:64px;line-height:1;margin:0}</style><h1>Water<br>two</h1><p>Fern, basil</p>')
  if(pictures)space('stars-0a1b','Stargazing: Saturn first',1,'<style>body{background:#07090f;color:#f1e9da;font:22px system-ui;padding:24px;overflow:hidden;height:300px;position:relative}h1{font-size:58px;line-height:1;margin:0}img{position:absolute;right:-70px;bottom:-40px;width:270px;height:270px;border-radius:50%;object-fit:cover}</style><h1>Saturn<br>first</h1><img src="pictures/saturn-0a1b.jpg">',{},['saturn-0a1b.jpg'])
  let n=0
  const line=(o:object,days:number)=>JSON.stringify({id:'old'+(++n),parentId:n>1?'old'+(n-1):null,timestamp:new Date(now-days*DAY).toISOString(),...o})
  const said=(text:string,days:number)=>line({type:'message',message:{role:'assistant',content:[{type:'text',text}],timestamp:now-days*DAY}},days)
  const report=(crew:string,text:string,days:number)=>line({type:'custom_message',customType:'crew.report',content:'A report.\n'+text,display:true,details:{crew}},days)
  const old=join(own,'sessions','before'); mkdirSync(old,{recursive:true,mode:0o700})
  writeFileSync(join(old,'2026-01-01_old.jsonl'),[JSON.stringify({type:'session',version:3,id:'old',cwd:own,timestamp:new Date(now).toISOString()}),
    said('Here.\n\n'+fence('pi-ui',{type:'comparison',title:'Phone plans',columns:['Shared','Basic'],rows:[['A month','$38','$45'],['For three','yes','no'],['Roaming','yes','no']],recommended:0}),1),
    said(fence('pi-ui',{type:'choice',title:'Which plan?',options:[{label:'Shared'},{label:'Basic'}]}),1),
    said(a2ui('trip-old1',{component:'Trip',title:'Chicago in March',items:{'@path':'/items'}},{items:[{date:'2027-03-20',time:'08:10',title:'Train to the airport',code:'K4T9'},{date:'2027-03-20',time:'11:30',title:'Flight to Chicago'},{date:'2027-03-21',time:'10:00',title:'Field Museum'}]}),12),
    said(fence('pi-ui',{type:'chart',title:'Power use in 2026',kind:'bar',unit:'kWh',points:[['Aug',910],['Sep',840],['Oct',520],['Nov',410],['Dec',470]].map(([label,value])=>({label,value}))}),40),
    said(a2ui('element-abcd1234-x1',{component:'Card',child:'c'}).replace('"id":"root","component":"Card","child":"c"}','"id":"root","component":"Card","child":"c"},{"id":"c","component":"Column","children":["h","a","b"]},{"id":"h","component":"Text","variant":"h3","text":"Free until 4 PM"},{"id":"a","component":"Text","text":"Mon 9:30 Dentist"},{"id":"b","component":"Text","text":"Tue 14:00 School play"}'),3),
    report('cr-00aa01','**Cancel in writing, by the 28th.** The contract renews by itself for a year.\n\n- Send it to the address on page 2.\n- Ask for a confirmation.\n- The last payment is in January.\n\nThe phone line can only change your card.',1),
    report('cr-00aa02','**January, on a dry day.** Cut above a bud that points outward, and take out what is dead first.\n\n| Bush | Cut back to |\n|---|---|\n| Tea roses | 40 cm |\n| Climbers | side shoots only |',4),''].join('\n'))
  mkdirSync(join(own,'elements','cards'),{recursive:true,mode:0o700}); writeFileSync(join(own,'elements','cards','abcd1234.json'),JSON.stringify({element:'WeekAgenda',version:1}))
  mkdirSync(join(own,'crew'),{recursive:true,mode:0o700}); mkdirSync(join(own,'assistant'),{recursive:true,mode:0o700})
  writeFileSync(join(own,'crew','crew.json'),JSON.stringify({members:[{id:'maple',name:'Maple',role:'Gardens',when:'Plants, soil and seasons.'}]}),{mode:0o600}); writeFileSync(join(own,'crew','maple.md'),'You love gardens.',{mode:0o600})
  writeFileSync(join(own,'assistant','crew.json'),JSON.stringify([['cr-00aa01','Gym contract, and how to end it'],['cr-00aa02','Roses in winter']].map(([id,title])=>({id,who:'maple',title,goal:'',at:now-DAY,changed:now-DAY,state:'finished',due:false}))),{mode:0o600})
  writeFileSync(join(own,'assistant','made.json'),JSON.stringify({'space:packing-0a1b':{pinned:true}}),{mode:0o600})
}
