import { homedir } from 'node:os'
import { join, isAbsolute } from 'node:path'
import { readFileSync, lstatSync } from 'node:fs'
import { z } from 'zod'

const home = homedir()
export const configPath = join(home,'.config/pi-remote-daemon/config.json')
const absolutePath = z.string().refine(value=>isAbsolute(value))
export const schema = z.object({
  bindHost:z.literal('127.0.0.1').default('127.0.0.1'),
  port:z.int().min(1024).max(65535).default(4173),
  codeRoot:absolutePath.default(join(home,'Code')),
  knowledgeRoot:absolutePath.default(join(home,'.pi/knowledge')),
  agentDir:absolutePath.default(join(home,'.pi/agent')),
  piDir:absolutePath.default(join(home,'.local/lib/node_modules/@earendil-works/pi-coding-agent')),
  bearerToken:z.string().regex(/^[a-f0-9]{64}$/),
  allowedTailscaleUsers:z.array(z.string().min(1)).default([]),
  maxConcurrentSessions:z.int().min(1).max(32).default(8),
  ringBufferSize:z.int().min(1).max(2000).default(2000)
}).strict()
export type Config = z.infer<typeof schema>
export function loadConfig(path=configPath) {
  const stat=lstatSync(path)
  if (!stat.isFile() || stat.uid!==process.getuid!() || (stat.mode & 0o077)) throw Error('Private user-owned 0600 config required')
  const result=schema.safeParse(JSON.parse(readFileSync(path,'utf8')))
  if (!result.success) throw Error('Invalid daemon configuration')
  return result.data
}
