## 1. Data model & grouping logic
- [x] 1.1 Expose `scratchCwd` and workspace metadata from `StudioWorkspaceIndex.kt`
- [x] 1.2 Add `scratch`, `workspaceId`, `ProjectGroupSort` (`Recent` / `Alphabetical`), pinned Scratch ordering, default Scratch fold state, and current-below-Scratch ordering in `SessionGroups.kt`
- [x] 1.3 Update and expand `SessionGroupsTest.kt` to cover pinned Scratch (active/inactive/empty/legacy), current-below-Scratch, Recency vs. A–Z sorting, and collapse defaults

## 2. Sessions drawer UI & per-project new session
- [x] 2.1 Add plain `28 dp` `+` icon button to `WorkspaceGroupHeader` in `SessionsScreen.kt` (available folders only, independent click target from fold toggle)
- [x] 2.2 Wire per-project `+` tap to `session.newSession()` (same idle workspace) or `session.openFreshStudioSession(workspaceId)` (other or busy Studio workspace) and close drawer into Chat
- [x] 2.3 Add `Projects: Recent` / `Projects: A–Z` toggle pill to the bottom filter strip in `SessionsScreen.kt` (bilingual `tr(...)`)
- [x] 2.4 Indent grouped `SessionCardItem` and empty-project placeholder with `14 dp` start inset and a subtle vertical guide rail aligned under the folder icon center

## 3. A2UI Canvas viewport fix
- [x] 3.1 Set `ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)` on `lockedDownWebView()` in `A2uiCanvas.kt`

## 4. Verification
- [x] 4.1 Run `./gradlew :app:testDebugUnitTest :protocol:test`
- [x] 4.2 Run static safety guards (`check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`)
- [x] 4.3 Built target-36 debug APK (installed on A35) and signed target-36 release APK for Fold8 deploy per owner request
