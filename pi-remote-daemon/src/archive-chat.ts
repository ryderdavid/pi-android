// `archive_chat`: archives the chat it runs in, after the owner approves (openspec archive-on-mac D6).
import { randomUUID } from 'node:crypto'
import { changeLibrary, UNDO_MS } from './library-state.ts'

/** Read by the phone (`ArchiveChatStatus`), which leaves the chat and offers Undo. */
export const ARCHIVE_STATUS = 'archive-chat'

export function registerArchiveChat(pi: any, agentDir = process.env.PI_CODING_AGENT_DIR) {
  if (!agentDir) return
  let approved: string | undefined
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
      return { content: [{ type: 'text', text: 'Approved. The chat closes when this reply ends and is archived five seconds later.' }], details: { archived: true } }
    },
  })
  pi.on('agent_start', (_event: unknown, ctx: any) => ctx.ui.setStatus(ARCHIVE_STATUS, undefined))
  pi.on('session_start', () => { approved = undefined })
  // Settled, not ended: no retry, compaction or queued message will run after this.
  pi.on('agent_settled', (event: { aborted?: boolean }, ctx: any) => {
    const id = approved
    approved = undefined
    if (!id || event.aborted || ctx.sessionManager.getSessionId() !== id) return
    const op = 'chat-' + randomUUID()
    try {
      changeLibrary(agentDir, [{ op, kind: 'archive', id, delayMs: UNDO_MS }])
      ctx.ui.setStatus(ARCHIVE_STATUS, JSON.stringify({ op, id }))
    } catch (error: any) { ctx.ui.notify(`The chat was not archived: ${error.message}`, 'error') }
  })
}
