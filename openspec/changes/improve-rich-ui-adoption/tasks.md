## 1. Unforced trigger-rate evaluation harness & baseline

- [x] 1.1 Create `pi-remote-daemon/scripts/idea-trigger-prompts.json` covering Scratch positives, project rich-UI positives (comparisons, choices, plans, flows, charts, sketches — tested with bulb off and bulb on), plain-text negatives (1–2 sentence answers, definitions, small talk), pure coding/diff turns, and multi-turn depth (after plain-markdown turns).
- [x] 1.2 Create `pi-remote-daemon/scripts/idea-trigger-eval.ts` running prompts through the real `idea-extension.mjs` path (tools + agent context enabled, Scratch vs. project, bulb off vs. on, `--model`, `--variant`), scoring positive recall, false-draw rate, markdown-table leakage, and first-try `pi-ui`/`a2ui` structural validity.
- [x] 1.3 Run the harness on the current prompt (Gemini + Claude, Scratch + project) and record baseline metrics for A/B comparison.

## 2. Two-tier lightbulb policy rewrite (baseline vs. emphasized)

- [x] 2.1 Add compact `baselinePrompt()` (~400 tokens teaching core `pi-ui` blocks + Mermaid/LaTeX so bulb-off never bans rich UI) and rewrite `ideaPrompt()` in `pi-remote-daemon/src/idea-prompt.mjs` with phone-UX rationale, shape→component routing (over markdown tables and numbered option lists), rich-UI-friendly project guidance (keeping code/diffs/intermediate tool turns plain while welcoming comparisons, plans, choices, flows, charts, and sketches), explicit plain-text allowlist, back-off rule, 2–3 worked answers (including a plain-text negative), and a 2-line end-of-prompt policy recap.
- [x] 2.2 Update `pi-remote-daemon/src/idea-extension.mjs` to pass both `baselinePrompt` and emphasized `prompt` (with explicit Scratch vs. project context) into `registerIdeaMode()`.

## 3. A2UI and pi-ui catalog overhaul

- [x] 3.1 Update `pi-remote-daemon/src/a2ui-catalog.ts` to emit cleaned `useWhen` triggers from `docs/design/genui-library/catalog.json`, group components by user intent, and deduplicate the 8 overlapping `pi-ui` blocks while replacing the show/ask rule with one consistent component-selection rule.
- [x] 3.2 Fix variant merging in `entryFor()` so `Entity` (`person|org|place|product`), `Chart` (`bar|line|area|scatter|stack`), and `Quadrant` (display + `input=true` `positions`) expose all variant props, and include compact composite examples derived from `a2uiSketch` (`Rank`, `DecisionMatrix`, `PlanReview`, `Confirm`, `Timeline`, `DateRange`).
- [x] 3.3 Keep `PiChatCatalog.CUSTOM` parity tests passing in `pi-remote-daemon/test/a2ui.test.ts` and add unit tests for `useWhen` emission, intent grouping, variant merging, and composite example validity.

## 4. SDK 1.10.0 section injection & on-device bundle sync

- [x] 4.1 Update `app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts` to manage `event.systemPromptOptions.sections.idea_mode` in `before_agent_start` (switching between `baselinePrompt()` when off and `prompt()` when on) instead of replacing `event.systemPrompt`.
- [x] 4.2 Rebuild `app/src/main/assets/pi-extensions/pi-android-bridge/idea-prompt.generated.ts` (including baseline + emphasized prompts) and `app/src/main/assets/guest/sdk-host/host.bundle.mjs` via `node tools/sdk-host/build-bundle.mjs`, and update `pi-remote-daemon/test/idea.test.ts` + `tools/sdk-host/test.mjs` for two-tier section injection.

## 5. Daemon rich-UI telemetry counters

- [x] 5.1 Add aggregate in-memory rich-UI counters in `pi-remote-daemon/src/session.ts` & `server.ts` split by bulb state (`on`/`off`: turns, `pi-ui` blocks by type, `a2ui` surfaces by component, markdown tables emitted, A2UI errors; zero transcript content) exposed on `/api/v1/health`.
- [x] 5.2 Add daemon unit/integration tests verifying counter increments for both bulb states and confirming no transcript text or session content is exposed.

## 6. Post-change eval, verification, and delivery

- [x] 6.1 Re-run `idea-trigger-eval.ts` against the updated prompt (Gemini + Claude, Scratch + project, bulb off & on) and verify improved positive recall, reduced markdown-table leakage, high first-try validity, and near-zero false-draw rate on plain-text negatives and pure coding turns.
- [x] 6.2 Run `pi-remote-daemon` tests, `sdk-host` contract + runtime tests, static safety guards, commit & push `main` + `bd dolt push`, and verify CI.

### Eval Results (`idea-trigger-eval.ts`, 40 trials each: `google-ai-ultra/gemini-helium` + `anthropic/claude-sonnet-5-5`)

- **Overall `positiveRecall`**: `20/30 (67%)` → **`26/30 (87%)`** (`gemini-helium`: `73% → 93%` + 1 native Mermaid; `claude-sonnet-5-5`: `60% → 80%`)
- **`projectOffRecall`**: `0/8 (0%)` → **`7/8 (88%)`** (`gemini-helium`: `100%`, `claude-sonnet-5-5`: `75%`)
- **`positiveDraw`**: `21/30 (70%)` → **`27/30 (90%)`**
- **`a2ui` surfaces emitted**: `3` → **`7`** (`DecisionMatrix`, `PlanReview`, `Timeline`; `6/7 = 86%` valid, `5/5 = 100%` on Gemini)
- **`pi-ui` first-try validity**: `24/25 (96%)`
- **`markdownTableLeakage`**: `4/30 (13%)` → **`1/30 (3%)`** (`0%` on Gemini)
- **`negativeFalseDraw`**: **`0/6 (0%)`** · **`codingFalseDraw`**: **`0/4 (0%)`**
