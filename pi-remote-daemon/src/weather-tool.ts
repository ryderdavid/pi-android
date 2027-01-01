// The weather at a place in one step (openspec weather-in-one-step): every service is asked at the same time, and the owner's own
// card is filled in from the answers, so that the model only names the place and says the answer.
import { Type } from 'typebox'

/** The name of the card that the owner has for it (pi-elements). */
export const CARD='WeatherNow'
/** How long one service may take. The forecast is what was asked for; the others are left out when they are late. */
export const LIMITS={place:4000,forecast:7000,extra:4000}
const AGENT='pi-weather/0.1 (https://github.com/ryderdavid/pi-android)'
type Fetch=(url:string,ms:number,signal?:AbortSignal)=>Promise<any>
const get:Fetch=async(url,ms,signal)=>{
  const late=AbortSignal.timeout(ms), r=await fetch(url,{headers:{'user-agent':AGENT,accept:'application/json, application/geo+json'},signal:signal?AbortSignal.any([signal,late]):late})
  if(!r.ok)throw Error(`${new URL(url).hostname} answered ${r.status}`)
  return r.json()
}

/** WMO codes in the words that the card knows. */
const SKY:Record<number,string>={0:'clear',1:'mainly clear',2:'partly cloudy',3:'overcast',45:'fog',48:'depositing rime fog',51:'light drizzle',53:'moderate drizzle',55:'dense drizzle',56:'light freezing drizzle',57:'dense freezing drizzle',
  61:'slight rain',63:'moderate rain',65:'heavy rain',66:'light freezing rain',67:'heavy freezing rain',71:'slight snow fall',73:'moderate snow fall',75:'heavy snow fall',77:'snow grains',80:'slight rain showers',81:'moderate rain showers',82:'violent rain showers',
  85:'slight snow showers',86:'heavy snow showers',95:'thunderstorm',96:'thunderstorm with slight hail',99:'thunderstorm with heavy hail'}
const STATES:Record<string,string>=Object.fromEntries('AL Alabama|AK Alaska|AZ Arizona|AR Arkansas|CA California|CO Colorado|CT Connecticut|DE Delaware|DC District of Columbia|FL Florida|GA Georgia|HI Hawaii|ID Idaho|IL Illinois|IN Indiana|IA Iowa|KS Kansas|KY Kentucky|LA Louisiana|ME Maine|MD Maryland|MA Massachusetts|MI Michigan|MN Minnesota|MS Mississippi|MO Missouri|MT Montana|NE Nebraska|NV Nevada|NH New Hampshire|NJ New Jersey|NM New Mexico|NY New York|NC North Carolina|ND North Dakota|OH Ohio|OK Oklahoma|OR Oregon|PA Pennsylvania|RI Rhode Island|SC South Carolina|SD South Dakota|TN Tennessee|TX Texas|UT Utah|VT Vermont|VA Virginia|WA Washington|WV West Virginia|WI Wisconsin|WY Wyoming'.split('|').map(s=>[s.slice(0,2),s.slice(3)]))
const SHORT=Object.fromEntries(Object.entries(STATES).map(([k,v])=>[v,k]))

export type Spot={name:string,latitude:number,longitude:number,us:boolean}
/** "Tucson", "Tucson, AZ" or "Paris, France". Of several with the name the one that fits what follows the comma, or else the largest. */
export async function spotOf(place:string,ask:Fetch,signal?:AbortSignal):Promise<Spot>{
  const [name,...rest]=place.split(',').map(s=>s.trim()).filter(Boolean), wanted=rest.map(r=>(STATES[r.toUpperCase()]??r).toLowerCase())
  if(!name)throw Error('Give a place')
  const found:any[]=(await ask(`https://geocoding-api.open-meteo.com/v1/search?${new URLSearchParams({name,count:'10',language:'en',format:'json'})}`,LIMITS.place,signal)).results??[]
  const fits=(r:any)=>wanted.every(w=>[r.admin1,r.admin2,r.country,r.country_code].some(x=>String(x??'').toLowerCase()===w)||w==='usa'&&r.country_code==='US')
  const best=found.filter(fits).sort((a,b)=>(b.population??0)-(a.population??0))[0]
  if(!best)throw Error(found.length?`There is no ${name} in ${rest.join(', ')}. Found: ${found.slice(0,4).map(r=>[r.name,r.admin1,r.country].filter(Boolean).join(', ')).join('; ')}`:`No place called ${name} was found`)
  const us=best.country_code==='US'
  return {name:[best.name,us?SHORT[best.admin1]??best.admin1:best.country].filter(Boolean).join(', '),latitude:best.latitude,longitude:best.longitude,us}
}

const SEVERITY=['Extreme','Severe','Moderate','Minor','Unknown']
/** "Saturday 5 AM", in the time of the place. */
const until=(iso:string|null|undefined,zone:string)=>{ const d=iso?new Date(iso):null; return d&&!Number.isNaN(+d)?d.toLocaleString('en-US',{weekday:'long',hour:'numeric',...(d.getMinutes()?{minute:'2-digit'}:{}),timeZone:zone}).replace(', ',' '):undefined }
const whole=(n:unknown)=>typeof n==='number'&&Number.isFinite(n)?Math.round(n):undefined
const bare=<T extends object>(o:T)=>Object.fromEntries(Object.entries(o).filter(([,v])=>v!==undefined&&v!==null))

/**
 * The sky of a day in one word. The service names the worst hour, and one grey hour made a sunny day overcast. So it is what most
 * hours of daylight have, unless rain or snow is likely: then that.
 */
export function skyOf(date:string,worst:number,rain:number|undefined,rise:string,set:string,h:{time:string[],weather_code:number[]}):string|undefined{
  if(worst>=51&&(rain??100)>=40)return SKY[worst]
  const count=new Map<number,number>()
  h.time.forEach((t,i)=>{ if(t.startsWith(date)&&t>=rise&&t<=set&&h.weather_code[i]<51)count.set(h.weather_code[i],(count.get(h.weather_code[i])??0)+1) })
  return SKY[[...count].sort((a,b)=>b[1]-a[1]||a[0]-b[0])[0]?.[0]??worst]
}

/** What the National Weather Service calls a day, in the words of the card. Rain counts only where it is likely. */
export function skySaid(short:string,rain:number|null|undefined):string|undefined{
  const t=short.toLowerCase(), wet=(rain??(/chance|isolated/.test(t)?0:100))>=40
  if(wet&&/thunder|t-?storm/.test(t))return 'thunderstorm'
  if(wet&&/snow|flurr|blizzard|sleet|wintry/.test(t))return /heavy/.test(t)?'heavy snow fall':/light/.test(t)?'slight snow fall':'moderate snow fall'
  if(wet&&/freezing rain|ice/.test(t))return 'light freezing rain'
  if(wet&&/rain|shower|drizzle/.test(t))return /drizzle/.test(t)?'moderate drizzle':/heavy/.test(t)?'heavy rain':/light/.test(t)?'slight rain':'moderate rain'
  if(/fog/.test(t))return 'fog'
  if(/mostly cloudy|partly sunny/.test(t))return 'mostly cloudy'
  if(/mostly (sunny|clear)|partly cloudy/.test(t))return 'mostly sunny'
  if(/sunny|clear/.test(t))return 'sunny'
  return /cloudy|overcast/.test(t)?'cloudy':undefined
}

export type Weather={data:Record<string,unknown>,facts:string,missing:string[]}
export async function weatherAt(spot:Spot,{days=5,unit='°F' as '°F'|'°C',ask=get,signal}:{days?:number,unit?:'°F'|'°C',ask?:Fetch,signal?:AbortSignal}={}):Promise<Weather>{
  const at=`${spot.latitude.toFixed(4)},${spot.longitude.toFixed(4)}`, missing:string[]=[], f=unit==='°F'
  const extra=async<T>(what:string,work:()=>Promise<T>):Promise<T|null>=>{ try { return await work() } catch(e){ if(signal?.aborted)throw e; missing.push(what); return null } }
  const url=`https://api.open-meteo.com/v1/forecast?${new URLSearchParams({latitude:String(spot.latitude),longitude:String(spot.longitude),timezone:'auto',forecast_days:'7',temperature_unit:f?'fahrenheit':'celsius',wind_speed_unit:f?'mph':'kmh',
    current:'temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_gusts_10m,relative_humidity_2m',daily:'temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code,wind_gusts_10m_max,sunrise,sunset,uv_index_max',hourly:'temperature_2m,precipitation_probability,weather_code,wind_gusts_10m'})}`
  const [now,alerts,words]=await Promise.all([ask(url,LIMITS.forecast,signal),
    spot.us?extra('official warnings',()=>ask(`https://api.weather.gov/alerts/active?point=${at}`,LIMITS.extra,signal)):null,
    spot.us?extra('the forecast in words',async()=>{ const p=await ask(`https://api.weather.gov/points/${at}`,LIMITS.extra,signal); return ask(p.properties.forecast,LIMITS.extra,signal) }):null])
  const c=now.current, d=now.daily, h=now.hourly
  // Where the National Weather Service speaks, the days are as it says: the warning and the words come from it too.
  const said=new Map<string,string|undefined>((words?.properties?.periods??[]).filter((p:any)=>p.isDaytime&&p.startTime).map((p:any)=>[String(p.startTime).slice(0,10),skySaid(String(p.shortForecast??''),p.probabilityOfPrecipitation?.value)]))
  const skies:(string|undefined)[]=d.time.map((t:string,i:number)=>said.get(t)??skyOf(t,d.weather_code[i],d.precipitation_probability_max?.[i],d.sunrise[i],d.sunset[i],h))
  const zone=String(now.timezone??'UTC'), wind=f?'mph':'km/h'
  const list:any[]=(alerts?.features??[]).map((a:any)=>a.properties).filter((a:any)=>a?.event&&a.status!=='Test'&&a.messageType!=='Cancel').sort((a:any,b:any)=>SEVERITY.indexOf(a.severity)-SEVERITY.indexOf(b.severity))
  const first=list[0]
  const data=bare({place:spot.name,at:c.time,zone:zone==='America/Phoenix'?undefined:zone,temp:whole(c.temperature_2m),feels:whole(c.apparent_temperature),sky:SKY[c.weather_code],wind:c.wind_speed_10m===undefined?undefined:`${whole(c.wind_speed_10m)} ${wind}`,unit,night:c.is_day===0?true:undefined,
    warning:first?bare({what:first.event,until:until(first.ends??first.expires,zone),by:String(first.senderName??'').replace(/ [A-Z]{2}$/,'')||undefined}):undefined,
    days:d.time.slice(0,Math.min(7,Math.max(1,days))).map((date:string,i:number)=>bare({date,high:whole(d.temperature_2m_max[i]),low:whole(d.temperature_2m_min[i]),rain:whole(d.precipitation_probability_max?.[i]),sky:skies[i]}))})
  const day=(date:string)=>new Date(date+'T12:00:00Z').toLocaleDateString('en-US',{weekday:'long',month:'short',day:'numeric',timeZone:'UTC'}), clock=(t:string)=>t.slice(11)
  const from=h.time.findIndex((t:string)=>t>=String(c.time).slice(0,13)+':00')
  const facts=[`${spot.name}, local time ${String(c.time).replace('T',' ')} (${zone}). Now ${whole(c.temperature_2m)}${unit}, feels like ${whole(c.apparent_temperature)}, ${SKY[c.weather_code]??'sky unknown'}, wind ${whole(c.wind_speed_10m)} ${wind} with gusts of ${whole(c.wind_gusts_10m)}, humidity ${whole(c.relative_humidity_2m)}%.`,
    'Days:',...d.time.map((t:string,i:number)=>`- ${i===0?'today, ':i===1?'tomorrow, ':''}${day(t)}: ${whole(d.temperature_2m_max[i])}/${whole(d.temperature_2m_min[i])}${unit}, ${skies[i]??''}, rain ${d.precipitation_probability_max?.[i]??'?'}%, gusts ${whole(d.wind_gusts_10m_max[i])} ${wind}, sun ${clock(d.sunrise[i])} to ${clock(d.sunset[i])}, UV ${whole(d.uv_index_max[i])??'?'}`),
    'Every three hours: '+h.time.map((t:string,i:number)=>({t,i})).slice(Math.max(0,from),Math.max(0,from)+48).filter(({t}:any)=>Number(t.slice(11,13))%3===0).map(({t,i}:any)=>`${t.slice(5,10)} ${t.slice(11,13)}h ${whole(h.temperature_2m[i])}° ${h.precipitation_probability[i]??'?'}% ${SKY[h.weather_code[i]]??''}`).join('; '),
    ...(words?.properties?.periods?['The National Weather Service says:',...words.properties.periods.slice(0,5).map((p:any)=>`- ${p.name}: ${p.detailedForecast}`)]:[]),
    ...(list.length?['Official warnings now:',...list.slice(0,4).map(a=>`- ${a.headline??a.event}${a.ends||a.expires?`, until ${until(a.ends??a.expires,zone)}`:''}. ${String(a.description??'').replace(/\s+/g,' ').slice(0,320)}`)]:spot.us&&!missing.includes('official warnings')?['No official warnings now.']:[]),
    ...(missing.length?[`Not reached in time: ${missing.join(', ')}. Say so if it matters for his question.`]:[]),
    'Sources: Open-Meteo'+(words||alerts?', National Weather Service':'')+'.'].join('\n')
  return {data,facts,missing}
}

export function registerWeather(pi:any,ask:Fetch=get){
  pi.registerTool({name:'weather',label:'Weather',
    description:'The weather at a place, now and for the next seven days, with the official warnings, on his own weather card. One call gets everything.',
    promptSnippet:'The weather at a place, with the finished card',
    promptGuidelines:['For any question about the weather now or in the next seven days call weather once, as your first step, and nothing else: no bash, no web, no chart, also when a hint says chart. Then answer his very question in one or two sentences and put the card under them. Look further only for what it does not have, such as how steady the air is for a telescope, the sea, or a day further ahead.'],
    parameters:Type.Object({
      place:Type.String({minLength:1,maxLength:120,description:'Town, with state or country if he named one: Tucson, AZ. For here, the town from get_location'}),
      latitude:Type.Optional(Type.Number({minimum:-90,maximum:90,description:'With longitude, when you have the exact place'})), longitude:Type.Optional(Type.Number({minimum:-180,maximum:180})),
      days:Type.Optional(Type.Integer({minimum:1,maximum:7,description:'Days on the card, from today. Default 5; at least as many as he asked about'})),
      unit:Type.Optional(Type.Union([Type.Literal('°F'),Type.Literal('°C')],{description:'Default °F'})),
    }),
    async execute(_id:string,a:any,signal:AbortSignal|undefined,_update:unknown,ctx:any){
      const began=Date.now(), exact=typeof a.latitude==='number'&&typeof a.longitude==='number'
      const spot:Spot=exact?{name:a.place.trim(),latitude:a.latitude,longitude:a.longitude,us:a.latitude>18&&a.latitude<72&&a.longitude>-180&&a.longitude<-65}:await spotOf(a.place,ask,signal)
      const w=await weatherAt(spot,{days:a.days??5,unit:a.unit??'°F',ask,signal}), fetched=Date.now()-began
      // His card is a tool of its own. Without it, or if it will not take the data, the answer still has all facts.
      let card=''
      try { const made=await ctx.executeTool('element',{action:'show',name:CARD,data:w.data}), said=(made?.result?.content??made?.content??[]).map((c:any)=>c.text??'').join('\n'); card=made?.isError?'':/\[\[element:[^\]]+\]\]/.exec(said)?.[0]??'' } catch(e){ if(signal?.aborted)throw e }
      return {content:[{type:'text',text:`${card?`His weather card is ready. Say the answer to his question in one or two sentences, then put ${card} on a line of its own. Don't write the card out.`:'His weather card could not be made. Say the answer in a few sentences.'}\n\n${w.facts}`}],
        details:{ms:Date.now()-began,fetched,card:!!card,missing:w.missing,place:spot.name}}
    }})
}
