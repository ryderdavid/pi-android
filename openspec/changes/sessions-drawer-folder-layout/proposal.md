## Why

Now that the "For you" feed is gone, the Sessions drawer is dedicated to projects and conversations, but its folder layout still leaves friction for daily switching across Mac Studio projects:

- Starting a new session in a *different* project requires switching workspaces first (the bottom `+` orb always targets the current project).
- **Scratch** floats up and down by recency instead of staying in a predictable home at the top, and when it is active vs. inactive it competes visually with the current coding project.
- Projects below the current one can only be ordered by recency; with many repositories, scanning for an older repo is faster alphabetically.
- Session cards sit flush with folder headers, making folder boundaries harder to scan when multiple groups are expanded.
- While mocking this layout in an A2UI Canvas, we also found that `lockedDownWebView` in `A2uiCanvas.kt` omits `MATCH_PARENT` `layoutParams`, causing full-viewport `100vh` flex canvases to collapse scrollable middle panes to `0 px`.

## What Changes

- **Per-project plain `+` button**: Add a quiet `28 dp` plain `+` icon button (`PiIcons.Add`, not `PiNewSessionOrb`) on each available project folder header in the Sessions drawer, placed beside the count pill and chevron. Tapping it starts a new session directly in that project and navigates to Chat without interrupting turns running in other projects.
- **Pinned Scratch folder at the top**: When connected to Mac Studio, **Scratch** is always the first folder in the Sessions drawer (even when it has 0 sessions) and cannot be removed or hidden. By default it stays **folded**, unfolding automatically when Scratch is the current session's project or when the owner taps to unfold it.
- **Current project directly below Scratch, unfolded**: When the active session belongs to a non-Scratch project, that project (and any worktrees sharing its repo root) sits immediately below Scratch and starts unfolded. When Scratch itself is the current project, it occupies slot 1 unfolded and remaining projects follow directly beneath it.
- **Project group sorting (Recency / Alphabetical)**: Add a project-sort toggle pill in the drawer's bottom filter strip (`Recent` ↔ `A–Z`) that sorts all projects below Scratch + Current without disturbing the top pinned/current slots.
- **Indented session cards inside folders**: Indent session cards under expanded project folder headers (`14 dp` start inset) with a subtle vertical guide rail aligned to the folder icon center, keeping card right edges flush with the header and preserving threaded fork connectors inside the indent.
- **Canvas viewport fix**: Set `ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)` on `lockedDownWebView` in `A2uiCanvas.kt` so full-viewport (`100vh`) Canvas artifacts fill the sheet cleanly.

## Capabilities

### Modified Capabilities
- `studio-session-library`: Pinned top Scratch folder (folded unless active or manually unfolded), current project unfolded directly below Scratch, plain per-folder `+` new-session action, Recency vs. A–Z sorting for remaining projects, and visually indented session cards under folder headers.
- `generative-ui`: Canvas WebViews fill their native sheet container (`MATCH_PARENT`) so `100vh` / flex layouts do not collapse to intrinsic `WRAP_CONTENT` height.

## Impact

- **App**:
  - `app/src/main/kotlin/app/pi/studio/StudioWorkspaceIndex.kt`: expose `scratchCwd` / `workspaceFor` helper metadata so `SessionGroups` can identify and pin Scratch even when empty.
  - `app/src/main/kotlin/app/pi/ui/screens/SessionGroups.kt`: add `scratch` and `workspaceId` fields on `SessionGroup`, `ProjectGroupSort` (`Recent`, `Alphabetical`), pinned Scratch ordering, default-folded Scratch / default-unfolded Current logic, and sort state persistence.
  - `app/src/main/kotlin/app/pi/ui/screens/SessionsScreen.kt`: add plain `+` button to `WorkspaceGroupHeader`, wire per-project new session via `openFreshStudioSession` (or in-place `newSession()` when already on that idle workspace), add the `Projects: Recent` / `Projects: A–Z` filter pill, and indent `SessionCardItem` with a folder guide rail inside grouped view.
  - `app/src/main/kotlin/app/pi/ui/a2ui/A2uiCanvas.kt`: set `MATCH_PARENT` `layoutParams` in `lockedDownWebView`.
- **Tests**:
  - `app/src/test/kotlin/app/pi/ui/screens/SessionGroupsTest.kt`: cover pinned Scratch (active, inactive, empty), current-below-Scratch ordering, Recency vs. Alphabetical sorting of remaining projects, and default collapse rules.
  - `app/src/test/kotlin/app/pi/ui/a2ui/A2uiCanvasTest.kt`: cover Canvas layout/regression checks where unit-testable.
- **Daemon**: No changes required; `openFreshStudioSession(workspaceId)` already exists in `StudioSessionSteps.kt` and uses existing daemon endpoints.
