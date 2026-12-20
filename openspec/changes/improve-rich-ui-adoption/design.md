## Context

Baseline: `main` at `344ae537`. Advisory review performed by Claude Fable 5.2 (thinking `high`) across `pi-remote-daemon/src/idea-prompt.mjs`, `pi-remote-daemon/src/a2ui-catalog.ts`, `pi-remote-daemon/src/idea-extension.mjs`, `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts`, `docs/design/genui-library/catalog.json`, `pi-remote-daemon/scripts/a2ui-measure.ts`, and pinned Pi SDK 1.10.0 (`dist/core/system-prompt.d.ts`, `dist/core/extensions/types.d.ts`), refined with owner product guidance:

- **Lightbulb = emphasize, not permit vs. ban**: Turning the lightbulb off should not hide rich UI from the model entirely. Project sessions have many moments (option comparisons, plans, choices, architecture flows, benchmarks, UI sketches) that benefit from rich rendering even when the bulb is off; lighting the bulb tells the model to lean harder into rich & interactive UI and unlocks the full 35-component `a2ui` catalog.
- **Root causes of reticence today**:
  1. `idea-prompt.mjs` is prohibition-heavy (6 restrictive rules vs. 2 permissive ones) and never names markdown tables or numbered option lists as the weaker phone output being replaced.
  2. Bulb-off injects zero rich-UI awareness (`unify-chat-into-idea-mode` D2), making it a hard permit-vs-ban gate.
  3. `a2ui-catalog.ts` omits `useWhen` (already populated on all 170 entries in `catalog.json`), emits zero composite examples (despite `a2uiSketch` existing for every entry), loses multi-variant props in `entryFor()` (`Entity`, `Chart`, `Quadrant`), duplicates 8 components across `pi-ui` and `a2ui`, and states an inconsistent show-vs-ask rule that strands display-only `a2ui` components (`Timeline`, `Verdict`, `Entity`, `Quadrant`, `DecisionMatrix`).
  4. `idea.ts` returns `{ systemPrompt: ... }` in `before_agent_start`, replacing the flat prompt instead of using SDK 1.10.0's `event.systemPromptOptions.sections`.
  5. `a2ui-measure.ts` forces an `a2ui` fence on every prompt with `--no-tools`, so nothing measures natural trigger recall, false-draw rate, or markdown-table leakage.

## Goals / Non-Goals

**Goals:**
- Make the lightbulb an **emphasis hint** (compact ~400-token baseline awareness of native `pi-ui` blocks + Mermaid/LaTeX when off; full proactive policy + intent-grouped 35-component `a2ui` catalog when on).
- Keep project sessions **rich-UI-friendly** (welcoming comparisons, choices, plans, flows, charts, and sketches while keeping actual code, diffs, logs, and intermediate tool turns plain).
- Measure real unforced trigger rate, false-draw rate, markdown-table leakage, and first-try structural validity before and after prompt changes.
- Use Pi SDK 1.10.0 native `systemPromptOptions.sections` for clean XML-wrapped injection and toggling.
- Track lightweight aggregate rich-UI adoption counters in `pi-remote-daemon` (split by bulb on/off) with zero content leakage.

**Non-Goals:**
- Per-turn `context`-hook reminders, app-side "Draw this" message actions, or an `ask_owner` tool (intentionally deferred to a follow-up change pending eval measurements from this change).
- Changing any Android Compose `pi-ui` or `a2ui` renderers or adding new `PiChatCatalog` components.
- Changing Idea mode defaults (on in Scratch, off in projects) or the `/idea` command / `idea.mode` persistence format.

## Decisions

### D1. Two-tier lightbulb prompt: compact baseline (off) vs. full emphasis (on)
Supersedes `unify-chat-into-idea-mode` D2 ("Off teaches nothing"):
- **Lightbulb OFF (`baselinePrompt()`)**: ~350–450 tokens placed in `sections.idea_mode`. Tells the model the owner reads on a phone that natively renders `pi-ui` blocks (`comparison`, `choice`, `steps`, `flow`, `chart`, `sketch`, `brief`, `sources`) plus Mermaid and LaTeX, with compact 1-line schemas and a clear rule: use a native block whenever a visual beats a markdown table or numbered option list; keep short answers, code, diffs, and logs plain. Costs <10% of the full catalog so coding sessions stay lean while never banning rich elements.
- **Lightbulb ON (`ideaPrompt()`)**: Full proactive visual & interactive policy + worked examples + complete intent-grouped `a2ui` catalog with `useWhen` triggers and composite `a2uiSketch` examples, signaling to emphasize rich visuals and interactive surfaces strongly.
- `registerIdeaMode()` takes `{ defaultOn, prompt, baselinePrompt? }` so both `idea-extension.mjs` (Mac Studio) and `pi-android-bridge` (on-device, via `build-bundle.mjs`) share the exact same two-tier behavior.

### D2. Shape-driven policy that welcomes rich UI in both Scratch and projects
Restructure `pi-remote-daemon/src/idea-prompt.mjs`:
- **Order**:
  1. Phone-screen rationale + shape→component routing list (explicitly contrasting native cards/surfaces against markdown tables and numbered option lists).
  2. Context nuance:
     - **Scratch**: Lean eagerly toward rich blocks and interactive surfaces whenever a shape fits; include the move-to-project section.
     - **Project**: Tool work, code edits, diffs, and logs stay plain text (and never draw between intermediate tool calls), **while rich blocks and surfaces are actively welcomed** whenever comparing options/architectures, proposing a plan (`PlanReview`), asking the owner to choose (`choice` / `Rank` / `DecisionMatrix`), mapping a flow/system (`flow` / Mermaid), visualizing metrics/benchmarks (`chart`), or sketching a UI (`sketch`).
  3. Explicit plain-text allowlist (1–2 sentence answers, definitions, small talk, code, commands, diffs, logs) + back-off rule (stop offering surfaces after two ignored surfaces in a row or if asked for plain text).
  4. 2–3 concise full worked answers (prose + `pi-ui`, prose + composite `a2ui`, and one plain-text negative).
  5. Grammar & intent-grouped catalog reference.
  6. 2-line policy recap at the very end so the final tokens reinforce the shape rule rather than the `Canvas` prop line.

### D3. Catalog overhaul in `a2ui-catalog.ts`
- **Intent grouping**: Organize the 35 `pi.chat/v1` components into clear intent groups (*Decide & compare*, *Collect input*, *Plan & progress*, *Evidence & timelines*, *Tasks & daily life*, *Custom artifacts / Canvas*).
- **Emit `useWhen`**: Clean stale migration strings (e.g. `"Existing block; gains column pick"`) and emit concise `When: ...` triggers on every component line.
- **Deduplicate overlapping blocks**: Replace the contradictory *"pi-ui to show, a2ui to ask"* split with one clear rule: use `pi-ui` for the core display blocks (`comparison`, `steps`, `choice`, `chart`, `flow`, `sketch`, `brief`, `sources`, `move`), and use `a2ui` whenever the owner needs to respond/adjust through the surface OR the component exists only in `a2ui` (`Timeline`, `Verdict`, `Entity`, `Quadrant`, `DecisionMatrix`, `PlanReview`, `Confirm`, `Rank`, `DateRange`, `Canvas`, etc.). Stop re-teaching the 8 duplicate `pi-ui` blocks as redundant standalone `a2ui` entries.
- **Fix multi-variant resolution**: Update `entryFor()` to merge all matching entries for `Entity` (`person|org|place|product`), `Chart` (`bar|line|area|scatter|stack`), and `Quadrant` (display + `input=true` `positions`), keeping `test/a2ui.test.ts` parity with `PiChatCatalog.CUSTOM` green.
- **Composite examples**: Include compact, validated composite `a2ui` examples built from `catalog.json`'s `a2uiSketch` for high-frequency interactive/rich surfaces (`Rank`, `DecisionMatrix`, `PlanReview`, `Confirm`, `Timeline`, `DateRange`).

### D4. Native SDK 1.10.0 section injection in `idea.ts`
In `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts`:
- Mutate `event.systemPromptOptions.sections.idea_mode` in `before_agent_start`:
  - When `on`: `event.systemPromptOptions.sections.idea_mode = options.prompt()`
  - When `!on`: if `options.baselinePrompt` is provided, set `event.systemPromptOptions.sections.idea_mode = options.baselinePrompt()`; otherwise `delete event.systemPromptOptions.sections.idea_mode`.
- Verified against pinned `build/pi-contract/node_modules/@earendil-works/pi-coding-agent/dist/core/extensions/types.d.ts:768` and `system-prompt.d.ts:25-84`: `systemPromptOptions.sections` is mutable, XML-wrapped as `<idea_mode>...</idea_mode>`, and diffed via section patches on toggle.

### D5. Unforced trigger-rate eval harness & aggregate daemon telemetry
- **Eval (`pi-remote-daemon/scripts/idea-trigger-eval.ts` + `idea-trigger-prompts.json`)**:
  - Runs through the real extension (`--extension pi-remote-daemon/src/idea-extension.mjs`) with tools and agent context enabled, across Gemini and Claude, covering 5 buckets: Scratch positives, project rich-UI positives (comparisons, plans, architecture flows, UI sketches — tested both bulb-off and bulb-on), plain-text negatives (1–2 sentence questions, small talk), pure coding/diff turns, and multi-turn depth (after plain-markdown turns).
  - Supports `--variant baseline|candidate` and `--model <provider/id>` for A/B comparison.
  - Reports positive recall, negative/pure-coding false-draw rate, markdown-table leakage, and first-try validity.
- **Daemon telemetry (`pi-remote-daemon/src/session.ts` & `server.ts`)**:
  - Tracks aggregate in-memory counters split by bulb state (`on` / `off`): `turns`, `piUiByType`, `a2uiByComponent`, `markdownTables`, `a2uiErrors` — zero transcript text or session IDs — exposed on authenticated `/api/v1/health` (`ideaMetrics`).

## Risks / Trade-offs

- [~400 tokens added to bulb-off project sessions] → Small (<10% of the full 5k Idea catalog), prompt-cached across turns, and directly fulfills "bulb is an emphasis hint, not permit vs. ban".
- [More proactive wording causes over-drawing on 1-liners or pure diff turns] → Guarded by explicit plain-text allowlist, no blocks between intermediate tool calls, back-off rule, and hard near-zero false-draw gate on plain-text/pure-coding fixtures in the eval.
- [Prompt size grows with `useWhen` + composite examples when bulb is on] → Offset by deduplicating the 8 overlapping entries and keeping examples concise (~5–6k tokens total).
- [Existing `idea.test.ts` asserts bulb-off adds nothing to systemPrompt] → Intentionally updated to assert compact baseline section when off and full emphasized section when on.

## Migration Plan

1. Implement and run `idea-trigger-eval.ts` against the current prompt to record baseline numbers (Gemini + Claude, Scratch + project, bulb off & on).
2. Implement two-tier policy rewrite, catalog overhaul, SDK section injection, on-device bundle rebuild, and daemon counters.
3. Re-run `idea-trigger-eval.ts` to verify higher positive recall (in both Scratch and project decision/plan/architecture turns), lower markdown-table leakage, high first-try validity, and near-zero false-draw rate on plain-text negatives and pure coding turns.
4. Run daemon tests, `sdk-host` contract + runtime tests, and CI, then roll out the daemon release (and build/deploy APK if desired).
