## 1. Icons & ArchivedSessionsStore
- [x] 1.1 Check `PiIcons.kt` and add `Archive` (`Lucide.Archive`) and `ArchiveRestore` (`Lucide.ArchiveRestore`) if missing
- [x] 1.2 Create `ArchivedSessionsStore.kt` mirroring `PinnedSessionsStore.kt`: SharedPreferences (`pi_archived_sessions.v1`) for `archivedProjectCwds`, `archivedSessionKeys`, `autoArchiveDays`, and `autoArchiveKeepNamed`, plus pure encode/decode and `ArchiveReason` classification helpers
- [x] 1.3 Add `partitionArchivedGroups` helper in `SessionGroups.kt` honoring current, running, pinned, and named exemptions and rolling up fully archived non-current/non-Scratch groups
- [x] 1.4 Add `ArchivedSessionsStoreTest.kt` covering encode/decode round-trips, manual project/session archive, auto-archive cutoffs, all safety exemptions, Scratch/current guardrails, and empty-group roll-up

## 2. Sessions drawer archive UX & search
- [x] 2.1 Add long-press `PiSheet` on project folder headers in `SessionsScreen.kt` with `Archive project` / `Unarchive project` (with Scratch/current guardrails and sibling worktree support when present) and Undo snackbar
- [x] 2.2 Add `Archive` / `Unarchive` to the individual session action sheet in `SessionsScreen.kt` (with Undo snackbar), and clean up archived keys when deleting a session
- [x] 2.3 Hide archived groups/sessions from the default drawer list, render the compact bottom `Archived · …` row when count > 0, and add the grouped **Archived** browser `PiSheet` with reason pills, tap-to-open, Unarchive, and Delete
- [x] 2.4 Keep search querying active + archived sessions, render a muted `Archived` pill on archived search hits, and offer Unarchive / Keep pinned in search-hit long-press sheets

## 3. Auto-archive settings UI
- [ ] 3.1 Add a **Session archive** `PiCardGroup` under the **Session** section in `ChatMessagesScreen.kt` (auto-archive picker `Off / 7d / 14d / 30d / 90d`, `Keep named sessions visible` switch, and `Manage archived (N)` row opening the Archived sheet)
- [ ] 3.2 Add settings search keywords (`archive`, `auto-archive`, `old sessions`, `归档`, `自动归档`) in `SettingsHome.kt` and verify bilingual `tr()` alignment

## 4. Pin / Unpin from the chat detail menu
- [ ] 4.1 Add `PiSessionViewModel.activeSessionPinKey()` reusing `sessionLibrary.hostFileOf(sessionFile)` with fallback to `sessionList.value.rows.firstOrNull { it.isCurrent }`, plus unit test coverage
- [ ] 4.2 Add `ChatAction.TogglePinSession` in `PiSlashCommands.kt` and wire `Pin to top` / `Unpin` into the **Session & Policy** card of `ChatCommandCenterSheet` (`ChatTopBar.kt`) and `ChatScreen.kt` (also show live pinned state from `PinnedSessionsStore.keys`)

## 5. Recent chats view & slim 2-line rows
- [ ] 5.1 Persist `drawerViewMode` (`Recent` | `ByProject`) in `ArchivedSessionsStore` (same prefs file) and add a pure helper to flatten/sort active sessions by `lastActivityAt` with unit tests
- [ ] 5.2 Add the **Recent / By project** toggle pill in `SessionsScreen.kt` and render the flat recency-sorted list with project chips (Scratch lightbulb/tint), hiding `Projects: Recent/A–Z` while flat
- [ ] 5.3 Refactor session rows to the slim 2-line hairline-divided grouped card layout (~56dp, no left accent bar on rows) across **Recent**, **By project**, **Pinned**, **Search**, and **Archived**

## 5A. Single-line clipping (pia-64f.7)
- [ ] 5A.1 Reproduce the screenshot in the header and composer; isolate and fix vertical clipping in affected controls including chips and slim rows without changing transcript metrics.
- [ ] 5A.2 Add visual regression coverage and compare A35 target-36 captures at normal and enlarged scale with default and alternate fonts. Check Égjpqy 中文, ellipsis, caret and transition from one line to wrapped input.

## 5B. Plex apostrophe spacing (pia-64f.8)
- [x] 5B.1 Replace SC resources with standard IBM Plex Sans, update labels, license and tooling, and verify all four weights and contraction metrics.
- [x] 5B.2 Verify split and completed contractions in Compose on the A35 with all four weights, checking rendered apostrophe advance and unchanged Unicode text including straight quotes and Chinese.
- [ ] 5B.3 During final drawer verification, visually check mixed Chinese punctuation, code and copying in an actual chat.

## 6. Verification
- [ ] 6.1 Run `./gradlew :app:testDebugUnitTest :protocol:test`
- [ ] 6.2 Run static guards: `python3 tools/check-nested-comments.py && bash tools/check-android-apis.sh && node tools/check-i18n.mjs && node tools/check-startup-perf.mjs`
- [ ] 6.3 Verify on Galaxy A35 test phone (target-36 debug build): project archive + Undo, single-session archive, auto-archive 7d/Off toggle + exemptions, search hit badge, Recent flat view + slim 2-line rows, and pinning from chat detail menu
- [ ] 6.4 Update OpenSpec/Beads, commit, push `main`, and run `bd dolt push`
