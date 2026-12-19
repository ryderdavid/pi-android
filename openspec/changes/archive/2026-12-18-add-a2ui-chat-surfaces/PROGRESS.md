# Progress: add-a2ui-chat-surfaces

Branch `feat/a2ui-chat-surfaces` (from `origin/feature/pi-studio`).

## CI status (applies to every phase below)

Until the end of this work GitHub Actions was off on the fork `ryderdavid/pi-android`, so no push before the last
one started a run. The owner has since enabled Actions; the final push of this branch starts all 6 jobs. This session's
proxy blocks the Actions API (`gh run list` / `gh run watch` answer 403), so the results were not watched from here:
**read them under the repository's Actions tab for branch `feat/a2ui-chat-surfaces`.**

The same checks were run locally instead, on an x86_64 workspace with an Android SDK (platform 37.1, build-tools 37)
installed for this work:

| CI job | Local equivalent | Result |
|---|---|---|
| Static safety guards | `check-nested-comments`, `check-android-apis`, `check-i18n`, `check-startup-perf` | green |
| SDK Host | `contract.mjs`, `test.mjs` (bundle entry) | green |
| JVM unit tests | `./gradlew :protocol:test :app:testDebugUnitTest` | green |
| APK modern36 / sideload28 | `./gradlew :app:compileDebugKotlin` (Kotlin + Compose compile of :app; no runtime assets, no signing) | compiles |
| tawcroot | not run (needs the NDK; untouched by this change) | n/a |

The APK jobs also assemble the runtime and sign; only the compile half was reproducible here.

## Phase 0

- 0.1 was done before this work (D5/D6/D11).
- 0.2 `dev.ynagai.a2ui:a2ui-core` and `a2ui-compose` pinned at 0.3.0 (the newest release), NOTICE added (repo root and
  `assets/licenses`). Resolves with AGP 9.5.3, Kotlin 2.4.21 and Compose BOM 2026.12.00 (local compile).
  **Finding:** 0.3.0 reads the v1.0 *draft* wire format (`"version":"v1.0"`, `{"path"}`, `{"call"}`). The current
  v1.0 format the model is taught (`"version":"1.0"`, `@path`, `@call`) is normalised in the adapter
  (`A2uiWire.normalize`), so the library is not forked. Remove the shim when a release reads current v1.0.
  Catalog entity names must be UAX #31 identifiers, so `pi.Steps` is written `Steps` inside catalog `pi.chat/v1`;
  the `pi.` notation is accepted and stripped.
- 0.3 **Needs owner.** `pi-remote-daemon/scripts/a2ui-measure.ts` + `a2ui-measure-prompts.json` (10 prompts) measure
  output tokens and first-try validity for a2ui vs pi-ui on the Mac's configured Chat model.

## Phase 1

Tasks 1.1–1.10 done.

- Host (`sdk-host/commands/a2ui.mjs`): `a2ui.action`, `a2ui.error` (official `sendCustomMessage`), `a2ui.call`,
  `a2ui.cancel` (event bus). Bundle rebuilt. Tests: 22 runtime checks + 2 contract checks.
- Daemon: policy rules, taught catalog generated from `catalog.json`, D14 confirm gate. Tests: `test/a2ui.test.ts` (7).
- Protocol (`app.pi.protocol.a2ui`): fold, wire normalisation, receipts, outbound rule, repair budget, call tracker.
  Tests: `A2uiSessionFoldTest` (21), `A2uiPoliciesTest` (9).
- App (`app/pi/ui/a2ui`): store, fence hook, 16 Pi renderers, checks, actions, receipts with Change, offline,
  fallback card with repair, D13 images and links. Tests: `PiChatCatalogDefinitionTest` (4).
- 1.10's app half uses the existing native extension confirm dialog (permission badge; the gate writes the real
  arguments one per line).

Local gate: all of the above green; full `:protocol:test :app:testDebugUnitTest` 615 tests, 0 failures.

Daemon note: 3 existing daemon tests fail in this workspace for environment reasons only (`bd` CLI and `/bin/zsh`
missing); `knowledge.test.ts` and `a2ui.test.ts` pass.

## Phase 2

Tasks 2.1–2.4 done.

- 2.1 Comparison, Steps, Chart, Flow, Sketch, Brief, Sources rebuild their pi-ui JSON from props (literal or bound)
  and draw with `GenBlockView`, so they look exactly like their pi-ui versions; Choice keeps the pi-ui look with a
  typed submit. Typed actions: pick a column, ask about a bar or a node, retry or skip a failed step.
- 2.2 Skeletons at each component's declared minimum height while a fence streams; no throttling.
  **Manual check:** that `RowHeightCache` and `TailFollow` hold while a long surface streams (no device here).
- 2.3 In-place updates by surface id across answers; the Live chip above the composer.
- 2.4 PlanReview, TextDiff, Confirm (type-to-confirm), Drafts.

Tests: `A2uiSurfaceLogicTest` (4). Local gate green.

## Phase 3

Tasks 3.1–3.4 done: 22 composites (see `docs/design/genui-library/IMPLEMENTED.md`), PeoplePick and slot
revalidation over `a2ui.call`, daemon handlers (`pi-remote-daemon/src/a2ui-functions.ts`, read-only through
`retrieval.ts`; a new `contacts` source calls the hosted Fastmail `search_contacts` tool).
**Owner check:** the `contacts` source assumes `search_contacts` answers a JSON list of `{name, email}`; it could not be
exercised without the Fastmail account.

Tests: daemon D11 handler test. Local gate green.

## Phase 4

Tasks 4.1–4.3 done: Canvas card, locked-down WebView in a full-height sheet, payload confirmation for the first
submit per open canvas. Tests: `A2uiCanvasTest` (3). **Manual check:** a canvas that calls `fetch()` keeps running and
the request is refused; a display-only canvas never asks.

## Phase 5

- 5.1 and 5.2 done (see the test list below).
- 5.3 deferred: 32 gallery prompts and surfaces in `protocol/src/test/resources/a2ui-golden/gallery.json` cover all
  35 custom components and fold cleanly (`A2uiGoldenGalleryTest`); screenshots at 412/840 dp need a device.
- 5.4 half done: guards green locally; Actions is now enabled and the final push starts the 6 jobs; the owner reads
  the results in the Actions tab (not observable from this session).

## Spec scenarios → tests or manual checks

| Scenario | Covered by |
|---|---|
| Surface in an answer | `A2uiSessionFoldTest` (creates and draws), `PiChatCatalogDefinitionTest`, gallery; manual: look |
| Older client | by construction: unknown fence languages render as code; no frames are sent without the store. Manual |
| Streaming surface | `A2uiSessionFoldTest` (each complete line once, held tail); skeleton heights test; manual: no shrink |
| Live progress | `A2uiSessionFoldTest` (later answer updates original row, draws nothing), `A2uiSurfaceLogicTest` (live label) |
| Live surface off screen | manual (Live chip) |
| Submitting a form | `test.mjs` (a2ui.action → custom_message, declared context only), `A2uiPoliciesTest` (outgoing args) |
| Reload | `A2uiPoliciesTest` (receipts from entries → answered), `test.mjs` (entry persisted) |
| Changing an answer | `test.mjs` (supersedes, content says replaced), `A2uiPoliciesTest` (superseded set), `PiChatCatalogDefinitionTest` (refill paths) |
| Offline | manual (Send disabled with caption; input kept) |
| Action while the agent is working | `test.mjs` (deliverAs followUp / steer while streaming) |
| Search as you type | `test.mjs` (bus round trip, no turn, no session write), `A2uiPoliciesTest` (D11 tracker) |
| Undeclared function | `test.mjs` (unclaimed → not_found), `a2ui.test.ts` (policy refuses undeclared, handler never claims) |
| Slow source | `A2uiPoliciesTest` (debounce, cancel, slow caption, dimmed results) |
| Failed source | `A2uiPoliciesTest` (error, disconnect, 60 s → Unavailable; retry reruns), `a2ui.test.ts` (no invented results) |
| Invalid input | manual (Button disabled + message); checks evaluated by the pinned library |
| Unknown component | `A2uiSessionFoldTest` (fails surface), `A2uiPoliciesTest` (repair budget, error payload), `test.mjs` (a2ui.error display:false) |
| Second repair / Repeated failure | `A2uiPoliciesTest` (two automatic, then manual only) |
| Sending from a surface / Mislabelled button | `a2ui.test.ts` (card from real args; recipient first; deny blocks) |
| Read-only tools | `a2ui.test.ts` (no confirmation for knowledge_search) |
| Injected image URL / Search thumbnail | `A2uiPoliciesTest` (exact tool-result URLs only) |
| Network attempt / First canvas result / Later results / Display-only canvas | `A2uiCanvasTest` (CSP first); manual on device |
| Scrolling past a reorder list / Accessible alternative | manual (grip-only drag, long-press placement, arrows and accessibility actions) |
| Mixed history | by construction (pi-ui path unchanged; Gen components reuse `GenBlockView`); manual |

## Task 5.3 follow-up (2026-12-19)

`A2uiGalleryScreenshotTest` (app androidTest, opt-in with `-e gallery yes`) renders all 32 golden fixtures interactively in light and dark at the window width; run on the Galaxy A35 at 412 dp and 840 dp (64 screenshots each). Review found and fixed: Tabs drew nothing (pia-occ, a2ui-compose files nested `tabs[].child` references under their own paths) and a Timer far in the future read "1596526:40" (now h:mm:ss under a day, the end date beyond). PeoplePick shows its search field only where agent functions are reachable, which the standalone preview is not; that is by design.
