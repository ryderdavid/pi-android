// The chats of the board `chat-cards`, for crew-lab with LAB_CARDS=1 (openspec chat-cards): chats to be opened by a card, and
// chats that hold the cards. Ids are fixed, so that a test can open them. The words are the board's.
import { mkdirSync, utimesSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { putAttention } from '../src/attention.ts'
import { changeLibrary } from '../src/library-state.ts'

const id=(n:number)=>`00000000-0000-4000-8000-0000000000${String(n).padStart(2,'0')}`
export const CARDS={hide:id(1),start:id(2),glow:id(3),quotes:id(4),tide:id(5),old:id(6),lost:id(7),one:id(11),many:id(12),gone:id(13),long:id(14)}
const card=(surface:string,...names:(keyof typeof CARDS)[])=>'```a2ui\n'+JSON.stringify({version:'1.0',createSurface:{surfaceId:surface,catalogId:'pi.chat/v1',components:[{id:'root',component:'Chats',ids:names.map(n=>CARDS[n])}]}})+'\n```'
const TOP='All seven checks are confirmed, thank you. The crew, the four tabs and the new Sessions page are signed off, and their tasks are closed.\n\nOne bug I found along the way is still open: text you type for the third mail on a mail card can disappear before you send it. It was there before this work and is filed as `pia-2m2`.'

export function seedCards(l:{agentDir:string,code:string,scratch:string}){
  const to=join(l.agentDir,'sessions','--cards--'), app=join(l.code,'pi-android'), H=3_600_000
  for(const d of [to,app,join(l.code,'thought-catalog'),join(l.code,'composer-without-glow-and-a-long-branch-name')])mkdirSync(d,{recursive:true})
  const chat=(name:keyof typeof CARDS,title:string,cwd:string,hours:number,...said:string[])=>{
    const ms=Date.now()-hours*H-60_000, at=new Date(ms).toISOString(), file=join(to,at.replace(/[:.]/g,'-')+'_'+CARDS[name]+'.jsonl')
    let n=0; const add=(e:object)=>{ const own=(0xb0000000+ ++n).toString(16); return {...e,id:own,parentId:n>1?(0xb0000000+n-1).toString(16):null,timestamp:at} }
    const message=(role:string,text:string)=>add({type:'message',message:{role,timestamp:ms,content:[{type:'text',text}],...(role==='assistant'?{api:'openai-completions',provider:'lab',model:'s',stopReason:'stop',
      usage:{input:1,output:1,cacheRead:0,cacheWrite:0,totalTokens:2,cost:{input:0,output:0,cacheRead:0,cacheWrite:0,total:0}}}:{})}})
    // What the owner said starts with a mark.
    const lines=[{type:'session',version:3,id:CARDS[name],timestamp:at,cwd},...said.map(t=>t.startsWith('> ')?message('user',t.slice(2)):message('assistant',t)),add({type:'session_info',name:title})]
    writeFileSync(file,lines.map(x=>JSON.stringify(x)).join('\n')+'\n'); utimesSync(file,ms/1000,ms/1000)
    return {file,ms}
  }
  const needs=(name:keyof typeof CARDS,kind:'answer'|'done',text:string,{file,ms}:{file:string,ms:number})=>putAttention(l.agentDir,{id:CARDS[name],kind,at:ms,name:null,text,workspaceId:'repo:pi-android',sessionFile:file} as any)
  chat('hide','Hide computer use session to button',l.scratch,1,"> The assistant should hide his computer use session when he's not actively using it and I should also be able to hide it to a little computer button when I want",
    'The changes are committed on `tuck-agent-computer`, not on `main` or installed on your phone.\n\n'+'All four simulated phone checks passed. The preview hides when the work is over, and closing it doesn’t dismiss a pending request.\n\n'.repeat(4))
  needs('start','answer','Keep the project pill in its corner while you write?',chat('start','Attachments button for the start field',app,24,'> The message box of a new chat needs an attachments button','Keep the project pill in its corner while you write?'))
  chat('glow','Composer without the glow, and why the text behind it looked darker than the rest of the page',join(l.code,'composer-without-glow-and-a-long-branch-name'),144,'> the glow around the message box has to go','The message box has no glow any more, and nothing darkens above it.')
  needs('quotes','done','You can select several paragraphs and quote them into the message box.',chat('quotes','Quote a part of an answer',app,48,'> let me quote only a part of an answer','You can select several paragraphs and quote them into the message box.'))
  chat('tide','Tide app: next low water',join(l.code,'thought-catalog'),96,'> show me the next low water first','Which harbour should be first?')
  chat('old','Tide app, first idea',l.scratch,504,'> an app for the tides','A small app that says when to go to the beach.')
  changeLibrary(l.agentDir,[{op:'cards-lab',kind:'archive',id:CARDS.old} as any])
  chat('one','Crew, tabs and chat links',app,3,'> Everything works',TOP,"> I asked somewhere that the assistant's computer bar should be hidable. Can you look which session has that?",
    'Found it. You asked today at 3:05 PM.\n\n'+card('cards-one','hide')+'\n\nIt\'s built, but not on your phone yet. The Android check hit its time limit while compiling, so that chat couldn\'t confirm the app part works.\n\nTo get it finished, open it and write “carry on”.')
  chat('many','Crew, tabs and chat links',app,4,'> Everything works',TOP,"> Where did we talk about the message box? I don't remember which chat that was.",
    'Three chats are about it. The first one is the most likely, because you sent a screenshot of the message box there.\n\n'+card('cards-many','start','glow','quotes')+"\n\nIf it's none of these, tell me a word you used and I'll look again.")
  chat('gone','Crew, tabs and chat links',app,5,'> Everything works',TOP,'> And where was the tide app?','In these two. The older one is in your archive.\n\n'+card('cards-gone','tide','old'),'> And yesterday?','Yesterday I also showed you this one:\n\n'+card('cards-lost','lost'))
  const more=(n:number)=>[...Array(n)].flatMap((_,i)=>[`> Question ${i} about something else`,`Answer ${i}. `+'It has a few lines of text. '.repeat(6)])
  chat('long','A long chat',app,6,...more(30),'> Where was the attachments button?','It was in this one.\n\n'+card('cards-long','start')+'\n\nThe rest is as it was.',...more(20))
}
