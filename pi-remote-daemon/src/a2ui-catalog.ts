// The `pi.chat/v1` A2UI catalog as Idea mode teaches it (openspec add-a2ui-chat-surfaces D4, D9).
//
// The component list mirrors the app's `PiChatCatalog.CUSTOM` (protocol/.../a2ui/PiChatCatalog.kt);
// `test/a2ui.test.ts` fails if the two drift, so the model is never taught a component the app cannot
// draw. Each component's purpose, props and actions are read from the design library's catalog
// (`docs/design/genui-library/catalog.json`), which is also what the app's renderers implement.
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

/** Agent functions declared in `pi.chat/v1` (D11). Only these names pass the policy, and only registered ones run. */
export const A2UI_FUNCTIONS = ['searchContacts', 'freeBusy', 'revalidateSlot'] as const
export type A2uiFunction = typeof A2UI_FUNCTIONS[number]

/** Custom components the app draws, in the order the instructions list them. */
export const A2UI_COMPONENTS: readonly string[] = [
  'Comparison', 'Steps', 'Choice', 'Chart', 'Flow', 'Sketch', 'Brief', 'Sources',
  'PlanReview', 'TextDiff', 'Confirm', 'Drafts',
  'Stepper', 'RangeSlider', 'Rating', 'Rank', 'Quadrant', 'Allocate', 'Recurrence', 'DateRange',
  'DecisionMatrix', 'Votes', 'Timeline', 'Entity', 'Verdict',
  'Task', 'Triage', 'Slots', 'Reminder', 'Timer', 'Light', 'Scenes', 'Briefing', 'PeoplePick',
  'Canvas',
]

type Entry = { id: string, component: string, purpose: string, useWhen: string, props: string, actions: string | null }

const catalogPath = resolve(import.meta.dirname, '../../docs/design/genui-library/catalog.json')

/** The library entry that documents component [name] (its `component` column starts with `pi.<name>`). */
function entryFor(entries: Entry[], name: string): Entry | undefined {
  const exact = entries.filter(e => e.component.split(/[\s·]/)[0] === `pi.${name}`)
  return exact.find(e => !/\s/.test(e.component.trim())) ?? exact[0]
}

export function loadCatalog(path = catalogPath): Entry[] {
  return JSON.parse(readFileSync(path, 'utf8')).components as Entry[]
}

const clean = (s: string | null | undefined) => (s ?? '').replace(/\s+/g, ' ').trim()

// Components the library documents under another name: the pi-ui `choice` block kept as a component (D4).
const OWN: Record<string, Pick<Entry, 'purpose' | 'props' | 'actions'>> = {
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
    purpose: 'The pi-ui choice block as a component: a short list of options and a Send button.',
    props: 'title; options[] {label, detail?}; multi (bool)',
    actions: 'submit {labels[]} (event choice.submit)',
  },
}

/** Components that need an agent function to be useful; left out where none are registered (on-device). */
const NEEDS_AGENT_FUNCTIONS = new Set(['PeoplePick'])

/** One line per custom component: name, purpose, props, actions. */
export function componentLines(entries = loadCatalog(), { agentFunctions = true }: { agentFunctions?: boolean } = {}): string[] {
  return A2UI_COMPONENTS.filter(name => agentFunctions || !NEEDS_AGENT_FUNCTIONS.has(name)).map(name => {
    const e = OWN[name] ?? entryFor(entries, name)
    if (!e) return `- ${name}`
    const actions = clean(e.actions)
    return `- ${name}: ${clean(e.purpose)} Props: ${clean(e.props)}.${actions && actions !== 'none' ? ` Actions: ${actions}.` : ''}`
  })
}

const fence = '```'

/**
 * The surface instructions Idea mode teaches next to the `pi-ui` rules (D9). With `agentFunctions: false`
 * (on-device sessions) components that depend on one are left out and the model is told there are none.
 */
export function a2uiInstructions(entries = loadCatalog(), { agentFunctions = true }: { agentFunctions?: boolean } = {}): string {
  return `
## Interactive surfaces (a2ui)
Use a pi-ui block to show something. Use an a2ui surface when the user has to give you something back: pick, rank, approve, fill in a date or a number, or tweak values; or to show progress you will update while you work. Lead with prose, put prose around the surface, and draw at most one surface per answer unless asked. Prefer one composite from pi.chat/v1 over many basic components.

Format: a fenced block with language a2ui, one A2UI v1.0 JSON message per line, each with "version":"1.0". Usually one createSurface line holds everything:
${fence}a2ui
{"version":"1.0","createSurface":{"surfaceId":"trip_dates","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Column","children":["title","start","go"]},{"id":"title","component":"Text","text":"## When do you leave?"},{"id":"start","component":"DateTimeInput","label":"Departure","enableDate":true,"value":{"@path":"/trip/start"}},{"id":"go","component":"Button","variant":"primary","child":"go_t","action":{"event":{"name":"trip.dates","context":{"start":{"@path":"/trip/start"}}}},"checks":[{"condition":{"@call":"required","args":{"value":{"@path":"/trip/start"}}},"message":"Pick a start date"}]},{"id":"go_t","component":"Text","text":"Use these dates"}],"dataModel":{"trip":{"start":""}}}}
${fence}
Rules:
- Components are a flat list; the one with id "root" is drawn. Children are ids: "child":"id", "children":["a","b"], or a template {"path":"/items","componentId":"row"} that repeats "row" for each item (inside it, relative paths like {"@path":"name"} read the item).
- Bind values with {"@path":"/pointer"}; call functions with {"@call":"formatCurrency","args":{...}}. Inputs write to the data model; nothing leaves the phone until a button's action fires, and then only that action's context.
- checks on an input or Button: [{"condition":{"@call":"required"|"regex"|"length"|"numeric"|"email","args":{...}},"message":"..."}]. A failing check disables the button and shows the message. Never draw your own error text.
- When the user acts you receive their next message as "A2UI action: {json}". Act on it. If they change an answer you receive a new action that replaces the earlier one.
- To update a surface later (progress, a growing list), send updateDataModel {"surfaceId","path","value"} or updateComponents for the same surfaceId in a later answer; the original surface updates in place. After you have acted on an answer, mark it final: {"version":"1.0","updateDataModel":{"surfaceId":"…","path":"/final","value":true}}.
- If you receive "A2UI error", resend the whole surface, corrected, with the same surfaceId.
- A button label is not consent. Sending, spending, scheduling or deleting still goes through the tool call, and the app asks the owner then.
- Images load only from URLs a tool result gave you; links open only when tapped.

Basic components: Text (text, variant caption|body; "# " for a heading), Image (url, description), Icon (name), Row and Column (children, justify, align; weight on children), List (children, direction), Card (child), Tabs (tabs [{title, child}]), Modal (trigger, content), Divider, Button (child, variant default|primary|borderless, action, checks), TextField (label, value, placeholder, variant shortText|longText|number|obscured, checks), CheckBox (label, value), ChoicePicker (label, options [{label, value}], value, variant mutuallyExclusive|multipleSelection, displayStyle checkbox|chips), Slider (label, min, max, steps, value), DateTimeInput (label, value, enableDate, enableTime, min, max).

pi.chat/v1 components (catalogId "pi.chat/v1"); each takes the props listed, literal or bound with @path. An action is a property named after the part of the action name after the dot: plan.approve goes in "approve":{"event":{"name":"plan.approve","context":{}}}. The component adds the values it collects (listed in braces) to the context itself; add your own ids in context if you need them:
${componentLines(entries, { agentFunctions }).join('\n')}
${agentFunctions ? '' : 'There are no agent functions in this session: never use callAgentFunction, and do not offer slot revalidation.\n'}`
}
