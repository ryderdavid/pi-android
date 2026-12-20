## Why

Even when Idea mode is enabled, models remain noticeably reticent to emit native `pi-ui` blocks and `a2ui` interactive surfaces, defaulting instead to plain markdown tables and numbered option lists. Furthermore, turning the lightbulb off currently removes 100% of visual UI awareness, effectively turning the lightbulb into a permit-vs-ban switch instead of a hint to emphasize rich elements — leaving project sessions unable to draw useful comparisons, flows, sketches, charts, or choices unless the owner remembers to toggle the bulb first.

Root-cause review of `idea-prompt.mjs`, `a2ui-catalog.ts`, `idea.ts`, and `a2ui-measure.ts` shows the underlying issues: the policy is dominated by prohibitions, never names markdown tables/option lists as the weaker fallback on a phone, omits `useWhen` triggers and composite `a2uiSketch` examples from `catalog.json`, loses multi-variant component props (`Entity`, `Chart`, `Quadrant`), duplicates 8 components across grammars, replaces the whole system prompt string instead of using SDK 1.10.0 `sections`, and has no unforced trigger-rate eval or daemon counter to measure real adoption.

## What Changes

- **Two-tier lightbulb semantics (baseline awareness vs. full Idea emphasis)**:
  - **Lightbulb OFF (baseline)**: Inject a compact (~400-token) `idea_mode` section teaching the core native `pi-ui` blocks (`comparison`, `choice`, `steps`, `flow`, `chart`, `sketch`, `brief`) and native Mermaid/LaTeX so any session — including project work — can naturally use rich visuals whenever a visual beats a markdown table or option list, without paying the full 5k-token catalog cost.
  - **Lightbulb ON (emphasize rich & interactive UI)**: Expand the `idea_mode` section to the full proactive visual policy plus the complete intent-grouped `a2ui` interactive surface catalog, `useWhen` triggers, and composite `a2uiSketch` examples, signaling to the model to lean strongly into rich visual and interactive cards.
- **Shape-driven policy rewrite (`idea-prompt.mjs`)**: Replace the prohibition-heavy intro/policy with phone-UX rationale, explicit shape→component routing (naming markdown tables and numbered option lists as weaker fallbacks), an explicit plain-text allowlist (1–2 sentence answers, definitions, small talk, code, commands, diffs, logs), rich-UI-friendly project guidance (code/diffs stay plain and no blocks between intermediate tool calls, while architecture flows, option comparisons, `PlanReview`, benchmarks/charts, and UI sketches are actively encouraged), 2–3 full worked answers (including a plain-text negative), and a concise 2-line end-of-prompt policy recap.
- **A2UI & `pi-ui` catalog overhaul (`a2ui-catalog.ts`)**: Emit cleaned `useWhen` triggers from `catalog.json`, group components by user intent, eliminate the contradictory show/ask split and duplicate teaching of the 8 overlapping components, fix `entryFor()` so multi-variant components (`Entity`, `Chart`, `Quadrant`) expose all variant props, and include concrete composite examples derived from `a2uiSketch` (`Rank`, `DecisionMatrix`, `PlanReview`, `Confirm`, `Timeline`, `DateRange`). Keep on-device `idea-prompt.generated.ts` + `host.bundle.mjs` synced.
- **Section-based prompt injection (`idea.ts`)**: Switch `before_agent_start` from replacing `event.systemPrompt` to mutating `event.systemPromptOptions.sections["idea_mode"]` (SDK 1.10.0 native section patching) so baseline↔emphasized toggles patch cleanly in place.
- **Unforced trigger-rate evaluation harness**: Add a naturalistic eval script (`pi-remote-daemon/scripts/idea-trigger-eval.ts` + prompt fixture) running through the real `idea-extension.mjs` path (with tools + `AGENTS.md`) across Gemini and Claude, Scratch and project workspaces (both bulb-off baseline and bulb-on emphasis), turn 1 and multi-turn depth, measuring positive recall, negative/coding false-draw rate, markdown-table leakage, and first-try validity.
- **Daemon rich-UI telemetry counter (`pi-remote-daemon`)**: Record aggregate per-turn counters (blocks/surfaces by type, markdown tables emitted, and A2UI error counts — split by bulb on/off, zero transcript content) exposed via `/api/v1/health`.

## Capabilities

### New Capabilities

- `idea-mode-prompting`: Two-tier lightbulb prompting (compact baseline rich-UI awareness when off, full proactive Idea & A2UI emphasis when on), intent-grouped catalog generation, SDK section injection, unforced trigger-rate evaluation, and aggregate daemon telemetry.

### Modified Capabilities

- (none)

## Impact

- `pi-remote-daemon/src/idea-prompt.mjs`
- `pi-remote-daemon/src/a2ui-catalog.ts`
- `pi-remote-daemon/src/idea-extension.mjs`
- `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts` & `idea-prompt.generated.ts`
- `app/src/main/assets/guest/sdk-host/host.bundle.mjs` (rebuilt via `tools/sdk-host/build-bundle.mjs`)
- `pi-remote-daemon/src/session.ts` & `server.ts` (aggregate telemetry counter, no transcript content)
- `pi-remote-daemon/scripts/idea-trigger-eval.ts` & fixture prompts
- `pi-remote-daemon/test/idea.test.ts` & `a2ui.test.ts`, plus `tools/sdk-host/test.mjs`
- Note: updates `unify-chat-into-idea-mode` D2 ("Off teaches nothing") intentionally so the bulb functions as an emphasis hint rather than a permit-vs-ban gate, while keeping bulb-off overhead compact (~400 tokens).
