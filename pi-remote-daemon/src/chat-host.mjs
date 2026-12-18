// Host-only half of Pi Studio's Chat (openspec add-packaged-chat-switch).
//
// Everything that enforces or reaches outside the session lives here, and both Chat
// implementations use it: the built-in knowledge-extension.mjs and, with the pi-chat package,
// chat-host-extension.mjs. Nothing a package declares can change what this module allows.
import { retrieve } from './retrieval.ts'
import { a2uiInstructions } from './a2ui-catalog.ts'
import { confirmGate, parseConfirmList } from './confirm-gate.ts'
import { registerA2uiFunctions } from './a2ui-functions.ts'

/** The daemon's own settings for this session; never taken from a package. */
export const chatOpen = () => process.env.PI_CHAT_OPEN === '1'
// PI_CHAT_WEB is set by the daemon from its private config: off, local or exa.
export const chatWeb = () => process.env.PI_CHAT_WEB ?? 'off'

export function chatSources(web) {
  return ['notes', 'mail', 'calendar', ...(web === 'off' ? [] : ['web'])]
}

/** Runs one search for the Chat tool. Throws when the source is unavailable. */
export async function chatSearch(args, signal, web) {
  // The owner opts in to Exa for model-driven web search in the daemon config; the
  // model still only ever names the source "web".
  const viaExa = args.source === 'web' && web === 'exa'
  let result = await retrieve(viaExa ? { ...args, source: 'exa' } : args, signal)
  if (viaExa) result = { ...result, source: 'web' }
  return result
}

/** The A2UI surface instructions appended after the Chat guidance (empty if the catalog is unreadable). */
export function chatSurfaces() {
  try { return a2uiInstructions() } catch { return '' }
}

/** Read-only blocking or the confirm gate, and the A2UI agent functions. */
export function chatEnforcement(pi, open) {
  // D11: read-only agent functions for surfaces (contacts search, free/busy, slot revalidation).
  registerA2uiFunctions(pi.events, retrieve)
  if (!open) pi.on('tool_call', event => event.toolName === 'knowledge_search' ? undefined : { block: true, reason: 'Read-only Chat' })
  // D14: tools on the owner's confirm list (daemon config `chatConfirmTools`) run only after a native
  // confirmation built from the real call. Read-only Chat blocks them earlier anyway.
  else pi.on('tool_call', confirmGate(parseConfirmList(process.env.PI_CHAT_CONFIRM)))
}
