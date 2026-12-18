// D14 (openspec add-a2ui-chat-surfaces): one trustworthy confirmation for side effects.
//
// Surface labels are written by the model, so tapping "Send" on a surface is input to the agent, never
// consent. Consent is this gate: a `tool_call` handler that pauses every tool on the owner's confirm list
// and asks with `ctx.ui.confirm(title, message)`. The card is built only from the real tool name and
// arguments, never from surface text. Nested calls from codemode scripts reach the same hook
// (`parentToolCallId`), so they are covered too. Denial blocks the call.

/** Default confirm list: tools that send, schedule, spend or delete. Globs on the tool name, case-insensitive. */
export const DEFAULT_CONFIRM_TOOLS = [
  '*send*', '*reply*', '*forward*', '*post_message*', '*message_post*',
  '*create_event*', '*update_event*', '*delete_event*', '*rsvp*', '*calendar_create*', '*calendar_update*', '*calendar_delete*',
  '*purchase*', '*payment*', '*pay_*', '*checkout*', '*place_order*', '*transfer*', '*buy*',
  '*delete*', '*trash*', '*remove_file*', '*unlink*',
] as const

const globToRegex = (glob: string) =>
  new RegExp('^' + glob.split('*').map(part => part.replace(/[.+?^${}()|[\]\\]/g, '\\$&')).join('.*') + '$', 'i')

export function confirmMatcher(patterns: readonly string[]) {
  const res = patterns.map(globToRegex)
  return (toolName: string) => res.some(re => re.test(toolName))
}

/** The confirm list the daemon passes in `PI_CHAT_CONFIRM` (a JSON array of globs); the default when unset or invalid. */
export function parseConfirmList(raw: string | undefined): string[] {
  if (!raw) return [...DEFAULT_CONFIRM_TOOLS]
  try {
    const value = JSON.parse(raw)
    if (Array.isArray(value) && value.every(v => typeof v === 'string' && v.length > 0 && v.length <= 128)) return value
  } catch {}
  return [...DEFAULT_CONFIRM_TOOLS]
}

type Kind = 'send' | 'calendar' | 'spend' | 'delete' | 'other'

function kindOf(name: string): Kind {
  const n = name.toLowerCase()
  if (/event|calendar|rsvp|invite|meeting/.test(n)) return 'calendar'
  if (/send|reply|forward|message|mail|post/.test(n)) return 'send'
  if (/purchase|pay|checkout|order|transfer|buy|charge/.test(n)) return 'spend'
  if (/delete|trash|remove|unlink|rm\b/.test(n)) return 'delete'
  return 'other'
}

const TITLES: Record<Kind, string> = {
  send: 'Send this message?',
  calendar: 'Change your calendar?',
  spend: 'Spend money?',
  delete: 'Delete this?',
  other: 'Allow this action?',
}

// Argument names worth showing first, per kind; anything else follows, in the tool's own order.
const KEYS: Record<Kind, string[]> = {
  send: ['to', 'recipient', 'recipients', 'cc', 'bcc', 'channel', 'subject', 'title', 'body', 'text', 'message', 'content'],
  calendar: ['title', 'summary', 'calendar', 'start', 'end', 'when', 'time', 'date', 'location', 'attendees', 'answer', 'id', 'eventId'],
  spend: ['amount', 'total', 'currency', 'price', 'item', 'items', 'merchant', 'to', 'recipient', 'account'],
  delete: ['path', 'paths', 'file', 'files', 'id', 'ids', 'query', 'count'],
  other: [],
}

const MAX_VALUE = 600
const MAX_MESSAGE = 2400

function show(value: unknown): string {
  const text = typeof value === 'string' ? value : JSON.stringify(value)
  const flat = (text ?? '').replace(/\s+/g, ' ').trim()
  return flat.length > MAX_VALUE ? flat.slice(0, MAX_VALUE - 1) + '…' : flat
}

/** The confirm card for a real tool call: title by kind, then the actual arguments, key ones first. */
export function confirmCard(toolName: string, input: unknown, parentToolCallId?: string) {
  const kind = kindOf(toolName)
  const args = input && typeof input === 'object' && !Array.isArray(input) ? input as Record<string, unknown> : { input }
  const names = Object.keys(args)
  const first = KEYS[kind].filter(k => names.includes(k))
  const ordered = [...first, ...names.filter(k => !first.includes(k))]
  const lines = [`Tool: ${toolName}${parentToolCallId ? ' (called from a script)' : ''}`]
  for (const key of ordered) {
    const value = args[key]
    if (value === undefined || value === null || value === '') continue
    lines.push(`${key}: ${show(value)}`)
  }
  let message = lines.join('\n')
  if (message.length > MAX_MESSAGE) message = message.slice(0, MAX_MESSAGE - 1) + '…'
  return { title: TITLES[kind], message, kind }
}

type ToolCallLike = { toolName: string, input?: unknown, parentToolCallId?: string }
type ConfirmCtx = { hasUI?: boolean, ui?: { confirm(title: string, message: string): Promise<boolean> } }

/** The `tool_call` handler: undefined lets the call run; `{block, reason}` stops it. */
export function confirmGate(patterns: readonly string[]) {
  const matches = confirmMatcher(patterns)
  return async (event: ToolCallLike, ctx: ConfirmCtx) => {
    if (!matches(event.toolName)) return undefined
    const card = confirmCard(event.toolName, event.input, event.parentToolCallId)
    // No one to ask means no consent.
    if (!ctx?.ui?.confirm || ctx.hasUI === false) return { block: true, reason: 'Needs the owner\'s confirmation, and no app is attached' }
    let ok = false
    try { ok = await ctx.ui.confirm(card.title, card.message) } catch { ok = false }
    return ok ? undefined : { block: true, reason: 'The owner declined' }
  }
}
