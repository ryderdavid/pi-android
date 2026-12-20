## Context

The Sessions drawer (`SessionsScreen.kt` + `SessionGroups.kt`) now shows Scratch pinned first (folded unless active/unfolded), the current project unfolded below it, and remaining projects sorted by Recency or A–Z, with `14 dp` indented cards and a `1.5 dp` vertical folder guide rail.

The owner wants a **Pinned** section at the very top of the drawer for individual conversations across any project, using narrower rows with useful chips, keeping the folder guide rail on project groups and omitting any left accent bar on active pinned rows.

## Goals / Non-Goals

**Goals:**
- Put pinned conversations at the very top of the Sessions drawer (above Scratch), hidden cleanly when empty.
- Keep each pinned row noticeably narrower than full `SessionCardItem` cards while surfacing useful chips: project name, live `Replying` or `Active` state, and message count / fork hint.
- Persist pins across app restarts with deterministic order (most recently pinned first).
- Allow pinning/unpinning from any session's action sheet (`…` / long-press) and one-tap unpinning (`×`) on each pinned row.
- Keep the existing folder guide rail unchanged; do NOT draw a left accent bar on active pinned rows.

**Non-Goals:**
- No daemon-side sync or new daemon endpoints (pins are stored locally on the device).
- No drag-to-reorder for pinned rows in this change.
- No separate `Pinned` filter pill in the bottom bar (the section sits at the top when non-empty).
- Do not remove pinned sessions from their home project folder below (they remain discoverable in both places, like standard sidebar pinning).

## Decisions

### D1. Storage & key identity (`PinnedSessionsStore`)
Store pinned session keys in `SharedPreferences("pi_pinned_sessions.v1")` as a newline-delimited ordered list (most recently pinned first, capped at e.g. 24 entries to keep the top section compact).
- Key format: `summary.file.absolutePath` (matching `LazyColumn` item keys and `SessionSummary.file` uniqueness across both on-device and Mac Studio sessions).
- Keep pure ordering/resolution helpers (`togglePinnedKey`, `resolvePinnedSessions`, `encodePinnedKeys`, `decodePinnedKeys`) independent of Android `Context` so they are covered by JVM unit tests in `PinnedSessionsStoreTest.kt`.
- When a pinned session is deleted or no longer present in `uniqueRows`, it simply does not render in the Pinned section (and deleting a session via `session.deleteSession(...)` also removes its key from the store).

### D2. Narrower row chrome & chips (no left accent bar)
Render the Pinned section inside `SessionsScreen`'s grouped `LazyColumn` (above `visibleGroups`, skipped while searching or when `pinnedItems.isEmpty()`):
- Section header: matches `WorkspaceGroupHeader` geometry (`24 dp` rounded-`7 dp` pin icon tile, `"Pinned"`, count pill, rotating chevron) so its icon center aligns at `SESSION_FOLDER_RAIL_X`.
- Container: when unfolded, wrapped with `.sessionFolderRail(railColor, last = true)` and `SESSION_FOLDER_CARD_START` start indent so it shares the exact vertical rail and indent grid as Scratch and project folders below; a single rounded `14 dp` card (`surfaceContainerLow`, `0.75 dp` subtle outline) contains all pinned rows separated by `0.5 dp` inset hairline dividers (`padding(horizontal = 12.dp)`).
- Each pinned row (`~42–44 dp` height, single horizontal line, `padding(start = 12.dp, top = 7.dp, bottom = 7.dp, end = 6.dp)`):
  - Active styling: subtle accent-tinted row background (`lerp(baseSurface, accent, if (isDark) 0.11f else 0.065f)`) + `7 dp` accent dot beside the title + `Active` chip. **No left vertical accent bar.**
  - Left: optional `7 dp` active dot + single-line title (`Modifier.weight(1f)`, `maxLines = 1`, `TextOverflow.Ellipsis`, `13.5 sp`, SemiBold when active).
  - Inline chips (right of title, spaced `5 dp`, single row):
    1. **Project chip**: micro icon (`PiIcons.Lightbulb` for Scratch, `PiIcons.FolderOpen` for projects) + project label (`Scratch`, `pi-android`, etc., capped width so the title stays readable).
    2. **Status chip** (when applicable): `Replying` (`tr("回复中", "Replying")`, `palette.success` tint + dot) when `liveRunningFiles` contains that session's guest path (or active session is running), else `Active` (`tr("当前", "Active")`, `palette.accent` tint) when it is the active session.
  - Trailing control: quiet `26 dp` unpin button (`PiIcons.Close`, muted tint, separate click target so tapping it unpins without opening the session). Long-pressing the row opens the same session action sheet (`actions = summary`).

### D3. Live `Replying` status chip on Studio
When `studio != null`, run a lightweight `produceState<Set<String>>(emptySet(), studio, uniqueRows.size)` on `Dispatchers.IO` calling `runCatching { studio.api.liveSessions() }` and collecting the `sessionFile` strings of live sessions where `running == true` (plus `session.isTurnRunning()` for the currently attached session). If offline or on an older daemon without `liveSessions()`, this fails silently to `emptySet()` (no error UI, no blocking).

### D4. Respecting `currentProjectOnly` filter
When `currentProjectOnly` is toggled on, filter the Pinned section to pinned sessions belonging to `visibleGroups` (or hide Pinned if none match) so "Current" stays strictly scoped to the current project. When `All projects` is active, show all pinned sessions across every project.

### D5. Pin / Unpin entry points
- In the session action sheet (`…` button or long-press on any session card or pinned row): add **Pin to top** / **Unpin** (`tr("置顶到顶部", "Pin to top")` / `tr("取消置顶", "Unpin")`) as the first action row above Rename.
- On `SessionCardItem`: show a quiet muted/accent `PiIcons.Pin` micro-icon beside the title (next to `Bookmark` if named) when that session is pinned, so the owner can see at a glance which sessions are pinned without duplicating controls.

## Risks / Trade-offs

- [Scratch also uses a `Pinned` badge while inactive] → Rename Scratch's subtle badge or keep the Pinned section header clearly titled `"Pinned · N"` (`置顶会话`) so there is no confusion between pinned sessions and the fixed Scratch folder (or drop the redundant `Pinned` pill on Scratch once Scratch is obviously always below Pinned — keep it subtle or check in review).
- [Live status snapshot is fetched on drawer open, not streamed] → Acceptable and zero-overhead; it refreshes whenever the drawer opens or `uniqueRows` updates, and the active session always reflects `session.isTurnRunning()` live.
- [Too many pinned sessions pushing folders off-screen] → Section is collapsible with one tap on its header and capped at 24 pins.
