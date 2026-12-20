## 1. Icons & persistent store
- [x] 1.1 Add `Pin` (`Lucide.Pin`) and `PinOff` (`Lucide.PinOff`) to `PiIcons.kt`
- [x] 1.2 Create `PinnedSessionsStore.kt` with pure ordering/encode/decode/resolve helpers and `SharedPreferences`-backed persistence + observable state, plus `pinnedCollapsed` flag in `SessionGroupCollapse`
- [x] 1.3 Add `PinnedSessionsStoreTest.kt` covering pin/unpin ordering, deduplication, cap, encode/decode round-trip, deletion cleanup, and resolution against listed summaries

## 2. Drawer Pinned section & actions
- [x] 2.1 Fetch running Mac Studio session files in `SessionsScreen.kt` (`liveSessions()` on `Dispatchers.IO`, silent fallback) for the `Replying` chip
- [x] 2.2 Render the collapsible compact 1-line `Pinned · N` section above Scratch in `SessionsScreen.kt` with single-row grouped items, hairline dividers, inline project/status chips, no left accent bar, and a separate trailing unpin button
- [x] 2.3 Add `Pin to top` / `Unpin` to the session action sheet (`…` / long-press), remove pin on session delete, and show a subtle pin micro-icon on pinned `SessionCardItem`s
- [x] 2.4 Scope Pinned rows to `visibleGroups` when `Current` project filter is active, and hide Pinned during flat search

## 3. Verification
- [x] 3.1 Run `./gradlew :app:testDebugUnitTest :protocol:test`
- [x] 3.2 Run static safety guards (`check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`)
- [x] 3.3 Commit, push `main`, sync Beads (`bd dolt push`), and install signed target-36 release APK on Fold8
