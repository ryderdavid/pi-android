// The `pi.chat/v1` A2UI catalog as Idea mode teaches it (openspec add-a2ui-chat-surfaces D4, D9).
//
// The component list mirrors the app's `PiChatCatalog.CUSTOM` (protocol/.../a2ui/PiChatCatalog.kt);
// `test/a2ui.test.ts` fails if the two drift, so the model is never taught a component the app cannot
// draw. The design library (`docs/design/genui-library/catalog.json`) supplies the triggers and
// schemas; where its sketches differ from the shipped renderers, the app's contract wins.
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

/** Agent functions declared in `pi.chat/v1` (D11). Only these names pass the policy, and only registered ones run. */
export const A2UI_FUNCTIONS = ['searchContacts', 'freeBusy', 'revalidateSlot'] as const
/** Agent functions a Pi package answers for its own card (openspec draw-assistant-packages). The model never uses them. */
export const PACKAGE_FUNCTIONS = ['spaceLoad', 'spaceSave', 'spacePicture', 'outboxLoad', 'outboxMark', 'routineLoad', 'routineSet', 'routineSave', 'elementClient', 'elementAbout', 'elementUse', 'elementStyle', 'chatsLoad', 'pagePicture', 'graphicLoad', 'graphicRate', 'graphicVersions', 'graphicPage', 'graphicRedraw'] as const
export type A2uiFunction = typeof A2UI_FUNCTIONS[number]

const SHARED = ['Comparison', 'Steps', 'Choice', 'Chart', 'Flow', 'Sketch', 'Brief', 'Sources']

/** Custom components in PiChatCatalog.CUSTOM order, independent of prompt grouping. */
export const A2UI_COMPONENTS: readonly string[] = [
  ...SHARED,
  'PlanReview', 'TextDiff', 'Confirm', 'Drafts',
  'Stepper', 'RangeSlider', 'Rating', 'Rank', 'Quadrant', 'Allocate', 'Shortlist', 'Recurrence', 'DateRange',
  'DecisionMatrix', 'Votes', 'Timeline', 'Entity', 'Verdict',
  'Task', 'Triage', 'Slots', 'Reminder', 'Timer', 'Light', 'Scenes', 'Briefing', 'PeoplePick',
  'Canvas',
]

/**
 * The owner's agent's own cards (openspec agent-everyday-cards). The app draws them everywhere, but coding chats
 * are not taught them, so their instructions do not grow: the reference is in agent-cards.ts.
 */
export const AGENT_COMPONENTS: readonly string[] = ['Places', 'DayOut', 'Trip', 'Waiting', 'Watch', 'Deadline', 'BuyCheck', 'Offers', 'FamilyWeek', 'Proof', 'MailReview']

/** Cards that a Pi package writes itself (openspec add-sign-off-card). The app draws them; no instructions teach them. */
export const PACKAGE_COMPONENTS: readonly string[] = ['SignOff', 'Space', 'HandOver', 'Watching',
  // The assistant's own cards and their blocks (openspec assistant-made-elements), written by pi-elements.
  'Element', 'Words', 'Moment', 'Box', 'Grid', 'Press', 'Show', 'Fold', 'Badge', 'Meter', 'TimeTrack', 'Draw', 'Link',
  // Written by find_chat (openspec chat-cards).
  'Chats']

type Entry = { id: string, component: string, purpose: string, useWhen: string, props: string, actions: string | null, a2uiSketch: string }

const catalogPath = resolve(import.meta.dirname, '../../docs/design/genui-library/catalog.json')

const INTENTS = {
  'Decide & compare': ['DecisionMatrix', 'Rank', 'Votes', 'Verdict', 'Quadrant', 'Allocate', 'Shortlist'],
  'Collect input': ['Stepper', 'RangeSlider', 'Rating', 'DateRange', 'Recurrence', 'PeoplePick'],
  'Plan, review & approve': ['PlanReview', 'Confirm', 'TextDiff', 'Drafts'],
  'Evidence & timelines': ['Timeline', 'Entity', 'Briefing'],
  'Tasks & daily life': ['Task', 'Triage', 'Slots', 'Reminder', 'Timer', 'Light', 'Scenes'],
  'Custom artifacts': ['Canvas'],
}

export function loadCatalog(path = catalogPath): Entry[] {
  return JSON.parse(readFileSync(path, 'utf8')).components as Entry[]
}

const clean = (s: string | null | undefined) => (s ?? '').replace(/\s+/g, ' ').trim()

// Choice has no pi.Choice entry. Confirm and Canvas have app-specific contracts spanning
// several design sketches; use the base entry's trigger but teach only the implemented props.
const OWN: Partial<Record<string, Pick<Entry, 'purpose' | 'props' | 'actions'> & { useWhen?: string }>> = {
  Canvas: {
    purpose: 'A sandboxed, offline HTML artifact (simulation, custom visual, small game, configurator) opened full-screen from a summary card; never drawn inline.',
    props: 'title; kind: simulation|viz|map|story|game|configurator|explainer|document; summary (one line for the chat); html (the body of a self-contained page: inline script and style only, no network, no external URLs, data: images only)',
    actions: 'canvas.submit {payload}: the page calls pi.canvas.submit({...}); the owner sees the exact payload before the first one is sent',
  },
  Confirm: {
    purpose: 'Approve or decline one proposed action, showing exactly what will happen; risk high adds type-to-confirm.',
    props: 'title; summary; facts[] {label, value}; consequences[]; risk: low|medium|high; phrase (the word to type when risk is high); reversible (bool)',
    actions: 'confirm.approve {} · confirm.deny {}',
  },
  Choice: {
    purpose: 'A short list of options and a Send button.',
    useWhen: 'Pick one or more options alongside other inputs.',
    props: 'title; options[] {label, detail?, fact? (the few words that decide), image? (https url from a tool result)}; multi (bool)',
    actions: 'choice.submit {labels[]}',
  },
}

// Some design entries propose extra events or use draft names. Only teach actions wired
// by PiChatCatalog and the Compose renderers, once per component across all variants.
const ACTIONS: Partial<Record<string, string>> = {
  Comparison: 'comparison.pick {column}', Chart: 'chart.select {label}', Sketch: '', Brief: '', Sources: '',
  Rank: 'rank.submit {order}', Quadrant: 'quadrant.submit {positions}', Entity: 'entity.open {id}',
  PlanReview: 'plan.approve {steps, order, note} · plan.revise {note}', Timeline: 'timeline.open {eventId}',
  Rating: 'feedback.rate {stars} or {up} for thumbs', PeoplePick: 'people.done {ids}',
  Verdict: 'verdict.dig {claim}', TextDiff: 'edit.apply {decisions}', Drafts: 'draft.use {draftId, editedText?}',
  Task: 'task.pause · task.resume', Triage: 'triage.apply {decisions}', Slots: 'slot.book {slotId}',
  Reminder: 'reminder.set {text, when}', Scenes: 'scene.run {sceneId}', Briefing: 'briefing.open {id}',
}

function entriesFor(entries: Entry[], name: string) {
  const matches = entries.filter(e => e.component.split(/[\s·]/)[0] === `pi.${name}`)
  const own = OWN[name]
  if (!own) return matches
  const base = matches.find(e => e.component === `pi.${name}`)
  return [{ ...own, component: `pi.${name}`, useWhen: own.useWhen ?? base?.useWhen }]
}

/** The reference lines of [names], in that order. */
export function linesFor(names: readonly string[], entries: Entry[], agentFunctions: boolean): string[] {
  return names.filter(name => agentFunctions || name !== 'PeoplePick').map(name => {
    const variants = entriesFor(entries, name)
    const descriptions = variants.map(e => {
      const when = clean(e.useWhen).replace(/\s*\b(?:the )?existing (?:steps )?block\b.*$/i, '')
      const qualifier = clean(e.component.slice(`pi.${name}`.length))
      const label = qualifier || (name === 'Quadrant' ? 'input=false' : '')
      const purpose = label ? `${label}:` : clean(e.purpose)
      // Contact search is internal to PeoplePick, not a callAgentFunction prop.
      const props = name === 'PeoplePick' ? 'query; value (@path, ids); multi' : clean(e.props)
      return `${purpose} When: ${when} Props: ${props}.`
    })
    const actions = ACTIONS[name] ?? clean(variants[0]?.actions)
    const hint = name === 'Entity' ? 'On Android put variant details in facts[] {label, value}. ' : ''
    return `- ${name}: ${hint}${descriptions.join(' ')}${actions && !actions.startsWith('none') ? ` Actions: ${actions}.` : ''}`
  })
}

/** Full reference in app order, including the blocks shared with pi-ui. */
export function componentLines(entries = loadCatalog(), { agentFunctions = true }: { agentFunctions?: boolean } = {}): string[] {
  return linesFor(A2UI_COMPONENTS, entries, agentFunctions)
}

const fence = '```'

// Adapted from catalog.json's a2uiSketch fragments. Inline sample data, put catalogId on
// createSurface, and let composites supply their own event values (not stale @path copies).
// Long lists live in dataModel: nested inside components, models often forgot to close its "]".
function example(surfaceId: string, components: object[], dataModel?: object): string {
  const createSurface = { surfaceId, catalogId: 'pi.chat/v1', components, dataModel }
  return `${fence}a2ui\n${JSON.stringify({ version: '1.0', createSurface })}\n${fence}`
}

const action = (name: string, context = {}) => ({ event: { name, context } })
const start = { '@path': '/trip/in' }, end = { '@path': '/trip/out' }
const EXAMPLES = [
  example('goals', [{
    id: 'root', component: 'Rank', items: [{ id: 'a', label: 'Speed' }, { id: 'b', label: 'Cost' }],
    order: { '@path': '/goalOrder' }, submit: action('rank.submit'),
  }], { goalOrder: ['a', 'b'] }),
  example('travel', [{
    id: 'root', component: 'DecisionMatrix', options: ['Train', 'Bus'],
    criteria: [{ id: 't', label: 'Speed', weight: 3 }, { id: 'c', label: 'Affordability', weight: 2 }],
    scores: [[5, 2], [2, 5]], commit: action('matrix.commit'),
  }]),
  example('plan', [{
    id: 'root', component: 'PlanReview', approve: action('plan.approve', { planId: 'search' }), revise: action('plan.revise', { planId: 'search' }),
    steps: { '@path': '/steps' },
  }], { steps: [{ id: 'a', label: 'Add search', enabled: true }, { id: 'b', label: 'Test filters', enabled: true }] }),
  example('event', [{
    id: 'root', component: 'Confirm', title: 'Create calendar event?',
    approve: action('confirm.approve', { proposalId: 'review' }), deny: action('confirm.deny', { proposalId: 'review' }),
    facts: { '@path': '/facts' },
  }], { facts: [{ label: 'Review', value: 'May 4, 10–11 AM' }] }),
  example('release', [{
    id: 'root', component: 'Timeline', events: { '@path': '/events' }, open: action('timeline.open'),
  }], { events: [{ id: 'a', date: 'May 1', title: 'Beta' }, { id: 'b', date: 'May 8', title: 'Launch' }] }),
  example('trip_dates', [
    { id: 'root', component: 'Column', children: ['dates', 'go'] },
    { id: 'dates', component: 'DateRange', start, end },
    { id: 'go', component: 'Button', child: 'label', action: action('trip.dates', { start, end }),
      checks: [start, end].map(value => ({ condition: { '@call': 'required', args: { value } }, message: 'Pick both dates' })) },
    { id: 'label', component: 'Text', text: 'Use these dates' },
  ], { trip: { in: '', out: '' } }),
].join('\n')

/**
 * The surface instructions Idea mode teaches next to the `pi-ui` rules (D9). With `agentFunctions: false`
 * (on-device sessions) components that depend on one are left out and the model is told there are none.
 */
export function a2uiInstructions(entries = loadCatalog(), { agentFunctions = true }: { agentFunctions?: boolean } = {}): string {
  return `
## Interactive surfaces (a2ui)
Use pi-ui for the eight core display blocks or move (when available). Use a2ui when the owner needs to respond or adjust values through a surface, for live updates, or for a component only available in a2ui (even for display, e.g. Timeline, Verdict or Entity).
The 8 pi-ui blocks — ${SHARED.join(', ')} — also work inside a2ui surfaces when combined with inputs or live updates. Chart kinds: bar|line|area|scatter|stack (on Android use bar|line|scatter with points).
Lead with prose and draw at most one surface per answer unless asked. Prefer one composite from pi.chat/v1 over many basic components.

Format: a fenced block with language a2ui, one A2UI v1.0 JSON message per line, each with "version":"1.0". Usually one createSurface line holds everything. Put a component's list (steps, facts, items, events, options) in dataModel and bind it with @path, as in the examples; never nest a long list inside components.
Rules:
- Components are a flat list; the one with id "root" is drawn. Children are ids: "child":"id", "children":["a","b"], or a template {"path":"/items","componentId":"row"} that repeats "row" for each item (inside it, relative paths like {"@path":"name"} read the item).
- Bind values with {"@path":"/pointer"}; call functions with {"@call":"formatCurrency","args":{...}}. Inputs write to the data model. To submit an input with no built-in action, add a Button and bind its event context to the same paths. Only the action's context is sent, not the whole model.
- checks on an input or Button: [{"condition":{"@call":"required"|"regex"|"length"|"numeric"|"email","args":{...}},"message":"..."}]. A failing check disables the button and shows the message. Never draw your own error text.
- A tap arrives as "A2UI action: {json}". A new action can replace an earlier one. A prose reply takes priority over a conflicting tap; do not require another tap to answer a question. Keep required approvals separate.
- To update a surface later (progress, a growing list), send updateDataModel {"surfaceId","path","value"} or updateComponents for the same surfaceId in a later answer; the original surface updates in place. After you have acted on an answer, mark it final: {"version":"1.0","updateDataModel":{"surfaceId":"…","path":"/final","value":true}}.
- If you receive "A2UI error", resend the whole surface, corrected, with the same surfaceId.
- A button label is not consent. Sending, spending, scheduling or deleting still goes through the tool call, and the app asks the owner then.
- Images load only from URLs a tool result gave you; links open only when tapped.

Basic components: Text (text, variant caption|body; "# " for a heading), Image (url, description), Icon (name), Row and Column (children, justify, align; weight on children), List (children, direction), Card (child), Tabs (tabs [{title, child}]), Modal (trigger, content), Divider, Button (child, variant default|primary|borderless, action, checks), TextField (label, value, placeholder, variant shortText|longText|number|obscured, checks), CheckBox (label, value), ChoicePicker (label, options [{label, value}], value, variant mutuallyExclusive|multipleSelection, displayStyle checkbox|chips), Slider (label, min, max, steps, value), DateTimeInput (label, value, enableDate, enableTime, min, max).

pi.chat/v1 components (catalogId "pi.chat/v1"); each takes the props listed, literal or bound with @path. An action is a property named after the part of the action name after the dot: plan.approve goes in "approve":{"event":{"name":"plan.approve","context":{}}}. The component adds the values it collects (listed in braces) to the context itself; add your own ids in context if you need them:
${Object.entries(INTENTS).map(([intent, names]) => `### ${intent}\n${linesFor(names, entries, agentFunctions).join('\n')}`).join('\n\n')}
${agentFunctions ? '' : 'There are no agent functions in this session: never use callAgentFunction, and do not offer slot revalidation.\n'}
### Composite examples (choose one)
${EXAMPLES}
`
}
