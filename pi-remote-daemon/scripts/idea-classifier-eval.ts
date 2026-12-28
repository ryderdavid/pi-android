// How well a decision model picks the Idea mode label (openspec auto-idea-mode). Uses the shipped question,
// bounds and threshold, with the Mac's own Pi credentials. Only the prompts in idea-classifier-prompts.json are sent.
//   node scripts/idea-classifier-eval.ts [provider/model ...] [--runs n]
import { readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { parseArgs } from 'node:util'
import { piInstall } from '../src/pi-install.ts'
import { DEFAULT_CLASSIFIER, QUESTION, TIMEOUT_MS, classifierState, modeFor } from '../src/idea-auto.ts'

type Fixture = { id: string, want: 'full' | 'coding' | 'plain', alsoOk?: string[], prompt: string, previousReply?: string }

const { values, positionals } = parseArgs({ allowPositionals: true, options: { runs: { type: 'string', default: '1' } } })
const piDir = process.env.PI_DIR ?? piInstall({ agentDir: join(homedir(), '.pi/agent') }).dir
const sdk = await import(pathToFileURL(join(piDir, 'dist/index.js')).href)
const runtime = await sdk.ModelRuntime.create()
const fixtures: Fixture[] = JSON.parse(readFileSync(join(import.meta.dirname, 'idea-classifier-prompts.json'), 'utf8'))
const effect = (mode: boolean | undefined) => mode === undefined ? 'plain' : mode ? 'full' : 'coding'

async function measure(id: string) {
  const slash = id.indexOf('/')
  const model = runtime.getModelOfType('classifier', id.slice(0, slash), id.slice(slash + 1))
  if (!model) return { model: id, error: 'not available' }
  const wrong: string[] = [], times: number[] = []
  // The two costly mistakes: the big catalog in a work run, and compact guidance for a design question.
  let right = 0, workToFull = 0, thinkingToCoding = 0, unsure = 0, errors = 0, cost = 0
  for (let run = 0; run < Number(values.runs); run++) for (const f of fixtures) {
    const entries = f.previousReply ? [{ type: 'message', message: { role: 'assistant', content: [{ type: 'text', text: f.previousReply }] } }] : []
    const from = performance.now()
    const result = await runtime.classify(model, { state: classifierState(f.prompt, entries), questions: { mode: QUESTION } })
    times.push(performance.now() - from)
    if (result.stopReason !== 'stop') { errors++; continue }
    cost += result.usage?.cost?.total ?? 0
    const answer = result.answers.mode
    const got = effect(modeFor(answer))
    if (got === 'plain' && answer.choice !== 'plain') unsure++
    if (got === f.want || f.alsoOk?.includes(got)) { right++; continue }
    if (f.want === 'coding' && got === 'full') workToFull++
    if (f.want === 'full' && got === 'coding') thinkingToCoding++
    wrong.push(`${f.id} want ${f.want}, got ${answer.choice} ${answer.probabilities[answer.choice].toFixed(2)}`)
  }
  times.sort((a, b) => a - b)
  const total = times.length
  return { model: id, right: `${right}/${total}`, workToFull, thinkingToCoding, unsure, errors,
    medianMs: Math.round(times[total >> 1]), p95Ms: Math.round(times[Math.floor(total * 0.95)]), late: times.filter(ms => ms > TIMEOUT_MS).length,
    usdPer1000: Number((cost / total * 1000).toFixed(4)), wrong }
}

for (const report of await Promise.all((positionals.length ? positionals : [DEFAULT_CLASSIFIER]).map(measure))) console.log(JSON.stringify(report, null, 2))
