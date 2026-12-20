import { test } from 'node:test'
import assert from 'node:assert/strict'
import { analyzeAssistantMarkdown, IdeaMetricsTracker } from '../src/idea-metrics.ts'

const pi = (type: unknown) => '```pi-ui\n' + JSON.stringify({ type, title: 'private title' }) + '\n```'
const table = '| A | B |\n| :--- | ---: |\n| a | b |'
const surface = [
  '~~~a2ui',
  '{"version":"1.0","createSurface":{"surfaceId":"private-id","components":[{"id":"root","component":"pi.Rank"},{"id":"a","component":"Text"}]}}',
  '{"version":"1.0","updateComponents":{"surfaceId":"private-id","components":[{"id":"b","component":"PlanReview"}]}}',
  '{"version":"1.0","updateDataModel":{"value":{"component":"Confirm"}}}',
  '~~~',
].join('\n')

test('counts native blocks, JSONL components and tables only outside other fences', () => {
  const text = [
    pi('comparison'), pi('COMPARISON'), pi('choice'), surface, table,
    '````markdown', pi('chart'), surface, table, '````',
    '~~~js', table, '~~~', '| heading |', '| --- |', '```', table,
  ].join('\n').replaceAll('\n', '\r\n')
  assert.deepEqual(analyzeAssistantMarkdown(text), {
    piUiByType: { comparison: 2, choice: 1 },
    a2uiByComponent: { Rank: 1, basic: 1, PlanReview: 1 },
    markdownTables: 2,
  })
})

test('malformed and even identifier-shaped private values never become keys', () => {
  const text = [
    pi('private-name'), pi('constructor'), pi('__proto__'), pi('private message'), pi(null),
    '```pi-ui', 'not JSON', '```',
    '```a2ui', 'not JSONL',
    '{"createSurface":{"components":[{"component":"pi.PrivateName"},{"component":"toString"},{"component":42}]}}',
    '{"updateComponents":{"components":[{"component":"pi.Confirm"}]}}', '```',
  ].join('\n')
  assert.deepEqual(analyzeAssistantMarkdown(text), {
    piUiByType: { other: 2, invalid: 4 }, a2uiByComponent: { invalid: 4, Confirm: 1 }, markdownTables: 0,
  })
})

test('tracker aggregates turns and errors independently and snapshots share no mutable counters', () => {
  const metrics = new IdeaMetricsTracker()
  metrics.recordAssistantText(true, [pi('brief'), surface, table].join('\n'))
  metrics.recordAssistantText(true, pi('brief'))
  metrics.recordAssistantText(false, 'private message')
  metrics.recordA2uiError(false)
  metrics.recordA2uiError(false)
  metrics.recordA2uiError(true)
  const copy = metrics.snapshot()
  copy.on.piUiByType.brief = 0
  copy.on.a2uiByComponent.private = 1
  copy.off.turns++
  assert.deepEqual(metrics.snapshot(), {
    on: { turns: 2, piUiByType: { brief: 2 }, a2uiByComponent: { Rank: 1, basic: 1, PlanReview: 1 }, markdownTables: 1, a2uiErrors: 1 },
    off: { turns: 1, piUiByType: {}, a2uiByComponent: {}, markdownTables: 0, a2uiErrors: 2 },
  })
})
