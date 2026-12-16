import { z } from 'zod'

// Never accept caller-provided cwd, session directories, tools or extension flags.
export function knowledgeRequest(frame: {cmd:string,id:string,args?:unknown}) {
  const {cmd,id}=frame
  const value=frame.args??{}
  let args:unknown
  switch(cmd) {
    case 'session.open':
      args={trust:false,session:{continue:true},tools:['knowledge_search'],
        builtins:{codemode:false,mcp:false,'tool-search':false},
        resources:{noSkills:true,noContextFiles:true,noPromptTemplates:true}}
      break
    case 'chat.send':
      args=z.object({message:z.string().trim().min(1).max(32768).refine(s=>!/^[!/]/.test(s)),
        behavior:z.enum(['steer','followUp']).optional()}).strict().parse(value)
      break
    case 'thinking.set':
      args=z.object({level:z.enum(['off','minimal','low','medium','high','xhigh','max'])}).strict().parse(value)
      break
    case 'session.snapshot':
      args={messages:true}
      break
    case 'session.new':
    case 'session.messages':
    case 'session.abort':
    case 'chat.stop':
    case 'host.shutdown':
    case 'host.hello':
      args={}
      break
    default: throw Error('Unsupported Knowledge command')
  }
  return JSON.stringify({cmd,id,args})
}
