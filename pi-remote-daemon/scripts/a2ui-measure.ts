// Task 0.3 (openspec add-a2ui-chat-surfaces): token cost and first-try validity of a2ui vs pi-ui
// with the Idea mode prompt. Run on the Mac that hosts Studio:
//
//   node scripts/a2ui-measure.ts [--model provider/id] [--pi /path/to/pi/dist/cli.js] [--runs 1]
//
// For each prompt in a2ui-measure-prompts.json it asks the model twice in a throwaway session with
// no tools — once for an a2ui surface, once for the same content as a pi-ui block — and reports the
// output tokens and whether the fence was valid on the first try. Validity here is structural (JSON
// lines, version, createSurface first, known components, every child id defined); the app's fold
// (A2uiSessionFold) is stricter only about limits.
import { spawnSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { resolve } from 'node:path'
import { piInstall } from '../src/pi-install.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { ideaPrompt } from '../src/idea-prompt.mjs'
import { A2UI_COMPONENTS, a2uiInstructions } from '../src/a2ui-catalog.ts'

const arg = (name: string) => { const i = process.argv.indexOf(`--${name}`); return i > 0 ? process.argv[i + 1] : undefined }
const pi = arg('pi') ?? resolve(piInstall({ agentDir: resolve(homedir(), '.pi/agent') }).dir, 'dist/cli.js')
const model = arg('model')
const runs = Number(arg('runs') ?? 1)
const prompts: { id: string, prompt: string }[] = JSON.parse(readFileSync(resolve(import.meta.dirname, 'a2ui-measure-prompts.json'), 'utf8'))
const BASIC = ['Text', 'Image', 'Icon', 'Row', 'Column', 'List', 'Card', 'Tabs', 'Modal', 'Divider', 'Button', 'TextField', 'CheckBox', 'ChoicePicker', 'Slider', 'DateTimeInput']
const KNOWN = new Set<string>([...BASIC, ...A2UI_COMPONENTS])

function ask(prompt: string) {
  const args = [pi, '-p', '--mode', 'json', '--no-session', '--no-tools', '--append-system-prompt', ideaPrompt({ surfaces: a2uiInstructions(), research: true })]
  if (model) args.push('--model', model)
  args.push(prompt)
  const out = spawnSync(process.execPath, args, { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 })
  let text = '', output = 0
  for (const line of out.stdout.split('\n')) {
    let e: any
    try { e = JSON.parse(line) } catch { continue }
    const m = e?.message
    if (e?.type === 'message_end' && m?.role === 'assistant') {
      text = (m.content ?? []).filter((c: any) => c.type === 'text').map((c: any) => c.text).join('')
      output += m.usage?.output ?? 0
    }
  }
  return { text, output }
}

function fence(text: string, lang: string) {
  const m = new RegExp('```' + lang + '\\n([\\s\\S]*?)\\n```').exec(text)
  return m ? m[1] : null
}

function validA2ui(body: string | null): string | null {
  if (!body) return 'no a2ui fence'
  const ids = new Set<string>(), refs: string[] = []
  let created = false
  for (const line of body.split('\n').filter(l => l.trim())) {
    let msg: any
    try { msg = JSON.parse(line) } catch { return 'not JSON lines' }
    if (msg.version !== '1.0') return 'missing version 1.0'
    const comps = msg.createSurface?.components ?? msg.updateComponents?.components ?? []
    if (msg.createSurface) created = true
    for (const c of comps) {
      ids.add(c.id)
      const name = String(c.component ?? '').replace(/^pi\./, '')
      if (!KNOWN.has(name)) return `unknown component ${c.component}`
      for (const key of ['child', 'trigger', 'content']) if (typeof c[key] === 'string') refs.push(c[key])
      if (Array.isArray(c.children)) refs.push(...c.children)
      else if (c.children?.componentId) refs.push(c.children.componentId)
    }
  }
  if (!created) return 'no createSurface'
  if (!ids.has('root')) return 'no root'
  const missing = refs.find(r => !ids.has(r))
  return missing ? `undefined child ${missing}` : null
}

function validPiUi(body: string | null): string | null {
  if (!body) return 'no pi-ui fence'
  try { return JSON.parse(body).type ? null : 'no type' } catch { return 'not JSON' }
}

const rows: string[] = ['id | a2ui tokens | a2ui valid | pi-ui tokens | pi-ui valid']
let a2uiTokens = 0, piTokens = 0, a2uiOk = 0, piOk = 0, n = 0
for (const p of prompts) for (let r = 0; r < runs; r++) {
  const a = ask(`${p.prompt}\n\nAnswer with one a2ui surface (catalogId pi.chat/v1) and a sentence of prose.`)
  const b = ask(`${p.prompt}\n\nAnswer with one pi-ui block for the same content and a sentence of prose.`)
  const va = validA2ui(fence(a.text, 'a2ui')), vb = validPiUi(fence(b.text, 'pi-ui'))
  rows.push(`${p.id} | ${a.output} | ${va ?? 'yes'} | ${b.output} | ${vb ?? 'yes'}`)
  a2uiTokens += a.output; piTokens += b.output; a2uiOk += va ? 0 : 1; piOk += vb ? 0 : 1; n++
}
rows.push(`TOTAL (${n}) | ${a2uiTokens} | ${a2uiOk}/${n} | ${piTokens} | ${piOk}/${n}`)
rows.push(`a2ui / pi-ui output tokens: ${(a2uiTokens / Math.max(1, piTokens)).toFixed(2)}x; instructions add ~${Math.round(a2uiInstructions().length / 4)} prompt tokens`)
console.log(rows.join('\n'))
