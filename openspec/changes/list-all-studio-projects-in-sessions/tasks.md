# Tasks

## 1. Confirm assumptions

- [x] 1.1 Against the running Studio daemon, confirm remote `session.list` with `scope: all` returns rows from several projects with correct `cwd`, including `knowledge-sessions`. Record the result in this change's design notes.
- [ ] 1.2 Confirm `switchStudioAwait` + `awaitAttached` + `switchSession(path)` opens an existing session file in a freshly attached workspace engine. Record any daemon gap; stop and report if a daemon change is required.

## 2. List all projects

- [x] 2.1 Remove the forced `currentFolderOnly` for Studio in `SessionLibraryRepository.library()` (delete the parameter if unused). Update `StudioSessionsTest`; verify Studio sends the query's scope.
- [x] 2.2 Fetch and cache the Studio workspace list per drawer open; map row `cwd` to workspace id per D2. Unit-test exact match, trailing slash, `knowledge-sessions`, and unmatched folders.
- [ ] 2.3 Label groups with workspace names, mark unavailable groups, order Current first then by recent activity, and count across groups. Verify with a fixture of three projects plus one unavailable folder.

## 3. Daemon: live sessions (D6, D7)

- [x] 3.1 Track `sessionFile` and `running` per session from relayed frames, including a turn already running when a client attaches. Unit-test with recorded frame sequences.
- [x] 3.2 Add authenticated `GET /api/v1/sessions` returning live sessions, relaying the previous daemon's list when it supports the route. Test auth, content and the relay.
- [x] 3.3 Accept `sessionFile` on `POST /api/v1/sessions` with path, folder-kind and cwd checks; return the live session already holding the file. Test refusal of outside paths, wrong workspace, and dedupe.
- [x] 3.4 Release and roll out the daemon alongside the running one without ending live sessions; record ports and release in `docs/pi-studio.md`.

## 4. App: open in the right workspace (D3)

- [x] 4.1 Route opening per D3 (reattach live, idle in-place fast path, fresh process) as a pure, tested function over the live listing; remove the build 47 guard and parked-connection `switchSession`.
- [x] 4.2 Handle a second tap, an older daemon without the listing (fall back to a fresh process, never `switchSession` on a busy one), start failure and attach failure without clearing the list. Cover with tests.
- [ ] 4.3 On the Fold8: switch away mid-reply, confirm no notice and the reply finishes; switch back and see it; open a second conversation in a project whose process is replying.
- [x] 4.4 Tapping a session in an unavailable group shows an explanation and starts no switch.

## 5. Collapse state and filters

- [ ] 5.1 Hoist collapse state to process lifetime keyed by `cwd`; verify it survives drawer close/reopen and Sessions↔Tree.
- [ ] 5.2 Verify the Current/All pill, search and Named filter work across groups.

## 6. Verify and report

- [ ] 6.1 Verify local (non-Studio) mode lists and opens sessions exactly as before.
- [ ] 6.2 On the Fold8 against the Mac: sessions in two projects stay listed after switching; open a session from the other project; collapse persists. Capture screenshots.
- [x] 6.3 Run `python3 tools/check-nested-comments.py && bash tools/check-android-apis.sh && node tools/check-i18n.mjs && node tools/check-startup-perf.mjs`, `./gradlew :app:testDebugUnitTest :protocol:test`, and `openspec validate list-all-studio-projects-in-sessions --strict`. Report results and CI status honestly.
