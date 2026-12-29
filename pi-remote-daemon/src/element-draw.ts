// A picture of one of the assistant's own cards, drawn by the owner's app before he shows it (openspec
// assistant-made-elements D9, D13). The package pi-elements asks over the event bus; without it nothing happens.
import { z } from 'zod'

/** The phone draws four looks one after the other. */
export const DRAW_MS=40_000
const surface=z.object({surfaceId:z.string().min(1).max(256),components:z.array(z.unknown()).min(1).max(200)}).passthrough().refine(s=>Buffer.byteLength(JSON.stringify(s))<=160*1024)
const LOOK=z.enum(['narrow','other','large','wide'])
/** What a phone sends back. Pictures are checked by their first bytes, since they go to the model as they are. */
export const drawn=z.union([
  z.object({error:z.string().max(40),message:z.string().max(400)}).strict(),
  z.object({
    pictures:z.array(z.object({look:LOOK,type:z.literal('image/jpeg'),base64:z.string().max(1_400_000).regex(/^\/9j\/[A-Za-z0-9+/]+={0,2}$/),width:z.number().int().positive().max(4000),height:z.number().int().positive().max(8000),cut:z.boolean().optional()}).strict()).min(1).max(4),
    faults:z.array(z.object({look:LOOK,what:z.enum(['cut_words','small_target','no_label']),where:z.string().max(120)}).strict()).max(40),
  }).strict(),
])
export type Drawn=z.infer<typeof drawn>
export const AWAY:Drawn={error:'phone_away',message:'The owner does not have this chat open on his phone, or his app is too old, so there is no picture. Nobody has seen how it looks.'}
export const readSurface=(args:unknown)=>surface.safeParse((args as any)?.surface)

/** In his process: passes the package's request on. */
export function registerDrawing(pi:any,call:(name:string,args:object,signal?:AbortSignal)=>Promise<any>){
  pi.events.on('element:draw',(q:any)=>{
    if(typeof q?.requestId!=='string')return
    q.claimed=true
    const answer=(value:unknown)=>pi.events.emit('element:drawn',{requestId:q.requestId,value})
    call('phone.draw',{surface:q.surface},q.signal).then(answer,e=>answer({error:'failed',message:String(e?.message??e).slice(0,400)}))
  })
}
