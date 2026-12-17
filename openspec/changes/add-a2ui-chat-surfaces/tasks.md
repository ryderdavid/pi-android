## 0. Spikes and contract checks
- [ ] 0.1 Confirm in `build/pi-contract/.../dist/` how an extension delivers a structured custom message that triggers a turn (D5). Record the API in design.md.
- [ ] 0.2 Add `dev.ynagai.a2ui:a2ui-core` and `a2ui-compose` (pinned) and confirm they resolve with AGP 9.5, Kotlin 2.4 and Compose BOM 2026.12 in CI (`APK modern36` and `APK sideload28`). Add the Apache-2.0 NOTICE.
- [ ] 0.3 Measure on the configured Chat model: token cost and first-try validity of 10 library surfaces written as `a2ui` against the same content as `pi-ui`.

## 1. Foundation (basic catalog, actions, receipts)
- [ ] 1.1 Create `app/pi/ui/a2ui/A2uiSurfaceHost` (the adapter) and a session-scoped surface store keyed by `surfaceId`, registered with `PiMemoryTrimmer`.
- [ ] 1.2 Hook the `a2ui` fence in `PiMarkdownComponents`, next to `pi-ui`. Rows that only update an existing surface render nothing.
- [ ] 1.3 Add Pi renderers for the basic catalog (Text, Image, Icon, Row, Column, List, Card, Tabs, Modal, Divider, Button, TextField, CheckBox, ChoicePicker, Slider, DateTimeInput). Use only `PiTheme` tokens, `tr()` strings and haptics on commit.
- [ ] 1.4 Evaluate `@checks` and disable Buttons that fail them.
- [ ] 1.5 Add `GenUiHost.act()`, the `a2ui.action` command and the receipt collapse. Add the offline-disabled state.
- [ ] 1.6 Daemon: allow and validate `a2ui.action` and `a2ui.error` in `knowledge-policy.ts`. Deliver actions in `knowledge-extension.mjs`. Write receipts as session entries.
- [ ] 1.7 Add the fallback card, one `a2ui.error` and a single repair. Enforce the limits from D7.
- [ ] 1.8 Generate the catalog instructions from `docs/design/genui-library/catalog.json` and teach them next to `pi-ui`.

## 2. Gen blocks as `pi.chat/v1` components and live updates
- [ ] 2.1 Wrap Comparison, Steps, Choice, Chart, Flow, Sketch, Brief and Sources as catalog components that reuse their existing composables, each with its typed action.
- [ ] 2.2 Stream progressively: apply each line as it arrives, use skeletons with monotonic height, and check that `RowHeightCache` and `TailFollow` hold up during streaming.
- [ ] 2.3 Apply in-place updates across messages (steps ticking, chart points appended).
- [ ] 2.4 Add the decision composites: plan review with editable steps, diff accept and reject, type-to-confirm destructive action, and pick-a-draft.

## 3. Input and assistant composites (from the library)
- [ ] 3.1 Inputs: range slider, stepper, rating, ranking (button fallback first), allocation sliders that sum to 100, recurrence picker and date-range picker.
- [ ] 3.2 Research and brainstorm: decision matrix with weights, 2x2 placement, dot voting, timeline, entity card and fact-check verdict.
- [ ] 3.3 Assistant: task progress with pause, resume and cancel; email triage; calendar slot picker; reminder and timer cards; smart-home device and scene controls; briefing cards.
- [ ] 3.4 Agent functions (`callAgentFunction`) for search-as-you-type and free/busy. Settle the frame question from the design's open questions.

## 4. Canvas tier
- [ ] 4.1 Add the `pi.Canvas` summary card and the sheet or canvas-pane host, using `PiWebViewBootstrap.ensureWholeDocumentDraw()`.
- [ ] 4.2 Lock down the WebView: refuse all requests, set the CSP, disable file and content access, and enforce the 512 KiB cap.
- [ ] 4.3 Add the `pi.canvas.*` postMessage bridge with native confirmation before any `a2ui.action`.

## 5. Verification
- [ ] 5.1 Unit tests: message parsing, binding and `@checks`, surface store updates, limits, and error and repair (`:protocol:test` and JVM tests).
- [ ] 5.2 Daemon tests: policy accepts and denies the new commands, action delivery, and receipt persistence.
- [ ] 5.3 Golden prompt gallery: about 30 prompts at 412 dp and 840 dp, light and dark, reviewed before each phase ships.
- [ ] 5.4 Local static guards (`check-startup-perf`, `check-i18n`, `check-android-apis`, `check-nested-comments`) and all 6 CI jobs green.
