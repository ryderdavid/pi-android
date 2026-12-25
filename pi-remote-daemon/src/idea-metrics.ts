import { A2UI_COMPONENTS, AGENT_COMPONENTS, PACKAGE_COMPONENTS } from './a2ui-catalog.ts'

const DRAWN=new Set([...A2UI_COMPONENTS,...AGENT_COMPONENTS,...PACKAGE_COMPONENTS])

export interface IdeaBucketMetrics {
  turns: number
  piUiByType: Record<string, number>
  a2uiByComponent: Record<string, number>
  markdownTables: number
  a2uiErrors: number
}

export interface IdeaMetricsSnapshot {
  on: IdeaBucketMetrics
  off: IdeaBucketMetrics
}

type MarkdownCounts = Pick<IdeaBucketMetrics, 'piUiByType' | 'a2uiByComponent' | 'markdownTables'>

// GenUiParser and PiChatCatalog.BASIC. Never use a model-supplied identifier as a key on syntax alone.
const piTypes = new Set(['comparison', 'steps', 'choice', 'chart', 'flow', 'sketch', 'brief', 'sources', 'move'])
const basic = new Set([
  'Text', 'Image', 'Icon', 'Row', 'Column', 'List', 'Card', 'Tabs', 'Modal', 'Divider',
  'Button', 'TextField', 'CheckBox', 'ChoicePicker', 'Slider', 'DateTimeInput',
])

function increment(counts: Record<string, number>, key: string, by = 1) {
  counts[key] = (counts[key] ?? 0) + by
}

function piType(body: string) {
  let type
  try { type = JSON.parse(body)?.type } catch { return 'invalid' }
  if (typeof type !== 'string' || !/^[a-z][a-z0-9_-]{0,31}$/i.test(type)) return 'invalid'
  const name = type.toLowerCase()
  return piTypes.has(name) ? name : 'other'
}

function countComponents(line: string, counts: Record<string, number>) {
  if (!line.trim()) return
  let message
  try { message = JSON.parse(line) } catch { return increment(counts, 'invalid') }
  for (const op of [message?.createSurface, message?.updateComponents]) {
    if (!Array.isArray(op?.components)) continue
    for (const item of op.components) {
      const name = typeof item?.component === 'string' ? item.component.replace(/^pi\./, '') : ''
      increment(counts, DRAWN.has(name) ? name : basic.has(name) ? 'basic' : 'invalid')
    }
  }
}

/** Scan all fences so literal examples and tables in ordinary code don't count. */
export function analyzeAssistantMarkdown(text: string): MarkdownCounts {
  const counts: MarkdownCounts = { piUiByType: {}, a2uiByComponent: {}, markdownTables: 0 }
  let fence: { marker: string, language: string, lines: string[] } | undefined
  let header = false
  for (const line of text.split(/\r?\n/)) {
    const marker = /^\s*(`{3,}|~{3,})(.*)$/.exec(line)
    if (fence) {
      const { language, lines } = fence
      if (marker && marker[1].startsWith(fence.marker) && !marker[2].trim()) {
        if (language === 'pi-ui') increment(counts.piUiByType, piType(lines.join('\n')))
        if (language === 'a2ui') for (const row of lines) countComponents(row, counts.a2uiByComponent)
        fence = undefined
      } else if (language === 'pi-ui' || language === 'a2ui') lines.push(line)
    } else if (marker) {
      fence = { marker: marker[1], language: marker[2].trim().split(/\s+/)[0].toLowerCase(), lines: [] }
      header = false
    } else {
      const separator = /^\s*\|(?:\s*:?-{3,}:?\s*\|)+\s*$/.test(line)
      if (header && separator) counts.markdownTables++
      header = !separator && /^\s*\|.+\|\s*$/.test(line)
    }
  }
  return counts
}

function bucket(): IdeaBucketMetrics {
  return { turns: 0, piUiByType: {}, a2uiByComponent: {}, markdownTables: 0, a2uiErrors: 0 }
}

export class IdeaMetricsTracker {
  #buckets = { on: bucket(), off: bucket() }

  recordAssistantText(bulbOn: boolean, text: string) {
    const totals = bulbOn ? this.#buckets.on : this.#buckets.off
    const counts = analyzeAssistantMarkdown(text)
    totals.turns++
    totals.markdownTables += counts.markdownTables
    for (const key of ['piUiByType', 'a2uiByComponent'] as const) {
      for (const [name, count] of Object.entries(counts[key])) increment(totals[key], name, count)
    }
  }

  recordA2uiError(bulbOn: boolean) {
    const totals = bulbOn ? this.#buckets.on : this.#buckets.off
    totals.a2uiErrors++
  }

  snapshot(): IdeaMetricsSnapshot {
    return structuredClone(this.#buckets)
  }
}
