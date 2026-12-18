## 0. Spikes and contract checks
- [x] 0.1 Confirm how an action reaches the agent as structured input that starts a turn: `AgentSession.sendCustomMessage` with `triggerTurn` and `deliverAs` (pi-coding-agent 1.10.0, recorded in D5, D6 and D11).
- [x] 0.2 Add `dev.ynagai.a2ui:a2ui-core` and `a2ui-compose` (pinned) and confirm they resolve with AGP 9.5, Kotlin 2.4 and Compose BOM 2026.12 in CI (`APK modern36` and `APK sideload28`). Add the Apache-2.0 NOTICE.
- [ ] 0.3 Measure on the configured Chat model: token cost and first-try validity of 10 library surfaces written as `a2ui` against the same content as `pi-ui`. **Needs owner:** the Chat model runs on the Mac; run `node pi-remote-daemon/scripts/a2ui-measure.ts [--model provider/id]` there (prompts in `scripts/a2ui-measure-prompts.json`).

## 1. Foundation (basic catalog, actions, receipts)
- [x] 1.1 Create `app/pi/ui/a2ui/A2uiSurfaceHost` (the adapter) and a session-scoped surface store keyed by `surfaceId`, registered with `PiMemoryTrimmer`.
- [x] 1.2 Hook the `a2ui` fence in `PiMarkdownComponents`, next to `pi-ui`. Rows that only update an existing surface render nothing.
- [x] 1.3 Add Pi renderers for the basic catalog (Text, Image, Icon, Row, Column, List, Card, Tabs, Modal, Divider, Button, TextField, CheckBox, ChoicePicker, Slider, DateTimeInput), following the outbound-content rules in D13. Use only `PiTheme` tokens, `tr()` strings and haptics on commit.
- [x] 1.4 Evaluate `@checks` and disable Buttons that fail them.
- [x] 1.5 Add `sdk-host/commands/a2ui.mjs` with `a2ui.action` and `a2ui.error`, each calling `sendCustomMessage` with the `deliverAs` rules from D5. Rebuild `host.bundle.mjs` and add contract and runtime tests.
- [x] 1.6 Add `GenUiHost.act()`, render `customType: "a2ui.action"` natively as the receipt with Change (superseding actions, hidden when `final`), rehydrate answered surfaces from those entries on load, and add the offline state ("Waiting for connection", input kept, Send enabled again on reconnect).
- [x] 1.7 Daemon: allow and validate `a2ui.action`, `a2ui.error` and `a2ui.call` in `knowledge-policy.ts`, with size limits and catalog-declared names only.
- [x] 1.8 Add the fallback card with a "Redrawing…" shimmer, `a2ui.error`, up to two automatic repairs, then "Try again". Enforce the limits from D7.
- [x] 1.10 Chat extension: add the D14 `tool_call` confirm gate using `ctx.ui.confirm`, built from the real tool arguments, with the confirm list in the daemon's private config. Render `ui.confirm` for these as a native confirm card.
- [x] 1.9 Generate the catalog instructions from `docs/design/genui-library/catalog.json` and teach them next to `pi-ui`.

## 2. Gen blocks as `pi.chat/v1` components and live updates
- [x] 2.1 Wrap Comparison, Steps, Choice, Chart, Flow, Sketch, Brief and Sources as catalog components that reuse their existing composables, each with its typed action.
- [x] 2.2 Stream progressively: apply each line as it arrives, use skeletons with monotonic height, and check that `RowHeightCache` and `TailFollow` hold up during streaming.
- [x] 2.3 Apply in-place updates across messages (steps ticking, chart points appended), and add the Live chip above the composer for updating surfaces that are off screen.
- [x] 2.4 Add the decision composites: plan review with editable steps, diff accept and reject, type-to-confirm destructive action, and pick-a-draft.

## 3. Input and assistant composites (from the library)
- [x] 3.1 Inputs: range slider (native Material 3), stepper, rating, ranking and 2x2 placement (drag only from a grip handle or long-press, a 24 dp scroll gutter, arrow buttons kept for TalkBack), allocation sliders that sum to 100, recurrence picker and date-range picker.
- [x] 3.2 Research and brainstorm: decision matrix with weights, 2x2 placement, dot voting, timeline, entity card and fact-check verdict.
- [x] 3.3 Assistant: task progress with pause, resume and cancel; email triage; calendar slot picker; reminder and timer cards; smart-home device and scene controls; briefing cards.
- [x] 3.4 Agent functions (D11): the `a2ui.call` host command over the `a2ui:call`, `a2ui:result` and `a2ui:cancel` bus channels, with the shimmer pending state, 250 ms debounce, "Still searching…" after 10 seconds, and failure with Retry only on error, disconnect or 60 seconds, plus read-only Chat extension handlers for contacts search, free/busy and slot revalidation through `retrieval.ts`.

## 4. Canvas tier
- [x] 4.1 Add the `pi.Canvas` summary card and the sheet or canvas-pane host, using `PiWebViewBootstrap.ensureWholeDocumentDraw()`.
- [x] 4.2 Lock down the WebView: refuse all requests, set the CSP, disable file and content access, and enforce the 512 KiB cap.
- [x] 4.3 Add the `pi.canvas.submit` postMessage bridge. The first submit per open canvas shows a native confirmation of the exact payload; later submits from the same open canvas go through and leave receipts.

## 5. Verification
- [x] 5.1 Unit tests: message parsing, binding and `@checks`, surface store updates, limits, and error and repair (`:protocol:test` and JVM tests).
- [x] 5.2 Daemon tests: policy accepts and denies the new commands, action delivery, and receipt persistence. (Policy, D14 gate and D11 handlers in `pi-remote-daemon/test/a2ui.test.ts`; delivery and receipt persistence run against the same `host.bundle.mjs` in `tools/sdk-host/test.mjs`.)
- [ ] 5.3 Golden prompt gallery: about 30 prompts at 412 dp and 840 dp, light and dark, reviewed before each phase ships. **Deferred (needs owner):** 32 prompts with their surfaces are in `protocol/src/test/resources/a2ui-golden/gallery.json` and fold cleanly in `A2uiGoldenGalleryTest`; the screenshots need a device or emulator, which this workspace does not have.
- [ ] 5.4 Local static guards (`check-startup-perf`, `check-i18n`, `check-android-apis`, `check-nested-comments`) and all 6 CI jobs green. **Half done:** the four guards pass locally. **Deferred (needs owner):** Actions is now enabled; the final push starts the 6 jobs, whose results the owner reads in the Actions tab (this session cannot reach the Actions API; see PROGRESS.md).
