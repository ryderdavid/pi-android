## Context

The Sessions drawer (`SessionsScreen.kt` + `SessionGroups.kt`) groups conversations by workspace folder. Today:
- `buildSessionGroups()` sorts groups by `current` descending, then repo-root siblings of `current`, then `lastActivityAt` descending. Scratch is not distinguished from ordinary projects and disappears if it has no sessions.
- `WorkspaceGroupHeader` renders `[24dp folder tile] [label] [Current/Unavailable pill] [count] [chevron]` with no per-project `+` action.
- `SessionCardItem` renders flush with `PiSettingsMetrics.pageHorizontal`, with only threaded fork depth adding `SESSIONS_TREE_UNIT` (`16 dp`) left padding.
- `StudioSessionSteps.kt` already provides `PiSessionViewModel.openFreshStudioSession(workspaceId)` to start a new conversation in any Mac Studio workspace in a fresh daemon process without interrupting an active turn elsewhere.
- `A2uiCanvas.kt`'s `lockedDownWebView()` leaves `WebView.layoutParams` unset, so Compose's `AndroidView` wraps it in `WRAP_CONTENT` and collapses `height: 100vh` + `flex: 1` scrolling canvases.

## Goals / Non-Goals

**Goals:**
- Pin **Scratch** unconditionally at the top of the Studio Sessions drawer; keep it folded by default unless it is the current project or explicitly unfolded by the user.
- Keep the **current project** (and its same-repo worktrees) immediately below Scratch, unfolded.
- Allow sorting all **other projects** below those by **Recency** (default) or **Alphabetical (A–Z)**.
- Add a quiet, plain `+` icon button on every available project folder header to start a new session directly in that project.
- Indent session cards inside expanded folders with a subtle vertical guide rail for clear visual hierarchy.
- Fix `A2uiCanvas.kt` WebView `layoutParams` so `100vh` interactive canvases render at full sheet height.

**Non-Goals:**
- No daemon protocol or `pi-remote-daemon` changes.
- No folder-level overflow (`…`) menu or folder deletion/hiding actions (Scratch explicitly cannot be removed).
- No changes to the bottom `SessionsDock` search bar or the bottom-right `PiNewSessionOrb` (it continues to start a new session in the currently attached project).
- No changes to flat search result layout (when searching, rows are flat with workspace tags and need no folder indentation).

## Decisions

### D1. Scratch pinning & legacy `knowledge-sessions` consolidation
`StudioWorkspaceIndex` will expose `scratchCwd: String?` (the canonical path of the `SCRATCH_WORKSPACE` entry, if present) and `workspaceId` lookup. In `withStudioWorkspaces()`:
- Mark any group backed by `SCRATCH_WORKSPACE` (or `isScratchSessionFile` rows) with `scratch = true`, `workspaceId = SCRATCH_WORKSPACE`, and label `"Scratch"` (`tr("Scratch 草稿区", "Scratch")` or `"Scratch"` matching `StudioMode.kt`).
- When not searching and not filtering to `namedOnly`, if no Scratch group exists in the rows yet (e.g. 0 Scratch sessions) and `index.scratchCwd != null`, synthesize an empty pinned Scratch group (`scratch = true`, `available = true`, `current = currentWorkspace == SCRATCH_WORKSPACE`).
- Legacy `knowledge-sessions` rows whose recorded cwd predates the configured Scratch folder are folded into the single pinned Scratch group when `index != null`, avoiding duplicate Scratch/knowledge headers.
- Scratch is never removable and always sorts first (rank 0). When `currentProjectOnly` is toggled on, show only the current project (and its worktrees) as today—unless Scratch itself is the current project, in which case Scratch is shown.

### D2. Deterministic three-tier ordering + `ProjectGroupSort`
Add `enum class ProjectGroupSort { Recent, Alphabetical }` (default `Recent`), persisted in `SessionGroupCollapse` (process-wide, matching fold state) so it survives closing and reopening the drawer.
Group ordering in `SessionGroups.kt`:
1. **Tier 0**: `group.scratch` (always first when present).
2. **Tier 1**: Non-Scratch `group.current`, followed by non-Scratch worktrees sharing a repo root with `current`.
3. **Tier 2**: All remaining projects, ordered by:
   - `ProjectGroupSort.Recent`: `maxOf { it.lastActivityAt }` descending (tie-break by label ascending).
   - `ProjectGroupSort.Alphabetical`: `label.lowercase()` ascending (tie-break by `cwd`).

### D3. Fold defaults for Scratch vs. Current vs. Others
Keep fold state in `SessionGroupCollapse` with two explicit signals:
- `collapsed: Set<String>`: non-Scratch groups the user has folded.
- `scratchExpanded: Boolean = false`: whether the user explicitly unfolded Scratch while another project is active.
Effective fold rule:
- If `group.scratch`: folded unless `group.current || scratchExpanded`. Switching from Scratch to another project automatically lets Scratch return to folded (`scratchExpanded` stays `false` unless explicitly toggled while inactive).
- If `group.current`: starts unfolded when becoming current (remove `group.cwd` from `collapsed` when `currentCwds` changes, while still allowing manual toggle if desired—or always keep `current` unfolded on drawer open).
- Other groups: follow `group.cwd in collapsed`.

### D4. Per-project plain `+` action routing
On `WorkspaceGroupHeader`, render a quiet `28 dp` icon button (`PiIcons.Add`, `PiIconSize.Inline`, muted tint, rounded `8 dp` press surface, separate click target from the header's fold toggle so tapping `+` never folds/unfolds the group) whenever:
- Studio mode: `group.available && group.workspaceId != null` (or `group.current`).
- On-device mode (`studio == null`): `group.current` (since on-device sessions run in the active local workspace).

Behavior on tap:
- If `studio != null`:
  - If `group.workspaceId == studio.workspace` and the current turn is idle (`!session.isTurnRunning()`): call `session.newSession()`, hide keyboard, and `onOpenChat()` (fast in-place path).
  - Otherwise: call `session.openFreshStudioSession(targetWorkspaceId)`, hide keyboard, and `onOpenChat()` (starts a fresh session in that workspace without disturbing any running turn in the previous workspace).
- If `studio == null` and `group.current`: call `session.newSession()`, hide keyboard, and `onOpenChat()`.

### D5. Indented session cards with folder guide rail
In `SessionsScreen.kt`'s grouped `LazyColumn` branch (not flat search results):
- Add a `folderNested: Boolean` + `folderCurrent: Boolean` parameter to `SessionCardItem` (or wrap grouped `SessionCardItem` and empty-project placeholder with `FOLDER_INDENT = 14.dp` start padding).
- Draw a continuous `1.5.dp` vertical rail inside the start gutter aligned to the folder icon center (`PiSettingsMetrics.pageHorizontal + 16.dp`, matching `4.dp` header inner pad + `12.dp` half of the `24.dp` folder tile), tinted with `accent.copy(alpha = 0.34f)` for the current project and `palette.borderMuted.copy(alpha = 0.55f)` for other groups.
- Keep threaded fork connectors (`SESSIONS_TREE_UNIT * levels`) layered inside the folder indent so forks remain clearly nested beneath their parent card without overlapping the folder rail.

### D6. `A2uiCanvas` WebView `MATCH_PARENT` fix
In `A2uiCanvas.kt`'s `lockedDownWebView()`, assign:
```kotlin
layoutParams = ViewGroup.LayoutParams(
    ViewGroup.LayoutParams.MATCH_PARENT,
    ViewGroup.LayoutParams.MATCH_PARENT,
)
```
This matches `WorkspaceViewer.kt:2465` and ensures `AndroidView(Modifier.fillMaxSize())` passes `EXACTLY` measurements into Chromium so `100vh` / `flex: 1` layouts fill the sheet instead of collapsing to `0 px`.

## Risks / Trade-offs

- [Indented cards + deep fork trees on narrow cover screens] → Keep `FOLDER_INDENT` modest (`14 dp`) and keep the existing `.coerceAtMost(3)` cap on threaded fork depth so card titles still have generous width on folded cover screens.
- [Tapping `+` on a folder while `studioIndex` is still loading] → While `studioIndex == null`, only the currently attached group has a known `workspaceId`; other groups either disable/omit `+` until `studioIndex` resolves (typically <100 ms) so taps never fail silently.
- [Legacy `knowledge-sessions` consolidation changes `SessionGroupsTest`] → Update `SessionGroupsTest.kt` to assert the single pinned Scratch group containing both current Scratch and legacy `knowledge` rows, and verify tapping any legacy row still routes to `SCRATCH_WORKSPACE` via `isScratchSessionFile`.
- [No `…` overflow button on folder headers] → Intentionally omitted per design discussion; the plain `+` sits cleanly beside `[count] [chevron]`.
