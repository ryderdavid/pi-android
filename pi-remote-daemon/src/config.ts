import { homedir } from 'node:os'
import { dirname, join, isAbsolute } from 'node:path'
import { readFileSync, lstatSync } from 'node:fs'
import { z } from 'zod'
import { DEFAULT_CONFIRM_TOOLS } from './confirm-gate.ts'
import { DEFAULT_CLASSIFIER } from './idea-auto.ts'

const home = homedir()
// PI_DAEMON_CONFIG points a daemon at another config (tests of the rollout script).
export const configPath = process.env.PI_DAEMON_CONFIG ?? join(home,'.config/pi-remote-daemon/config.json')
const absolutePath = z.string().refine(value=>isAbsolute(value))
export const schema = z.object({
  bindHost:z.literal('127.0.0.1').default('127.0.0.1'),
  port:z.int().min(1024).max(65535).default(4173),
  codeRoot:absolutePath.default(join(home,'Code')),
  knowledgeRoot:absolutePath.default(join(home,'.pi/knowledge')),
  sessionRoot:absolutePath.optional(),
  // Files attached on the phone (openspec upload-attachments). Default: ~/.pi/attachments.
  attachmentsRoot:absolutePath.optional(),
  maxAttachmentBytes:z.int().min(1).max(16*1024**3).default(2*1024**3),
  agentDir:absolutePath.default(join(home,'.pi/agent')),
  // Another installation of Pi. Default: the one Pi's native installer marks as current (pi-install.ts).
  piDir:absolutePath.optional(),
  bearerToken:z.string().regex(/^[a-f0-9]{64}$/),
  projectEpics:z.record(z.string(),z.string().regex(/^[A-Za-z0-9][A-Za-z0-9.-]{0,99}$/)).default({'pi-android':'personal-swba'}),
  watchedProjects:z.array(z.string().regex(/^[a-zA-Z0-9][a-zA-Z0-9_.-]{0,100}$/)).max(32).default(['pi-android']),
  briefings:z.object({
    pullRequests:z.array(z.string().regex(/^[a-zA-Z0-9][a-zA-Z0-9-]{0,38}\/[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,99}$/)).max(8).default([]),
    calendar:z.boolean().default(false),
    mailQueries:z.array(z.string().trim().min(1).max(160)).max(6).default([]),
    research:z.array(z.object({source:z.enum(['notes','web']),query:z.string().trim().min(1).max(160)}).strict()).max(8).default([])
  }).strict().prefault({}),
  // Web search knowledge_search may offer (every session). local: the owner's MCP in web-search.json.
  // exa: the public Exa MCP; the model's query text leaves the Mac. Default off.
  // perplexity: Perplexity's Search API with the owner's key, which web-search-key.json says where to find in 1Password.
  chatWebSearch:z.enum(['off','local','exa','perplexity']).default('off'),
  /** Painted plates in Research (openspec research-pages D12): dollars for a day, and how many versions at once. */
  researchPainting:z.object({perDay:z.number().min(0).max(100).optional(),versions:z.number().int().min(1).max(4).optional()}).strict().optional(),
  // The decision model (provider/model) that chooses Idea mode for each message (auto-idea-mode). The message and
  // the end of the previous reply go to its provider. off: only goal runs switch the mode.
  ideaClassifier:z.union([z.literal('off'),z.string().max(200).regex(/^[a-z0-9-]+\/\S+$/)]).default(DEFAULT_CLASSIFIER),
  // The decision model that suggests to the assistant which specialist a message belongs to (openspec assistant-crew D6). The
  // message, the end of the reply before it and the titles of open side conversations go to its provider.
  crewRouter:z.union([z.literal('off'),z.string().max(200).regex(/^[a-z0-9-]+\/\S+$/)]).default(DEFAULT_CLASSIFIER),
  crewTimes:z.object({readyMs:z.int(),ackMs:z.int(),restMs:z.int(),graceMs:z.int()}).partial().strict().optional(),
  // D14: tools that run in Scratch only after the owner confirms a card built from the real call (name globs).
  chatConfirmTools:z.array(z.string().min(1).max(128)).max(64).default([...DEFAULT_CONFIRM_TOOLS]),
  allowedTailscaleUsers:z.array(z.string().min(1)).default([]),
  maxConcurrentSessions:z.int().min(1).max(32).default(8),
  // The Obsidian vault that "Save to notes" writes to. Default: the one that the search of notes reads.
  notesVault:absolutePath.optional(),
  // How long an unused research session is kept ready (openspec add-research-tab D11). 0: none is.
  researchSpareMs:z.int().min(0).max(86400000).default(2*3600000),
  // OpenSpec CLI for continue handoffs: a binary or an openspec.js run with this Node. Default: the pinned
  // @fission-ai/openspec dependency shipped with the daemon.
  openspecCli:absolutePath.optional(),
  // Retired with the Chat mode (unify-chat-into-idea-mode): still accepted so existing configs load, ignored.
  chatImplementation:z.enum(['builtin','package']).default('builtin'),
  chatPackagePath:absolutePath.optional(),
  ringBufferSize:z.int().min(1).max(2000).default(2000),
  // A newer daemon moves idle sessions off the previous one (migrate-sessions-on-daemon-rollout).
  adoptSessions:z.boolean().default(true),
  // Where the owner's agent is configured (openspec add-agent-chat). loadConfig: beside the configuration file.
  agentFiles:absolutePath.optional(),
  /** For tests: how patiently the assistant's chat is kept open (assistant.ts). */
  assistantTimes:z.object({pauses:z.array(z.int().min(0)).min(1),steadyMs:z.int(),readyMs:z.int(),lockMs:z.int(),ackMs:z.int().optional(),haltMs:z.int().optional()}).strict().optional(),
  agentRetryMs:z.int().min(20).max(60000).default(1000),
  agentLingerMs:z.int().min(20).max(1800000).default(180000),
  adoptIntervalMs:z.int().min(50).max(600000).default(10000),
  // A session moves only after this long with no turn, terminal or frame.
  handoverQuietMs:z.int().min(0).max(600000).default(20000),
  // A turn counts as finished for the owner after this long without another one (openspec chat-attention D4).
  attentionSettleMs:z.int().min(0).max(60000).default(2000)
}).strict()
export type Config = z.infer<typeof schema>
export function loadConfig(path=configPath) {
  const stat=lstatSync(path)
  if (!stat.isFile() || stat.uid!==process.getuid!() || (stat.mode & 0o077)) throw Error('Private user-owned 0600 config required')
  const result=schema.safeParse(JSON.parse(readFileSync(path,'utf8')))
  if (!result.success) throw Error('Invalid daemon configuration')
  // Only the real entry points come through here, so a test never finds the owner's own agent.
  return {...result.data,agentFiles:result.data.agentFiles??dirname(path)}
}
