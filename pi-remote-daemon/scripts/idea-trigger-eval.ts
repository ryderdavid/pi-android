// Measure unprompted Idea adoption, not compliance with an output-format request.
// Run with Node 24. One invocation of Pi per trial, with normal tools, auth and context files.
import { piInstall } from '../src/pi-install.ts'
import { execFile } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { existsSync, mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from 'node:fs'
import { homedir, tmpdir } from 'node:os'
import { dirname, join, resolve, sep } from 'node:path'
import { parseArgs, promisify } from 'node:util'
import { A2UI_COMPONENTS } from '../src/a2ui-catalog.ts'

const help = `Usage: node scripts/idea-trigger-eval.ts [options]
  --model <provider/id>  Repeat or comma-separate models (default: Pi's selection)
  --pi <path>            Pi CLI script or executable (default: ~/.local installation)
  --runs <n>             Repetitions per prompt, bulb setting and model (default: 1)
  --bucket <name>        scratch-positive, project-positive, plain-negative, coding-turn, multi-turn, progress, yes-no
  --id <id>              Only this fixture (still runs both settings for bulb: both)
  --out <json-path>      Save metrics and per-trial diagnostics, not transcripts
  --variant <label>      Report label only, e.g. baseline or candidate (default: current)
  --concurrency <n>      Maximum simultaneous Pi processes (default: 3)
  --help                 Show this help without calling Pi

Uses live tools and agent settings. Sessions are in memory or temporary files.
Recall requires a valid, acceptable type. False draws count even malformed attempts.
Mermaid is informational only. Failed requests are excluded and cause a nonzero exit.`

type Bulb = 'on' | 'off'
type Fixture = {
  id: string, bucket: string, context: 'scratch' | 'project', bulb: Bulb | 'both', prompt: string,
  priorTurns?: { user: string, assistant: string }[], expectVisual: boolean, acceptableTypes?: string[]
  /** Types that must not be drawn, e.g. a Proceed button when nothing is left. */
  forbiddenTypes?: string[]
}
type Trial = { fixture: Fixture, model: string, bulb: Bulb, run: number }
type Block = { language: 'pi-ui' | 'a2ui', types: string[], error?: string }
type Score = { blocks: Block[], mermaid: number, markdownTables: number }

const repo = resolve(import.meta.dirname, '../..')
const extension = resolve(import.meta.dirname, '../src/idea-extension.mjs')
const codeRoot = dirname(repo)
const agentDir = join(homedir(), '.pi/agent')
const defaultPi = join(piInstall({ agentDir }).dir, 'dist/cli.js')
const exec = promisify(execFile)

// Keep project instructions out of Scratch. Honor Studio's configured folder when available.
function scratchDir(fallback: string) {
  try {
    const { folder } = JSON.parse(readFileSync(join(agentDir, 'pi-studio-chat.json'), 'utf8'))
    const path = realpathSync(resolve(codeRoot, folder))
    if (path.startsWith(realpathSync(codeRoot) + sep)) return path
  } catch { /* no configured Scratch folder */ }
  const knowledge = join(homedir(), '.pi/knowledge')
  return existsSync(knowledge) ? knowledge : fallback
}

// SDK session v3. Both storedIdea() and the SDK read the branch ending at the last entry.
function sessionArgs({ fixture, bulb, model }: Trial, cwd: string, dir: string) {
  const override = (bulb === 'on') !== (fixture.context === 'scratch')
  if (!override && !fixture.priorTurns?.length) return ['--no-session']
  const path = join(dir, 'session.jsonl')
  let time = Date.now() - 1000
  const lines = [JSON.stringify({ type: 'session', version: 3, id: randomUUID(), cwd, timestamp: new Date(time).toISOString() })]
  let parentId: string | null = null
  function append(entry: object) {
    const id = randomUUID().slice(0, 8)
    lines.push(JSON.stringify({ id, parentId, timestamp: new Date(++time).toISOString(), ...entry }))
    parentId = id
  }
  append({ type: 'custom', customType: 'idea.mode', data: { on: bulb === 'on' } })
  const tokens = { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 }
  const [provider, ...name] = model.split('/')
  for (const { user, assistant } of fixture.priorTurns ?? []) {
    append({ type: 'message', message: { role: 'user', content: [{ type: 'text', text: user }], timestamp: time + 1 } })
    append({ type: 'message', message: {
      role: 'assistant', content: [{ type: 'text', text: assistant }], timestamp: time + 1, stopReason: 'stop',
      api: 'fixture', provider: provider || 'fixture', model: name.join('/') || 'fixture',
      usage: { ...tokens, totalTokens: 0, cost: { ...tokens, total: 0 } },
    } })
  }
  writeFileSync(path, lines.join('\n') + '\n', { mode: 0o600 })
  return ['--session', path]
}

const text = (s: unknown): s is string => typeof s === 'string' && !!s.trim()
const list = (v: unknown, valid: (item: any) => boolean) => Array.isArray(v) && v.length > 0 && v.every(valid)
const sketchElements = new Set(['bar', 'search', 'text', 'row', 'button', 'chips', 'image', 'divider', 'field'])

// Check the required fields taught by Idea, including kind, edges and summary even where
// GenUiParser.kt can render a fallback. Accept its string choices and legacy comparison rows.
function validatePiUi(body: string, types: Set<string>) {
  const o = JSON.parse(body)
  const type = text(o?.type) ? o.type.trim().toLowerCase() : ''
  if (type) types.add(`pi-ui:${type}`)
  if (type === 'choice' && Array.isArray(o.options) && o.options.map((i: any) => i?.label ?? i).join('/') === 'Yes/No') types.add('card:yes-no')
  switch (type) {
    case 'comparison':
      return list(o.columns, text) && list(o.rows, r => Array.isArray(r)
        ? text(r[0]) && r.length === o.columns.length + 1
        : text(r?.label) && Array.isArray(r.cells) && r.cells.length === o.columns.length) ? undefined : 'invalid columns/rows'
    case 'steps': return list(o.items, i => text(i?.label)) ? undefined : 'invalid items'
    case 'choice': return list(o.options, i => text(i) || text(i?.label)) ? undefined : 'invalid options'
    case 'chart':
      return ['bar', 'line', 'scatter'].includes(o.kind) && list(o.points, p => Number.isFinite(p?.value)
        && (o.kind !== 'scatter' || Number.isFinite(p.x))) ? undefined : 'invalid kind/points'
    case 'flow': {
      if (!list(o.nodes, n => (text(n?.id) || Number.isInteger(n?.id)) && text(n.label))) return 'invalid nodes'
      const ids = new Set(o.nodes.map((n: { id: string | number }) => n.id))
      return Array.isArray(o.edges) && o.edges.every((e: any) => ids.has(e?.from) && ids.has(e?.to)) ? undefined : 'invalid edges'
    }
    case 'sketch': return list(o.elements, e => sketchElements.has(e?.el)) ? undefined : 'invalid elements'
    case 'brief': return text(o.title) && text(o.summary) ? undefined : 'missing title/summary'
    case 'sources': return list(o.items, i => Number.isInteger(i?.n) && i.n >= 0 && text(i.title)) ? undefined : 'invalid sources'
    case 'move': return text(o.project) ? undefined : 'missing project'
    default: return 'unknown or missing type'
  }
}

const BASIC = ['Text', 'Image', 'Icon', 'Row', 'Column', 'List', 'Card', 'Tabs', 'Modal', 'Divider', 'Button', 'TextField', 'CheckBox', 'ChoicePicker', 'Slider', 'DateTimeInput']
const KNOWN = new Set([...BASIC, ...A2UI_COMPONENTS])
const basicCatalog = 'https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json'

function validateA2ui(body: string, types: Set<string>) {
  // Resolve forward references only after all JSONL updates, and only within their own surface.
  const surfaces = new Map<string, { catalog: string, refs: Map<string, unknown[]> }>()
  for (const line of body.split('\n').filter(text)) {
    const msg = JSON.parse(line)
    if (msg?.version !== '1.0') return 'missing version 1.0'
    const ops = ['createSurface', 'updateComponents', 'updateDataModel', 'deleteSurface'].filter(k => k in msg)
    if (ops.length !== 1) return 'expected one surface operation'
    const op = ops[0], data = msg[op], id = data?.surfaceId
    if (!text(id)) return 'missing surfaceId'
    if (op === 'createSurface') {
      if (surfaces.has(id)) return 'duplicate surface'
      const catalog = data.catalogId ?? 'pi.chat/v1'
      if (catalog !== 'pi.chat/v1' && catalog !== basicCatalog) return 'unknown catalog'
      surfaces.set(id, { catalog, refs: new Map() })
    }
    const surface = surfaces.get(id)
    if (!surface) return 'expected createSurface first'
    if (op === 'deleteSurface') { surfaces.delete(id); continue }
    if (op === 'updateDataModel') continue
    const components = op === 'createSurface' ? data.components ?? [] : data.components
    if (!Array.isArray(components)) return 'invalid components'
    for (const c of components) {
      if (!text(c?.id) || !text(c.component)) return 'missing component id/name'
      const name = c.component.replace(/^pi\./, '')
      const catalog = c.catalogId ?? surface.catalog
      if (!(catalog === basicCatalog ? BASIC.includes(name) : catalog === 'pi.chat/v1' && KNOWN.has(name))) return 'unknown component'
      types.add(`a2ui:${name}`)
      if (name === 'Button' && text(c.action?.event?.name)) types.add(`event:${c.action.event.name}`)
      const refs: unknown[] = []
      for (const key of ['child', 'trigger', 'content']) if (key in c) refs.push(c[key])
      if ('children' in c) {
        if (Array.isArray(c.children)) refs.push(...c.children)
        else refs.push(c.children?.componentId)
      }
      if ('template' in c) refs.push(c.template?.componentId)
      if (name === 'Tabs' && Array.isArray(c.tabs)) for (const tab of c.tabs) refs.push(tab?.child)
      surface.refs.set(c.id, refs)
    }
  }
  if (!surfaces.size) return 'no createSurface'
  for (const { refs } of surfaces.values()) {
    if (!refs.has('root')) return 'no root'
    for (const children of refs.values()) {
      if (children.some(id => !text(id) || !refs.has(id))) return 'undefined child'
    }
  }
}

// Scan every fence, including ordinary code, so tables and example fences inside code never leak.
function scan(message: string, score: Score) {
  let fence: { marker: string, language: string, lines: string[] } | undefined
  let header = false
  function finish(closed: boolean) {
    if (!fence) return
    const { language, lines } = fence
    if (language === 'mermaid') score.mermaid++
    if (language !== 'pi-ui' && language !== 'a2ui') return
    const types = new Set<string>()
    let error: string | undefined
    try {
      const validate = language === 'pi-ui' ? validatePiUi : validateA2ui
      error = closed ? validate(lines.join('\n'), types) : 'unclosed fence'
    } catch { error = language === 'pi-ui' ? 'invalid JSON' : 'invalid JSONL' }
    score.blocks.push({ language, types: [...types], error })
  }
  for (const line of message.split(/\r?\n/)) {
    const marker = /^\s*(`{3,}|~{3,})(.*)$/.exec(line)
    if (fence) {
      if (marker && marker[1].startsWith(fence.marker) && !marker[2].trim()) {
        finish(true)
        fence = undefined
      } else fence.lines.push(line)
    } else if (marker) {
      fence = { marker: marker[1], language: marker[2].trim().split(/\s+/)[0].toLowerCase(), lines: [] }
      header = false
    } else {
      const separator = /^\s*\|(?:\s*:?-{3,}:?\s*\|)+\s*$/.test(line)
      if (header && separator) score.markdownTables++
      header = !separator && /^\s*\|.+\|\s*$/.test(line)
    }
  }
  finish(false)
}

async function ask(trial: Trial, pi: string) {
  const { fixture, model } = trial
  const dir = mkdtempSync(join(tmpdir(), 'idea-trigger-'))
  try {
    const scratch = fixture.context === 'scratch'
    const cwd = scratch ? scratchDir(dir) : repo
    const env = { ...process.env, PWD: cwd, PI_CODING_AGENT_DIR: agentDir, PI_STUDIO_CODE_ROOT: codeRoot, PI_STUDIO_SCRATCH: scratch ? '1' : '0', PI_STUDIO_IDEA_CLASSIFIER: 'off' }
    const args = ['-p', '--mode', 'json', '--extension', extension, ...sessionArgs(trial, cwd, dir)]
    if (model) args.push('--model', model)
    args.push(fixture.prompt)
    const script = /\.[cm]?[jt]s$/.test(pi)
    const child = exec(script ? process.execPath : pi, script ? [pi, ...args] : args, { cwd, env, maxBuffer: 64 * 1024 * 1024 })
    child.child.stdin?.end()
    const { stdout, stderr } = await child
    if (/Extension error|Failed to load extension/i.test(stderr)) throw Error('Pi extension failed to load or run')
    const score: Score = { blocks: [], mermaid: 0, markdownTables: 0 }
    let answered = false, actualModel = ''
    for (const line of stdout.split('\n')) {
      let event
      try { event = JSON.parse(line) } catch { continue }
      const m = event?.message
      if (event?.type !== 'message_end' || m?.role !== 'assistant') continue
      if (m.provider && m.model) actualModel = `${m.provider}/${m.model}`
      if (m.stopReason === 'error' || m.stopReason === 'aborted') throw Error(`assistant ${m.stopReason}`)
      const content = m.content.filter((c: any) => c.type === 'text').map((c: any) => c.text).join('\n')
      scan(content, score)
      answered = !!content.trim() && m.stopReason !== 'toolUse'
    }
    if (!answered) throw Error('no final assistant text')
    return { ...score, actualModel }
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

async function evaluate(trial: Trial, pi: string) {
  const { fixture: { id, context, bucket, expectVisual, acceptableTypes, forbiddenTypes }, model, bulb, run } = trial
  const key = { model: model || 'default', id, context, bucket, bulb, run, expectVisual }
  try {
    const score = await ask(trial, pi)
    const hit = expectVisual && score.blocks.some(b => !b.error && (!acceptableTypes || b.types.some(t => acceptableTypes.includes(t))))
      && !score.blocks.some(b => b.types.some(t => forbiddenTypes?.includes(t)))
    return { ...key, model: model || score.actualModel || 'default', ...score, hit,
      drawn: score.blocks.length > 0, markdownTableLeakage: score.markdownTables > 0 }
  } catch (e) {
    // execFile errors include the entire command and stderr. Never persist those in a report.
    const error = e instanceof Error && 'code' in e ? `Pi failed (${e.code})` : String(e)
    console.error(`${key.model} ${id} bulb=${bulb} run=${run}: ${error}`)
    process.exitCode = 1
    return { ...key, error }
  }
}
type Result = Awaited<ReturnType<typeof evaluate>>

function rate<T>(items: T[], match: (item: T) => boolean) {
  const count = items.filter(match).length, total = items.length
  return { count, total, rate: total ? count / total : null }
}

function summarize(results: Result[]) {
  const ok = results.filter(r => 'blocks' in r)
  const positives = ok.filter(r => r.expectVisual)
  const blocks = ok.flatMap(r => r.blocks)
  const recall = (subset: typeof positives) => rate(subset, r => r.hit)
  const falseDraw = (bucket: string) => rate(ok.filter(r => r.bucket === bucket), r => r.drawn)
  const validity = (language: string) => rate(blocks.filter(b => b.language === language), b => !b.error)
  return {
    trials: results.length, errors: results.length - ok.length,
    positiveRecall: recall(positives),
    scratchRecall: recall(positives.filter(r => r.bucket === 'scratch-positive')),
    projectOnRecall: recall(positives.filter(r => r.context === 'project' && r.bulb === 'on')),
    projectOffRecall: recall(positives.filter(r => r.context === 'project' && r.bulb === 'off')),
    multiTurnRecall: recall(positives.filter(r => r.bucket === 'multi-turn')),
    positiveDraw: rate(positives, r => r.drawn),
    negativeFalseDraw: falseDraw('plain-negative'), codingFalseDraw: falseDraw('coding-turn'),
    markdownTableLeakage: rate(positives, r => r.markdownTableLeakage),
    piUiFirstTryValidity: validity('pi-ui'), a2uiFirstTryValidity: validity('a2ui'),
    mermaid: ok.reduce((sum, r) => sum + r.mermaid, 0),
  }
}

async function main() {
  const { values } = parseArgs({ options: {
    model: { type: 'string', multiple: true }, pi: { type: 'string' }, runs: { type: 'string', default: '1' },
    bucket: { type: 'string' }, id: { type: 'string' }, out: { type: 'string' }, variant: { type: 'string', default: 'current' },
    concurrency: { type: 'string', default: '3' }, help: { type: 'boolean', short: 'h' },
  } })
  if (values.help) return console.log(help)
  const runs = Number(values.runs), concurrency = Number(values.concurrency)
  if (![runs, concurrency].every(n => Number.isSafeInteger(n) && n > 0)) throw Error('--runs and --concurrency must be positive integers')
  const models = values.model?.flatMap(m => m.split(',').map(s => s.trim())) ?? ['']
  if (values.model && models.some(m => !/^[^/\s]+\/\S+$/.test(m))) throw Error('expected --model provider/id')
  const pi = values.pi ? resolve(values.pi) : defaultPi
  const fixtures: Fixture[] = JSON.parse(readFileSync(join(import.meta.dirname, 'idea-trigger-prompts.json'), 'utf8'))
  const trials: Trial[] = []
  for (const model of new Set(models)) for (const fixture of fixtures) {
    if ((values.bucket && values.bucket !== fixture.bucket) || (values.id && values.id !== fixture.id)) continue
    const bulbs: Bulb[] = fixture.bulb === 'both' ? ['off', 'on'] : [fixture.bulb]
    for (const bulb of bulbs) for (let run = 1; run <= runs; run++) trials.push({ model, fixture, bulb, run })
  }
  if (!trials.length) throw Error('no matching prompts; check --bucket and --id')
  console.log(`Idea trigger eval — ${values.variant} · ${trials.length} trials · concurrency ${concurrency}`)
  const results: Result[] = []
  let next = 0
  async function worker() {
    while (next < trials.length) {
      const i = next++
      results[i] = await evaluate(trials[i], pi)
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, trials.length) }, worker))
  const perModel = Object.fromEntries([...new Set(results.map(r => r.model))].map(m => [m, summarize(results.filter(r => r.model === m))]))
  const overall = summarize(results)
  if (values.out) writeFileSync(values.out, JSON.stringify({ variant: values.variant, runs, perModel, overall, results }, null, 2) + '\n')
  const columns = { ...perModel, overall }
  const rows = Object.keys(overall).map(metric => [metric, ...Object.values(columns).map(summary => {
    const value = summary[metric as keyof typeof overall]
    if (typeof value === 'number') return String(value)
    return value.rate === null ? '—' : `${value.count}/${value.total} (${Math.round(value.rate * 100)}%)`
  })])
  const headers = ['metric', ...Object.keys(columns)]
  const widths = headers.map((h, i) => Math.max(h.length, ...rows.map(r => r[i].length)))
  for (const row of [headers, widths.map(w => '-'.repeat(w)), ...rows]) {
    console.log(row.map((cell, i) => i ? cell.padStart(widths[i]) : cell.padEnd(widths[i])).join('  '))
  }
}

main().catch(e => { console.error(e.message); process.exitCode = 1 })
