import { randomUUID } from 'node:crypto'

// A turn can contain many screen calls, interleaved with unrelated work. Give it
// a stable identity even before its first message has reached the page.
export class ScreenActivity {
  private readonly calls=new Set<string>()
  private turn:string|null=null
  private timer?:NodeJS.Timeout
  private readonly publish:()=>void
  private readonly gap:number
  constructor(publish:()=>void,gap=3000){ this.publish=publish; this.gap=gap }
  get current(){ return this.calls.size||this.timer?this.turn:null }
  start(id:string){
    clearTimeout(this.timer); this.timer=undefined
    this.turn??=randomUUID()
    this.calls.add(id)
    this.publish()
  }
  end(id:string){
    if(!this.calls.delete(id)||this.calls.size)return
    this.timer=setTimeout(()=>{ this.timer=undefined; this.publish() },this.gap).unref()
  }
  reset(){
    clearTimeout(this.timer); this.timer=undefined
    this.calls.clear(); this.turn=null
  }
}
