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
  description:optionalText
})
const line=(s:string|null|undefined,limit:number)=>(s??'').replace(/\s+/g,' ').trim().slice(0,limit)
const join=(parts:(string|null|undefined)[])=>parts.filter(Boolean).join(' · ')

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
  return z.array(calendar).parse(data).slice(0,12).map(event=>({
    title:line(event.title,180)||'Untitled event',
    text:[join([line(event.start,48),line(event.end,48),line(event.timeZone,64),line(event.location,180)]),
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
