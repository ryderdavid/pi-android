// `archive_chat`: archives the chat it runs in, after the owner approves (openspec archive-on-mac D6).
// A finished sign-off does the same without asking: the owner's "it works" was the approval (openspec archive-after-sign-off).
import { randomUUID } from 'node:crypto'
import { judgeReply } from './attention.ts'
import { changeLibrary, UNDO_MS } from './library-state.ts'

/** Read by the phone (`ArchiveChatStatus`), which leaves the chat and offers Undo. */
export const ARCHIVE_STATUS = 'archive-chat'

export function registerArchiveChat(pi: any, agentDir = process.env.PI_CODING_AGENT_DIR) {
  if (!agentDir) return
  let approved: string | undefined
  /** The chat of a release that was signed off in this run. */
  let signedOff: string | undefined
  let last: { text: string, stop?: string } | undefined
  /** An archive nobody was asked about, until its countdown ends. */
  let pending: { id: string, until: number } | undefined
  /** Why a package still needs the chat, such as a routine that runs only while it is open. */
  const needed = (chat: string) => {
    let why: string | undefined
    pi.events.emit('chat:closing', { chat, keep: (reason: unknown) => { why ??= String(reason) } })
    return why
  }
  pi.events.on('signoff:finished', (data: any) => {
    if (typeof data?.chat !== 'string') return
    const keeps = needed(data.chat)
    if (!keeps) signedOff = data.chat
    data.reply?.(keeps ? { closes: false, why: keeps } : { closes: true })
  })
  pi.on('input', (event: { source?: string }) => { if (event.source !== 'extension') signedOff = undefined })
  pi.on('message_end', ({ message: m }: any) => {
    if (m?.role === 'assistant') last = { stop: m.stopReason, text: (Array.isArray(m.content) ? m.content : []).map((c: any) => c.type === 'text' ? c.text : '').join('\n') }
  })
  /** The last reply ended well and leaves nothing for the owner to answer. */
  const over = () => last?.stop === 'stop' && !last.text.includes('"progress.proceed"') && judgeReply(last.text).kind === 'done'
  pi.registerTool({
    name: 'archive_chat', label: 'Archive chat',
    description: 'Archive this chat, the one you are in. Call it only when the owner asks to archive the current chat. ' +
      'The app asks the owner to approve. After approval the chat closes when your reply ends, so finish with one short sentence. ' +
      'Archiving hides the chat from the Sessions drawer; it stays searchable and can be restored.',
    promptSnippet: 'Archive the current chat when the owner asks (the app confirms first)',
    annotations: { readOnlyHint: false, destructiveHint: false, openWorldHint: false },
    parameters: { type: 'object', properties: {}, additionalProperties: false },
    async execute(_id: string, _args: unknown, signal: AbortSignal | undefined, _update: unknown, ctx: any) {
      if (!ctx?.hasUI || !ctx.ui?.confirm) throw Error('No app is attached to approve this, so the chat was not archived')
      const id = ctx.sessionManager.getSessionId()
      const ok = await ctx.ui.confirm('Archive this chat?', 'It leaves the Sessions drawer. Search still finds it, and you can restore it from Archived.', { signal })
      if (!ok || signal?.aborted) return { content: [{ type: 'text', text: 'The owner declined. The chat was not archived.' }], details: { archived: false } }
      approved = id
      return { content: [{ type: 'text', text: 'Approved. The chat closes when this reply ends and is archived ten seconds later.' }], details: { archived: true } }
    },
  })
  pi.on('agent_start', (_event: unknown, ctx: any) => {
    ctx.ui.setStatus(ARCHIVE_STATUS, undefined)
    last = undefined
    const taken = pending
    pending = undefined
    // Something goes on in this chat after all, such as a goal or a message from another device.
    if (!taken || Date.now() >= taken.until) return
    try { changeLibrary(agentDir, [{ op: 'chat-' + randomUUID(), kind: 'unarchive', id: taken.id }]) }
    catch (error: any) { ctx.ui.notify(`The archive could not be taken back: ${error.message}`, 'error') }
  })
  pi.on('session_start', () => { approved = signedOff = last = pending = undefined })
  // Settled, not ended: no retry, compaction or queued message will run after this.
  pi.on('agent_settled', (event: { aborted?: boolean }, ctx: any) => {
    const asked = approved, finished = signedOff
    approved = signedOff = undefined
    const id = asked ?? (finished && over() && !needed(finished) ? finished : undefined)
    if (!id || event.aborted || ctx.sessionManager.getSessionId() !== id) return
    const op = 'chat-' + randomUUID()
    try {
      changeLibrary(agentDir, [{ op, kind: 'archive', id, delayMs: UNDO_MS }])
      if (!asked) pending = { id, until: Date.now() + UNDO_MS }
      ctx.ui.setStatus(ARCHIVE_STATUS, JSON.stringify({ op, id }))
    } catch (error: any) { ctx.ui.notify(`The chat was not archived: ${error.message}`, 'error') }
  })
}
