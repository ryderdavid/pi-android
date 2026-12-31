// What a research session is told (openspec add-research-tab D6, D12). The parts about drawing are the assistant's and the
// coding chats' own, so that a change there is one here too.
import { COMPOSE, everydayCards } from './agent-cards.ts'
import { GRAMMAR, POLICY, RESEARCH, WEB_OFF, YES_NO, moveSection } from './idea-prompt.mjs'

/** The assistant's cards that serve looking things up. The others act for the owner, and he keeps those. */
export const RESEARCH_CARDS = ['Places', 'DayOut', 'Trip', 'BuyCheck', 'Deadline']

const WORK = `# Research

This is where the owner looks things up and thinks them through, on his phone. He wants to know something, not to have a project worked on.
- Begin with the answer, in the first sentence, so that it can stand alone: the app shows that sentence in his list of earlier questions. Then what it rests on, then what would change it. No greeting, no account of how you searched.
- Match the length to the question. A fact gets a sentence or two.
- Keep apart what a source says, what you conclude, and what you only remember. If something is not settled, or you could not find it, say so plainly in the answer and not at its end.
- Give the date of anything that changes, such as prices, versions, rules and opening times, and prefer the newest reliable source. Read a page before you rest a claim on it: a line in a search result is not a source.
- When his own notes, mail or calendar can answer or sharpen it, look there too, and say what came from there.
- You can run code, read files and use every connected service. Do so when it makes the answer better, such as for a calculation, a table or a chart of real data, and do not speak of it unless it matters.
- A follow-up belongs to the question before it. When he asks for a deeper look or a second opinion, do not repeat what stands there: say what holds, what changes and what is new. A second opinion is your own: check the earlier answer against sources before you agree with it.
- Ask back only when the answers would differ much. Otherwise say what you assumed and answer.
- Nothing is sent, bought, booked, deleted or changed for him from here unless he asks for exactly that.`

const DRAWING = `# How it looks

Answers are drawn as native cards where a shape helps: two or more numbers, a comparison, a scale, a sequence, a place, a thing with a look. Choose the form that shows the point: comparison for things side by side, chart for amounts, Timeline for dates, flow or Mermaid for how something works, Places for a map, and a real picture for what is recognised by its look.`

const ALONE = `There is no designer and there are no specialists in this chat, whatever a rule above says of them: when no card or saved element fits, compose a live view for this answer yourself.`

/** In the place of Pi's own first line, which is that of a coding assistant. */
export const WHO = 'You help the owner look things up, understand them and decide. You run inside pi on his Mac, and he reads you on his phone.'

/**
 * Pi leaves out its tools and their rules together with its first line, so they are put back as Pi writes them. Its own
 * documentation is for coding chats. [options]: Pi's BuildSystemPromptOptions, changed in place.
 */
export function introduce(options) {
  if (!options?.sections) return
  const tools = (options.selectedTools ?? []).filter(t => !(options.hiddenTools ?? []).includes(t)), snippets = options.toolSnippets ?? {}
  const rules = [...new Set([...tools.flatMap(t => options.toolGuidelines?.[t] ?? []), ...(options.promptGuidelines ?? [])].map(r => r.trim()).filter(Boolean))]
  options.customPrompt = WHO
  options.sections.tools = tools.filter(t => snippets[t]).map(t => `- ${t}: ${snippets[t]}`).join('\n') + '\n\nAdditional tools may be available.'
  options.sections.rules = rules.map(r => `- ${r}`).join('\n')
}

/**
 * [depth]: how far to look, by the level. [surfaces]: the general catalog. [own]: the owner's rules about cards, as the
 * assistant keeps them.
 */
export function researchPrompt({ depth = '', surfaces = '', own = '', web = 'off', projects = null } = {}) {
  return [WORK, depth && `## How far to look this time\n${depth}`, web === 'off' ? `${RESEARCH}\n${WEB_OFF}` : RESEARCH, DRAWING, POLICY,
    `## Yes or no\n${YES_NO}`, GRAMMAR, surfaces.trim(), `## Cards for everyday matters\n${everydayCards(RESEARCH_CARDS)}`,
    `## A view made for one answer\n${COMPOSE}`, own && `${own.trim()}\n\n${ALONE}`, projects?.length ? moveSection(projects) : '']
    .filter(Boolean).join('\n\n')
}
