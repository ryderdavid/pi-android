import { z } from 'zod'

// Local Fastmail MCP returns JMAP envelopes or CalDAV events as a JSON array
// inside a text content block. Keep only the fields used by the reader.
const optionalText=z.string().nullish()
const identity=z.string().trim().min(1).max(1024)
const mail=z.object({
  id:identity,isDraft:z.boolean().optional(),subject:optionalText,receivedAt:optionalText,preview:optionalText,
  from:z.array(z.object({name:optionalText,email:optionalText})).nullish(),
  keywords:z.record(z.string(),z.boolean()).optional()
})
const calendar=z.object({
  id:identity,timeZone:optionalText,title:optionalText,start:optionalText,end:optionalText,location:optionalText,
  // The hosted service has these instead of an end and one place.
  duration:optionalText,isAllDay:z.boolean().nullish(),locations:z.array(z.unknown()).nullish(),
  description:optionalText
})
const line=(s:string|null|undefined,limit:number)=>(s??'').replace(/\s+/g,' ').trim().slice(0,limit)
const join=(parts:(string|null|undefined)[])=>parts.filter(Boolean).join(' · ')

const local=(s:string)=>/^(\d{4}-\d\d-\d\d)(?:T(\d\d:\d\d(?::\d\d)?))?$/.exec(s)
/** [start] on its own clock plus an ISO duration, in the same form. Null when either says something else. */
export function endOf(start:string|null|undefined,duration:string|null|undefined){
  const at=local(start??''), d=/^P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$/.exec(duration??'')
  if(!at||!d||!d.slice(1).some(Boolean))return null
  const [w,days,h,m,s]=d.slice(1).map(v=>Number(v??0))
  // Reckoned as if it were UTC, so that no clock change of this Mac gets into it.
  return new Date(Date.parse(`${at[1]}T${at[2]??'00:00:00'}Z`)+(((w*7+days)*24+h)*60+m)*60_000+s*1000).toISOString().slice(0,19)
}
const place=(e:z.infer<typeof calendar>)=>e.location??e.locations?.map(l=>typeof l==='string'?l:String((l as any)?.name??(l as any)?.title??'')).find(Boolean)
/** When an entry is. An all-day one has its last day, not the midnight after it. */
function when(e:z.infer<typeof calendar>){
  const end=e.end??endOf(e.start,e.duration)
  if(!e.isAllDay)return [line(e.start,48),line(end,48),line(e.timeZone,64)]
  const last=end&&local(end)?new Date(Date.parse(end.slice(0,10)+'T00:00:00Z')-86_400_000).toISOString().slice(0,10):''
  const first=(e.start??'').slice(0,10)
  return [first,last>first?last:'','all day']
}
export const CALENDAR_MOST=200

export function fastmailItems(source:'mail'|'calendar',body:string){
  const data:unknown=JSON.parse(body)
  if(source==='mail'){
    return z.array(mail).parse(data).filter(m=>!m.isDraft&&!m.keywords?.$draft).slice(0,5).map(m=>{
      const sender=m.from?.[0]
      return {
        title:line(m.subject,180)||'No subject',
        text:[join([line(sender?.name,120)||line(sender?.email,160),line(m.receivedAt,48)]),
          line(m.preview,600)].filter(Boolean).join('\n'),
        citation:'Fastmail · '+line(m.id,180)
      }
    })
  }
  return z.array(calendar).parse(data).slice(0,CALENDAR_MOST).map(event=>({
    title:line(event.title,180)||'Untitled event',
    text:[join([...when(event),line(place(event),180)]),
      line(event.description,400)].filter(Boolean).join('\n'),
    citation:join(['Fastmail Calendar',line(event.id,180),line(event.start,48)])
  }))
}

export type SourceProblem='mail_auth'|'calendar_setup'|'calendar_auth'|'unavailable'
export function sourceProblem(source:string,error:unknown):SourceProblem {
  const message=error instanceof Error?error.message:''
  if(source==='calendar'&&/CalDAV not configured/i.test(message))return 'calendar_setup'
  if((source==='mail'||source==='calendar')&&/\b401\b|unauthori[sz]ed/i.test(message))
    return source==='mail'?'mail_auth':'calendar_auth'
  return 'unavailable'
}
