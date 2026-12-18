# Tasks

## 1. Confirm assumptions

- [ ] 1.1 Against the running Studio daemon, confirm remote `session.list` with `scope: all` returns rows from several projects with correct `cwd`, including `knowledge-sessions`. Record the result in this change's design notes.
- [ ] 1.2 Confirm `switchStudioAwait` + `awaitAttached` + `switchSession(path)` opens an existing session file in a freshly attached workspace engine. Record any daemon gap; stop and report if a daemon change is required.

## 2. List all projects

- [ ] 2.1 Remove the forced `currentFolderOnly` for Studio in `SessionLibraryRepository.library()` (delete the parameter if unused). Update `StudioSessionsTest`; verify Studio sends the query's scope.
- [ ] 2.2 Fetch and cache the Studio workspace list per drawer open; map row `cwd` to workspace id per D2. Unit-test exact match, trailing slash, `knowledge-sessions`, and unmatched folders.
- [ ] 2.3 Label groups with workspace names, mark unavailable groups, order Current first then by recent activity, and count across groups. Verify with a fixture of three projects plus one unavailable folder.

## 3. Open in the right workspace

- [ ] 3.1 Route session opening per D3: in-place for the same workspace, switch-then-open for another workspace, refuse while a turn runs. Test the routing decision as a pure function.
- [ ] 3.2 Handle cancellation (second tap), switch failure and open failure without clearing the list or leaving a dead session. Cover with tests or a recorded manual run.
- [ ] 3.3 Tapping a session in an unavailable group shows an explanation and starts no switch.

## 4. Collapse state and filters

- [ ] 4.1 Hoist collapse state to process lifetime keyed by `cwd`; verify it survives drawer close/reopen and Sessions↔Tree.
- [ ] 4.2 Verify the Current/All pill, search and Named filter work across groups.

## 5. Verify and report

- [ ] 5.1 Verify local (non-Studio) mode lists and opens sessions exactly as before.
- [ ] 5.2 On the Fold8 against the Mac: sessions in two projects stay listed after switching; open a session from the other project; collapse persists. Capture screenshots.
- [ ] 5.3 Run `python3 tools/check-nested-comments.py && bash tools/check-android-apis.sh && node tools/check-i18n.mjs && node tools/check-startup-perf.mjs`, `./gradlew :app:testDebugUnitTest :protocol:test`, and `openspec validate list-all-studio-projects-in-sessions --strict`. Report results and CI status honestly.
