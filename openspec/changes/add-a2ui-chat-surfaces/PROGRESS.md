# Progress: add-a2ui-chat-surfaces

Branch `feat/a2ui-chat-surfaces` (from `origin/feature/pi-studio`).

## CI status (applies to every phase below)

GitHub Actions has never run on the fork `ryderdavid/pi-android`: `GET /repos/ryderdavid/pi-android/actions/workflows`
returns no workflows and no run was created by any push to this branch. Actions on a fork stay off until the owner
enables them (repository Settings, Actions tab). Nothing here could enable them, so no CI run URL exists.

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
