## 1. SDK Host: multi-directory session listing and management

- [x] 1.1 Add repeatable `--extra-session-dir <dir>` CLI flag in `app/src/main/assets/guest/sdk-host/main.mjs` and resolve/deduplicate `extraSessionDirs` in `controller.mjs`.
- [x] 1.2 Update `app/src/main/assets/guest/sdk-host/commands/sessionlist.mjs` so `session.list` (`scope: "all"`) scans, searches, and incrementally indexes (`v: 2` per-directory buckets) both `sessionDir` and `extraSessionDirs`, keeping `scope: "current"` scoped to `sessionDir`.
- [x] 1.3 Update `app/src/main/assets/guest/sdk-host/commands/library.mjs` so `session.read`, `session.rename`, and `session.delete` accept paths confined to `[sessionDir, ...extraSessionDirs]` and pass the matching root to `SessionManager.open`.
- [x] 1.4 Rebuild `app/src/main/assets/guest/sdk-host/host.bundle.mjs` via `node tools/sdk-host/build-bundle.mjs` and add runtime test coverage in `tools/sdk-host/test.mjs` for multi-dir listing, search, rename, delete, and confinement.

## 2. Mac Studio daemon: pair `sessions` and `knowledge-sessions`

- [x] 2.1 Add `extraSessionDirsFor(config, workspace)` in `pi-remote-daemon/src/session.ts` and pass `--extra-session-dir` when launching `sdk-host` (Scratch → `sessions`, projects → `knowledge-sessions`, none when `config.sessionRoot` is set).
- [x] 2.2 Pass `trust: true` in `Session.openFile()` when `this.workspace === SCRATCH` so direct file opens honor Scratch's `.pi/settings.json` persona.
- [x] 2.3 Add integration tests in `pi-remote-daemon/test/` verifying unified `session.list` from both Scratch and project hosts, cross-folder rename/delete, and opening a Scratch session file via `POST /api/v1/sessions`.

## 3. Android app: file-based Scratch routing in the Sessions drawer

- [x] 3.1 Replace `scratchEngine: Boolean` in `StudioWorkspaceIndex.kt` with `isScratchSessionFile(file)` and `workspaceFor(cwd, scratchFile = false)`.
- [x] 3.2 Update `SessionGroups.kt` (`withStudioWorkspaces`) and `SessionsScreen.kt` (`openSummary` and search result workspace tags) to drop `scratchEngine` and route every `knowledge-sessions` row to `SCRATCH_WORKSPACE` and every `sessions` row to its workspace index entry.
- [x] 3.3 Update and expand `StudioWorkspaceIndexTest.kt` and `SessionGroupsTest.kt` to cover unified Scratch + legacy `knowledge` + project groups from both Scratch and project workspaces.

## 4. Verification and delivery

- [x] 4.1 Run `node tools/sdk-host/contract.mjs && node tools/sdk-host/test.mjs`, `pi-remote-daemon` tests, `./gradlew :protocol:test` and Android JVM unit tests (`StudioWorkspaceIndexTest`, `SessionGroupsTest`), plus all static guards (`check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`).
- [x] 4.2 Sync `origin/main`, commit code and `.beads/` updates, push `main` and `bd dolt push`, and verify GitHub Actions CI.
