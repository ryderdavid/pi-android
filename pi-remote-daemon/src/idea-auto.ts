// Chooses the Idea mode guidance for a run (openspec auto-idea-mode). Every failure means "keep the mode".

// The parts of the SDK's BeforeAgentStartEvent and ExtensionContext used here; the daemon has no SDK dependency.
type RunStart = { messageType: 'user', prompt: string } | { messageType: 'custom' }
type Answer = { type: string, choice?: string, probabilities?: Record<string, number> }
type Host = {
  sessionManager: { getBranch(): readonly unknown[] }
  modelRegistry: {
    findOfType(type: 'classifier', provider: string, id: string): any
    classify(model: any, context: object, options: { signal: AbortSignal }): Promise<{ stopReason: string, answers: Record<string, Answer> }>
  }
}

export const DEFAULT_CLASSIFIER = 'openrouter/~typesafe/jev-latest'
export const TIMEOUT_MS = 800
export const MIN_PROBABILITY = 0.6

export type IdeaLabel = 'full' | 'coding' | 'plain'

export const QUESTION = {
  type: 'choice' as const,
  instructions: 'A coding assistant shows its answers on a phone. Which kind of help does the user want back for `message`? Judge what they want next, not the topic. `previousReply` is the end of what the assistant said before; use it to understand short replies.',
  criteria: {
    full: 'The user is thinking, choosing, comparing, planning, brainstorming, designing, or asking how something could work or fits together. Interactive cards, choices, diagrams or an editable plan would help.',
    coding: 'The user wants work carried out now: implement, fix, debug, refactor, test, commit, deploy, approve a plan so it gets built, or continue such work.',
    plain: 'A quick factual question, status check, lookup, thanks or small talk that a sentence or two answers.',
  } satisfies Record<IdeaLabel, string>,
}

/** pi-goal-loop publishes this; true from /goal until the goal is met or cleared. */
export function goalActive(): boolean {
  try { return (globalThis as any)[Symbol.for('pi-goal-loop.active')]?.() === true } catch { return false }
}

const clip = (text: string, head: number, tail: number) =>
  text.length <= head + tail ? text : text.slice(0, head) + '\n[…]\n' + text.slice(-tail)

type EntryLike = { type?: string, message?: { role?: string, content?: unknown } }

/** All that leaves the Mac: the message and the end of the previous reply's prose, both bounded. */
export function classifierState(prompt: string, entries: readonly EntryLike[]) {
  let reply = ''
  for (let i = entries.length - 1; i >= 0 && !reply; i--) {
    const message = entries[i]?.type === 'message' ? entries[i].message : undefined
    if (message?.role !== 'assistant' || !Array.isArray(message.content)) continue
    reply = message.content.filter(b => b?.type === 'text' && typeof b.text === 'string').map(b => b.text).join('\n')
      .replace(/^(`{3,})(\S*)[^\n]*\n[\s\S]*?^\1\s*$/gm, (_all, _fence, language) => /^(pi-ui|a2ui)$/.test(language) ? '[card]' : '[code]').trim()
  }
  return { message: clip(prompt.trim(), 1500, 2500), previousReply: clip(reply, 0, 800) }
}

/** The mode a label asks for; undefined keeps the current one. */
export function modeFor(answer: Answer | undefined): boolean | undefined {
  if (answer?.type !== 'choice' || (answer.probabilities?.[answer.choice ?? ''] ?? 0) < MIN_PROBABILITY) return undefined
  return answer.choice === 'full' ? true : answer.choice === 'coding' ? false : undefined
}

export function autoIdea(classifier: string, timeoutMs = TIMEOUT_MS) {
  const slash = classifier.indexOf('/')
  return async (event: RunStart, ctx: Host): Promise<boolean | undefined> => {
    if (goalActive()) return false
    if (slash < 1 || event.messageType !== 'user' || !event.prompt.trim()) return undefined
    const abort = new AbortController()
    let timer: NodeJS.Timeout | undefined
    try {
      const model = ctx.modelRegistry.findOfType('classifier', classifier.slice(0, slash), classifier.slice(slash + 1))
      if (!model) return undefined
      const request = ctx.modelRegistry.classify(model, {
        state: classifierState(event.prompt, ctx.sessionManager.getBranch() as EntryLike[]),
        questions: { mode: QUESTION },
      }, { signal: abort.signal })
      // Raced as well: signing in or a stuck socket may not honour the signal.
      const late = new Promise<undefined>(done => { timer = setTimeout(() => { done(undefined); abort.abort() }, timeoutMs) })
      const result = await Promise.race([request, late])
      return result?.stopReason === 'stop' ? modeFor(result.answers.mode) : undefined
    } catch { return undefined } finally { clearTimeout(timer) }
  }
}
