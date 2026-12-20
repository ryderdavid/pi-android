## ADDED Requirements

### Requirement: Lightbulb acts as an emphasis hint, not a permit-vs-ban gate
The Idea mode lightbulb SHALL distinguish between compact baseline rich-UI awareness (bulb off) and full rich/interactive UI emphasis (bulb on), rather than banning rich elements when off.

#### Scenario: Bulb off provides compact baseline rich-UI awareness
- **WHEN** a session runs a turn with the Idea mode lightbulb off (such as a default project session)
- **THEN** the `idea_mode` system prompt section includes a compact baseline reference to native `pi-ui` blocks (`comparison`, `choice`, `steps`, `flow`, `chart`, `sketch`, `brief`) and native Mermaid/LaTeX so the model may use rich visuals whenever they genuinely beat plain markdown, while keeping prompt overhead small

#### Scenario: Bulb on emphasizes rich and interactive UI
- **WHEN** a session runs a turn with the Idea mode lightbulb on (default in Scratch, or toggled on in a project)
- **THEN** the `idea_mode` system prompt section expands to the full proactive visual policy, worked examples, and complete intent-grouped `a2ui` interactive surface catalog

### Requirement: Shape-driven Idea mode policy that stays rich-UI-friendly in projects
`ideaPrompt()` SHALL teach a shape-driven visual policy that explains the phone-screen native card UX, explicitly positions `pi-ui` blocks and `a2ui` surfaces as the normal representation over markdown tables and numbered option lists, lists explicit plain-text cases (1–2 sentence answers, definitions, small talk, code, commands, diffs, logs), welcomes rich visuals in project sessions whenever a comparison, choice, plan, architecture flow, chart, or UI sketch clarifies the answer (while keeping actual code/diffs plain and avoiding blocks between intermediate tool calls), includes worked examples (including a plain-text negative), and closes with a short end-of-prompt policy recap.

#### Scenario: Scratch context leans strongly toward drawing
- **WHEN** `ideaPrompt()` builds the emphasized prompt for a Scratch session
- **THEN** it encourages drawing native blocks or surfaces whenever an answer matches a visual or interactive shape, and includes the move-to-project section

#### Scenario: Project context welcomes helpful rich UI without burying code
- **WHEN** `ideaPrompt()` builds the prompt for a project session
- **THEN** it keeps code edits, diffs, commands, and logs in plain text and avoids visual blocks between intermediate tool calls, while actively encouraging rich blocks/surfaces for option comparisons, plans (`PlanReview`), choices, architecture flows, benchmark charts, and UI sketches

#### Scenario: Plain-text guardrails and back-off stay explicit
- **WHEN** `ideaPrompt()` is generated for either Scratch or a project
- **THEN** the prompt explicitly specifies that 1–2 sentence answers, definitions, small talk, code, commands, diffs, and logs stay plain text, and instructs the model to back off if the owner ignores two consecutive surfaces or asks for plain text

### Requirement: Intent-grouped A2UI and pi-ui catalog with triggers, variants, and composite examples
`a2uiInstructions()` SHALL generate catalog guidance from `docs/design/genui-library/catalog.json` that includes cleaned `useWhen` triggers, groups components by user intent, merges multi-variant component definitions (`Entity`, `Chart`, `Quadrant`) without dropping variant props, avoids contradictory show/ask rules and duplicate definitions for overlapping blocks, and includes concrete composite surface examples derived from `a2uiSketch`.

#### Scenario: Multi-variant components preserve all variants
- **WHEN** `a2uiInstructions()` renders the component catalog
- **THEN** `Entity` documents its `person`, `org`, `place`, and `product` kinds, `Chart` documents its `bar`, `line|area`, `scatter`, and `stack` kinds, and `Quadrant` documents both display and interactive `input=true` (`positions`) usage

#### Scenario: Composite examples and triggers are present
- **WHEN** `a2uiInstructions()` is generated for Mac Studio or on-device hosts
- **THEN** every listed component includes its `useWhen` trigger condition, components are organized into intent groups, and concrete composite `a2ui` examples (covering `Rank`, `DecisionMatrix`, `PlanReview`, `Confirm`, `Timeline`, and `DateRange`) are included

#### Scenario: On-device prompt stays in sync with daemon source
- **WHEN** `tools/sdk-host/build-bundle.mjs` runs
- **THEN** `app/src/main/assets/pi-extensions/pi-android-bridge/idea-prompt.generated.ts` and `host.bundle.mjs` embed both the compact baseline prompt and the full emphasized prompt (without research or agent-function-only components) and pass `tools/sdk-host/test.mjs` sync checks

### Requirement: Section-based Idea mode prompt injection
`registerIdeaMode()` SHALL manage the Idea mode prompt via the Pi SDK 1.10.0 `before_agent_start` structured `systemPromptOptions.sections` map under a dedicated `idea_mode` section key rather than replacing `event.systemPrompt` as a flat string.

#### Scenario: Toggle patches only the dedicated section
- **WHEN** Idea mode switches between off (baseline) and on (emphasized) across turns
- **THEN** `before_agent_start` updates `event.systemPromptOptions.sections.idea_mode` without overwriting other prompt sections, allowing the SDK to emit a clean section patch

### Requirement: Unforced trigger-rate evaluation harness
The repository SHALL include an evaluation script that runs naturalistic, unforced user prompts through the real Idea mode extension path (with tools and agent context files enabled) and reports positive recall, negative/coding false-draw rate, markdown-table leakage, and first-try structural validity across Scratch and project contexts (both bulb off and bulb on).

#### Scenario: Baseline and A/B comparison
- **WHEN** the harness is run against the baseline prompt and a candidate prompt variant on positive, negative, project-decision, coding-turn, and multi-turn fixtures
- **THEN** it reports recall on positive prompts (both Scratch and project decision points), false-draw rate on plain-text negatives and pure coding turns, markdown-table leakage count, and first-try structural validity for both `pi-ui` and `a2ui` outputs without modifying session history

### Requirement: Aggregate daemon rich-UI telemetry counters
The Mac Studio daemon SHALL track in-memory aggregate counts of rich UI outcomes across turns — split by Idea bulb state (on vs. off) — specifically counts of emitted `pi-ui` blocks by type, emitted `a2ui` surfaces by component, markdown tables emitted, and A2UI error frames, without storing or exposing any prompt or transcript text, and SHALL expose these counts on an authenticated status/health endpoint.

#### Scenario: Counters increment without leaking content
- **WHEN** a turn finishes with a `comparison` block, a markdown table, or an A2UI error frame
- **THEN** the corresponding aggregate counters increment under the session's current bulb state and are readable by authenticated clients with no message text, titles, or session content exposed
