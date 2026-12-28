// D11 (openspec add-a2ui-chat-surfaces): read-only agent-function handlers for Chat surfaces.
//
// The sdk-host emits `a2ui:call` on the host event bus (pi.events) with {surfaceId, callId, name, args,
// claimed}; a handler for a declared name sets `claimed` synchronously and answers on `a2ui:result` with the
// same callId. `a2ui:cancel` aborts the source request. Handlers only read, through retrieval.ts. No model
// turn starts and nothing is written to the session.
import { z } from 'zod'
import { A2UI_FUNCTIONS } from './a2ui-catalog.ts'

type Retrieve = (input: { source: string, query: string }, signal?: AbortSignal) => Promise<{ items: { title: string, text: string, citation: string }[] }>
type Bus = { on(channel: string, handler: (data: any) => void): unknown, emit(channel: string, data: unknown): void }

const iso = z.string().max(64)
const ARGS = {
  searchContacts: z.object({ q: z.string().trim().min(1).max(128) }),
  freeBusy: z.object({}).passthrough(),
  revalidateSlot: z.object({ start: iso, end: iso.optional(), id: z.string().max(256).optional() }),
}

/** Busy intervals from the calendar source's items (first text line: "start · end · tz · location"). */
export function busyFrom(items: { title: string, text: string }[]) {
  return items.map(item => {
    const [start, end, ...rest] = (item.text.split('\n')[0] ?? '').split(' · ')
    // A day with a holiday or a moon phase is not taken. Without an end the second part is a time zone.
    if ([end, ...rest].includes('all day')) return { start: '', title: '' }
    return { start: start?.trim(), ...(end && !Number.isNaN(Date.parse(end)) ? { end: end.trim() } : {}), title: item.title }
  }).filter(b => b.start && !Number.isNaN(Date.parse(b.start)))
}

export function overlaps(busy: { start: string, end?: string }[], start: string, end?: string) {
  const s = Date.parse(start), e = end ? Date.parse(end) : s + 30 * 60_000
  if (Number.isNaN(s)) return false
  return busy.some(b => {
    const bs = Date.parse(b.start), be = b.end ? Date.parse(b.end) : bs + 30 * 60_000
    return bs < e && s < be
  })
}

/** People from the contacts source; tolerant of the fields a contacts tool returns. */
export function peopleFrom(items: { title: string, text: string, citation: string }[]) {
  return items.slice(0, 8).map(item => {
    const email = /[\w.+-]+@[\w-]+(\.[\w-]+)+/.exec(item.text + ' ' + item.title)?.[0]
    return { id: email ?? item.citation, name: item.title, ...(email ? { email } : {}) }
  })
}

const HANDLERS: Record<string, (args: any, signal: AbortSignal, retrieve: Retrieve) => Promise<unknown>> = {
  async searchContacts(args, signal, retrieve) {
    const { q } = ARGS.searchContacts.parse(args)
    return { items: peopleFrom((await retrieve({ source: 'contacts', query: q }, signal)).items) }
  },
  async freeBusy(_args, signal, retrieve) {
    return { busy: busyFrom((await retrieve({ source: 'calendar', query: 'busy' }, signal)).items) }
  },
  async revalidateSlot(args, signal, retrieve) {
    const { start, end } = ARGS.revalidateSlot.parse(args)
    const busy = busyFrom((await retrieve({ source: 'calendar', query: 'busy' }, signal)).items)
    return { free: !overlaps(busy, start, end) }
  },
}

export function registerA2uiFunctions(bus: Bus | undefined, retrieve: Retrieve) {
  if (!bus) return
  const inflight = new Map<string, AbortController>()
  bus.on('a2ui:cancel', data => inflight.get(data?.callId)?.abort())
  bus.on('a2ui:call', req => {
    const handler = (A2UI_FUNCTIONS as readonly string[]).includes(req?.name) ? HANDLERS[req.name] : undefined
    if (!handler || typeof req.callId !== 'string') return
    req.claimed = true
    const controller = new AbortController()
    inflight.set(req.callId, controller)
    handler(req.args ?? {}, controller.signal, retrieve)
      .then(value => { if (!controller.signal.aborted) bus.emit('a2ui:result', { callId: req.callId, value }) })
      // Sources fail with details that may be private; the surface only needs to know it failed.
      .catch(() => { if (!controller.signal.aborted) bus.emit('a2ui:result', { callId: req.callId, error: 'Source unavailable' }) })
      .finally(() => inflight.delete(req.callId))
  })
}
