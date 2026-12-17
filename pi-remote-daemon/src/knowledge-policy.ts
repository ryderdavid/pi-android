import { lstatSync, realpathSync } from 'node:fs'
import { basename, dirname, isAbsolute } from 'node:path'
import { z } from 'zod'
import { A2UI_FUNCTIONS } from './a2ui-catalog.ts'

// Chat (`knowledge`) workspace policy. The full app client drives this session, so conversational
// and read-only commands pass with validated arguments. Never accept caller-provided cwd, session
// directories, tools, extensions or anything that writes global Pi configuration, files outside the
// Chat session directory, or runs code. Unlisted commands throw; session.ts answers DENIED.

const empty=z.object({})
const text=(max:number)=>z.string().max(max)
const id=z.string().min(1).max(256)
const levels=z.enum(['off','minimal','low','medium','high','xhigh','max'])
// `persist:true` writes defaults into the Mac's settings.json.
const session_only=z.literal(false).optional().transform(()=>false)
const image=z.object({type:z.literal('image'),data:z.string().min(1).max(12_000_000).regex(/^[A-Za-z0-9+/]+={0,2}$/),
  mimeType:z.enum(['image/png','image/jpeg','image/gif','image/webp'])}).strict()
// `!` runs a shell, `/` expands extension, skill and prompt-template commands.
const prompt={message:z.string().max(32768).refine(s=>!/^[!/]/.test(s.trim()),'Commands are unavailable in Chat'),
  images:z.array(image).max(8).optional()}
const literal=<T extends z.ZodRawShape>(shape:T)=>z.object(shape)
  .refine((a:any)=>a.message.trim().length>0||a.images?.length,'Empty message')
const contentText=z.array(z.object({type:z.literal('text'),text:text(65536)}).strict()).max(64)
const anyArgs=z.record(z.string(),z.unknown())

// A2UI surfaces (openspec add-a2ui-chat-surfaces D5, D7, D11). The same limits as the host
// (sdk-host/commands/a2ui.mjs): an action carries only the context its component declares, and
// an agent function must be one `pi.chat/v1` declares. Unknown keys (a whole data model) are dropped.
const a2uiId=z.string().min(1).max(256)
const jsonWithin=(max:number)=>(v:unknown)=>Buffer.byteLength(JSON.stringify(v??null),'utf8')<=max
const a2uiRules:Record<string,Rule>={
  'a2ui.action':z.object({name:z.string().regex(/^[A-Za-z_][\w.-]{0,127}$/),surfaceId:a2uiId,sourceComponentId:a2uiId,
    context:z.record(z.string(),z.unknown()).refine(jsonWithin(16*1024),'context larger than 16 KiB').default({}),
    userMessage:text(2048).optional(),summary:text(160).optional(),supersedes:a2uiId.optional(),steer:z.boolean().optional(),
    timestamp:text(64).optional()}),
  'a2ui.error':z.object({surfaceId:a2uiId.nullable().default(null),fence:a2uiId.optional(),attempt:z.int().min(1).max(10).default(1),
    errors:z.array(text(400)).min(1).max(8),source:z.string().refine(v=>Buffer.byteLength(v,'utf8')<=12*1024,'source larger than 12 KiB').default('')}),
  'a2ui.call':z.object({surfaceId:a2uiId,callId:a2uiId,name:z.enum(A2UI_FUNCTIONS),
    args:z.record(z.string(),z.unknown()).refine(jsonWithin(4*1024),'args larger than 4 KiB').default({})}),
  'a2ui.cancel':z.object({callId:a2uiId}),
}

// A session file directly inside the Chat session directory (flat, no symlinks, `.jsonl`).
export function chatSessionFile(sessionDir:string|undefined, path:string, mustExist:boolean) {
  if(!sessionDir || !isAbsolute(path) || !path.endsWith('.jsonl') || basename(path).startsWith('.'))
    throw Error('Path outside the Chat session directory')
  const root=realpathSync(sessionDir)
  if(realpathSync(dirname(path))!==root) throw Error('Path outside the Chat session directory')
  const file=root+'/'+basename(path)
  let info
  try { info=lstatSync(file) } catch { if(mustExist) throw Error('Session not found'); return file }
  if(!info.isFile()) throw Error('Not a session file')
  return file
}

type Rule=z.ZodType|((value:unknown, sessionDir?:string)=>unknown)
const rules:Record<string,Rule>={
  'host.hello':empty,'host.ping':empty,'host.shutdown':empty,
  'session.snapshot':z.object({messages:z.boolean().default(true)}),
  'chat.send':literal({...prompt,behavior:z.enum(['steer','followUp']).optional()}),
  'session.prompt':literal({...prompt,streamingBehavior:z.enum(['steer','followUp']).optional()}),
  'session.steer':literal(prompt),
  'session.followUp':literal(prompt),
  'chat.stop':z.object({clearQueue:z.boolean().optional()}),
  'session.abort':empty,'session.clearQueue':empty,'session.abortCompaction':empty,'session.abortBranchSummary':empty,
  // parentSession and cwd are paths; the host stays in the Chat directory.
  'session.new':()=>({}),
  'session.switch':(v,dir)=>({sessionPath:chatSessionFile(dir,z.object({sessionPath:text(4096)}).parse(v).sessionPath,true)}),
  'session.forkFrom':(v,dir)=>({sourcePath:chatSessionFile(dir,z.object({sourcePath:text(4096)}).parse(v).sourcePath,true)}),
  'session.read':(v,dir)=>{
    const a=z.object({path:text(4096),mode:z.enum(['summary','branch','entries']).optional(),fromId:id.optional(),
      offset:z.int().min(0).optional(),limit:z.int().min(1).max(1000).optional()}).parse(v)
    return {...a,path:chatSessionFile(dir,a.path,true)}
  },
  'session.rename':(v,dir)=>{
    const a=z.object({path:text(4096),name:text(512)}).parse(v)
    return {...a,path:chatSessionFile(dir,a.path,true)}
  },
  'session.delete':(v,dir)=>({path:chatSessionFile(dir,z.object({path:text(4096)}).parse(v).path,true)}),
  'session.fork':z.object({entryId:id}),
  'session.clone':empty,
  'session.messages':empty,'session.stats':empty,'session.lastText':empty,'session.forkMessages':empty,'session.systemPrompt':empty,
  'session.entries':z.object({since:id.optional(),branchOnly:z.boolean().optional(),beforeId:id.optional(),
    limit:z.int().min(1).max(100000).optional(),maxChars:z.int().min(1).max(64_000_000).optional()}),
  'session.tree':z.object({flat:z.boolean().optional()}),
  'session.path':z.object({fromId:id.optional()}),
  'session.navigate':z.object({targetId:id,summarize:z.boolean().optional(),customInstructions:text(8192).optional(),
    replaceInstructions:z.boolean().optional(),label:text(512).optional()}),
  'session.name':z.object({name:text(512)}),
  'session.label':z.object({entryId:id,label:text(512).optional()}),
  'session.contextEdit':z.object({targetId:id,replacement:z.union([z.null(),z.object({content:contentText}).strict()])}),
  'session.compact':z.object({customInstructions:text(8192).optional()}),
  // Enabling or disabling retry writes settings.json; only cancelling a pending retry is allowed.
  'session.retry':z.object({abort:z.literal(true)}).strict(),
  'session.list':z.object({scope:z.enum(['current','all']).optional(),sortMode:z.enum(['threaded','recent','relevance']).optional(),
    nameFilter:z.enum(['all','named']).optional(),query:text(512).optional(),refresh:z.boolean().optional(),groupByCwd:z.boolean().optional()}),
  'session.list.cancel':empty,
  'model.list':z.object({all:z.boolean().optional(),provider:text(256).optional()}),
  'model.resolve':z.object({query:text(512)}),
  'model.set':z.object({provider:text(256),modelId:text(512),persist:session_only}),
  'model.cycle':z.object({direction:z.enum(['forward','backward']).optional(),persist:session_only}),
  'models.scoped':empty,
  'models.setScoped':z.object({models:z.array(z.object({provider:text(256),id:text(512),thinkingLevel:levels.optional()})).max(200)}),
  'thinking.levels':empty,
  'thinking.set':z.object({level:levels,persist:session_only}),
  'thinking.cycle':z.object({persist:session_only}),
  'queue.messages':empty,'tools.callable':empty,'cache.status':empty,
  'catalog.commands':empty,'catalog.tools':empty,'catalog.flags':empty,'catalog.diagnostics':empty,'catalog.changelog':empty,
  'catalog.commandCompletions':z.object({name:text(256),prefix:text(4096)}),
  // Built-in tool renderers (edit, read) may touch files; only the Chat tool is rendered.
  'render.tool':z.object({toolName:z.literal('knowledge_search')}).catchall(z.unknown()),
  'render.message':anyArgs,'render.entry':anyArgs,'render.markdown':anyArgs,
  'ui.respond':z.object({id,value:z.unknown(),cancelled:z.boolean().optional()}),
  'ui.input':z.object({surfaceId:id,data:text(65536)}),
  'ui.mouse':z.object({surfaceId:id,x:z.number(),y:z.number(),type:text(32).optional(),width:z.number().optional(),
    height:z.number().optional(),wheelDelta:z.number().optional()}),
  'ui.resize':z.object({width:z.number().optional(),height:z.number().optional(),surfaceId:id.optional(),reset:z.boolean().optional()}),
  'ui.close':z.object({surfaceId:id}),
  'ui.editorState':z.object({text:text(262144)}),
  'ui.setToolsExpanded':z.object({expanded:z.boolean()}),
  'ui.terminalInput':z.object({data:text(65536)}),
  'ui.openCustomEditor':empty,
  'ui.autocomplete':z.object({lines:z.array(text(65536)).max(10000),cursorLine:z.int(),cursorCol:z.int(),force:z.boolean().optional()}),
  'ui.autocompleteApply':z.object({lines:z.array(text(65536)).max(10000),cursorLine:z.int(),cursorCol:z.int(),prefix:text(4096),
    item:z.object({value:text(65536),label:text(4096),description:text(4096).optional()})}),
  'ui.palette':z.object({palette:z.record(z.string().max(128),text(128)),name:text(128).optional()}),
  'settings.reload':empty,
  'project.trustState':empty,
  ...a2uiRules,
}

// Open Chat (the owner chose a Chat folder): an ordinary Pi session with its normal tools, skills and
// connectors. The command whitelist above still applies, so settings, credentials, packages and
// resource files stay out of reach of the app client; only these three rules are relaxed.
const openPrompt={...prompt,message:z.string().max(32768).refine(s=>!s.trim().startsWith('!'),'Shell lines are unavailable in Chat')}
const openRules:Record<string,Rule>={
  'chat.send':literal({...openPrompt,behavior:z.enum(['steer','followUp']).optional()}),
  'session.prompt':literal({...openPrompt,streamingBehavior:z.enum(['steer','followUp']).optional()}),
  'session.steer':literal(openPrompt),
  'session.followUp':literal(openPrompt),
  'render.tool':anyArgs,
}

function openArgs(value:unknown, sessionDir?:string, open=false) {
  const sel=z.object({session:z.object({file:text(4096).optional(),id:z.string().regex(/^[\w-]{1,128}$/).optional(),
    continue:z.boolean().optional()}).optional()}).safeParse(value)
  const s=sel.success?sel.data.session:undefined
  let session:object={continue:true}
  if(s?.file)session={file:chatSessionFile(sessionDir,s.file,false)}
  else if(s?.id)session={id:s.id}
  if(open) return {trust:true,session}
  return {trust:false,session,tools:['knowledge_search'],
    builtins:{codemode:false,mcp:false,'tool-search':false},
    resources:{noExtensions:true,noSkills:true,noContextFiles:true,noPromptTemplates:true,noThemes:true}}
}

export function knowledgeRequest(frame:{cmd:string,id:string,args?:unknown}, sessionDir?:string, open=false) {
  const {cmd,id}=frame
  const value=frame.args??{}
  let args:unknown
  if(cmd==='session.open') args=openArgs(value,sessionDir,open)
  else {
    const rule=open&&Object.hasOwn(openRules,cmd)?openRules[cmd]:Object.hasOwn(rules,cmd)?rules[cmd]:undefined
    if(!rule) throw Error('Unsupported in Chat')
    args=typeof rule==='function'?rule(value,sessionDir):rule.parse(value)
  }
  return JSON.stringify({cmd,id,args})
}
