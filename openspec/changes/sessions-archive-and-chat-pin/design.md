## Context

- `PinnedSessionsStore` (`app/src/main/kotlin/app/pi/ui/screens/PinnedSessionsStore.kt`) already establishes the repo's pattern for local, restart-safe drawer metadata: a `SharedPreferences`-backed singleton with Compose `mutableStateOf` properties and pure, JVM-testable helper functions.
- `SessionsScreen.kt` renders:
  1. Optional collapsible **Pinned** section above Scratch (when not searching).
  2. Collapsible project groups ordered by `SessionGroups.kt` (Scratch → current project & worktrees → other projects).
  3. Bottom thumb-reach filter pills + `SessionsDock` search bar.
  4. Long-press `PiSheet` action menu on session cards (currently Pin/Unpin, Rename, Fork, Delete).
- `ChatCommandCenterSheet` (`ChatTopBar.kt`) hosts chat-level session actions under **Session & Policy** (Rename, Fork, Clone, Move to project, Compact, Queue & Auto-Policy, Export).
- `ChatMessagesScreen.kt` (`Settings → Chat & Appearance → Messages`) already owns the app's **Session** preferences (`treeFilterMode`, `app.sessions.resumeLast`).
- **Key identity detail:** `PinnedSessionsStore` keys entries by `summary.file.absolutePath`. Inside `ChatScreen`, the open session is identified by `state.meta.sessionFile` (a guest path on local engines or Mac path on Studio), not a `java.io.File`. `SessionLibrary.hostFileOf(guestPath)` maps guest paths back to the same `File` instances used in `SessionSummary.file`.

## Goals / Non-Goals

**Goals:**
- Keep the default drawer calm by hiding archived projects and archived sessions behind one quiet **Archived** row at the bottom.
- Keep every session 100% retrievable, reopenable, and searchable without modifying Pi JSONL files or `settings.json`.
- Support both manual archiving (whole project or single session) and reversible age-based auto-archiving with sensible safety exemptions.
- Let the owner pin/unpin the currently open chat directly from `ChatCommandCenterSheet`.
- Keep all policy logic pure and JVM-unit-tested, following `AGENTS.md` conventions (Compose `collectAsStateWithLifecycle`, no `BoxWithConstraints`/`SubcomposeLayout` inside `LazyColumn`, `tr("中文", "English")` bilingual strings).

**Non-Goals:**
- Cross-device sync of archived state via the Mac Studio daemon (explicitly deferred; local phone `SharedPreferences` first).
- Deleting, compressing, or moving `.jsonl` session files on disk.
- Adding a permanent icon button to project folder headers (long-press sheet keeps headers clean beside `+`).
- Changing `sdk-host` or `session.list` query semantics.

## Decisions

### D1. Local `SharedPreferences` store mirroring `PinnedSessionsStore`
Create `ArchivedSessionsStore` (`pi_archived_sessions.v1`) storing:
- `archived_project_cwds`: newline-delimited canonical folder paths (`WorkspaceChoice.canonicalSessionCwd`).
- `archived_session_keys`: newline-delimited session file keys (`summary.file.absolutePath`).
- `auto_archive_days`: int (`0` = Off, or `7`, `14`, `30`, `90`). Default: `0` (Off) until the owner opts in.
- `auto_archive_keep_named`: boolean. Default: `true`.

*Why:* Preserves 100% official Pi desktop compatibility, requires zero `sdk-host` or daemon changes, works identically for local and Studio sessions, and keeps startup cost zero (loaded lazily when `SessionsScreen`, `ChatTopBar`, or `ChatMessagesScreen` opens).

### D2. Pure classification order & safety exemptions
Define a pure enum `ArchiveReason { ProjectArchived, ManualSession, AutoAged(days: Int) }` and helper `classifySessionArchive(...): ArchiveReason?`:
1. If the session is **current** (`isCurrent` or matches `activeFile`) → `null` (never hide the open chat).
2. If the session is **live/running** in Studio (`guestPath in liveRunningFiles`) → `null` (never hide an actively replying session).
3. If the session is **pinned** → `null` (explicit pin beats archive; user unpins first if they want it hidden).
4. If `canonicalCwd in archivedProjectCwds` → `ArchiveReason.ProjectArchived`.
5. If `file.absolutePath in archivedSessionKeys` → `ArchiveReason.ManualSession`.
6. If `autoArchiveDays > 0`:
   - If `autoArchiveKeepNamed && !summary.name.isNullOrBlank()` → `null`.
   - If `nowMs - summary.lastActivityAt > autoArchiveDays * DAY_MS` → `ArchiveReason.AutoAged(autoArchiveDays)`.
7. Otherwise → `null`.

Group roll-up rule:
- A project group is considered **archived** if `canonicalCwd in archivedProjectCwds` (unless it is **Scratch** or **current**), **OR** if it is non-current, non-Scratch, has at least one session, and **all** of its sessions are classified as archived.
- When **Scratch** has old sessions, only those individual sessions move into Archived—the Scratch folder itself can never be manually archived as a project.
- Worktrees: archiving a parent repo or worktree archives that exact `canonicalCwd`; when a worktree shares the repo root of the parent being archived, offer a sheet toggle or clear secondary action **Archive repo & worktrees** only when sibling worktrees exist (keeping the common single-folder case one tap).

*Reopening an archived session:* Opening a session from search or the Archived sheet works normally without deleting the project archive rule. Because rule (1) exempts the current session, the open chat stays visible under its project (or in Pinned) while active, and slips quietly back into Archived once you switch away unless you tap **Unarchive**.

### D3. Drawer layout: quiet bottom row + dedicated Archived sheet
- Do **not** add another chip to the bottom filter pill strip (keeps thumb-reach pills focused on scope/sort/Named).
- Render one compact row below the active project folders (key `"archived-footer"`):
  - Leading `PiIcons.Archive` icon in muted tone.
  - Label: `Archived · N` (e.g. `Archived · 2 projects, 18 sessions` when projects are archived, or `Archived · 18` when only individual sessions are archived).
  - Hidden completely when total archived count is `0`.
- Tapping it opens an **Archived** `PiSheet` (reusing existing card/row styling and `SessionGroup` grouping):
  - Grouped by project folder; project-archived headers show a `Project archived` pill + **Unarchive** button.
  - Session rows show title, relative age, message count, and a reason pill (`Archived` or `Auto > 30d`), with tap to open and trailing/long-press actions (**Unarchive**, **Delete**).
  - When a session is inside an archived project, unarchiving that individual session shows a hint or offers **Unarchive project** (since project archive takes precedence).

### D4. Search always includes archived sessions
- Do not filter `session.list` requests by archive state—`SessionsScreen` already receives the full matching list from `sdk-host` / Studio.
- In flat search mode, render matching archived rows normally with a muted `Archived` pill (or `Auto > 30d` tooltip/subtitle) next to the existing metadata.
- Long-pressing an archived search hit shows **Unarchive** (when manually archived or project-archived) or **Keep pinned** (pinning exempts it from auto-archive).

### D5. Settings placement in `ChatMessagesScreen`
Add a compact **Session archive** `PiCardGroup` under the **Session** section in `ChatMessagesScreen.kt` (right below `app.sessions.resumeLast`):
- **Auto-archive old sessions** row opening a single-select `PiSheet` (`Off`, `7 days`, `14 days`, `30 days`, `90 days`).
- **Keep named sessions visible** switch (enabled/relevant when `autoArchiveDays > 0`, default `true`).
- **Manage archived** row displaying live count and opening the shared Archived sheet.
Also register search keywords in `SettingsHome.kt` (`archive`, `auto-archive`, `old sessions`, `归档`, `自动归档`) so settings search finds it.

### D6. Pinning from `ChatCommandCenterSheet` (`ChatTopBar.kt`)
- Add `ChatAction.TogglePinSession` in `PiSlashCommands.kt` (client action, not a slash command).
- Add a helper `PiSessionViewModel.activeSessionPinKey(): String?`:
  1. Look at `state.value.meta.sessionFile`.
  2. If non-blank, try `sessionLibrary.hostFileOf(sessionFile)?.absolutePath`.
  3. Otherwise fall back to `sessionList.value.rows.firstOrNull { it.isCurrent }?.file?.absolutePath`.
- In `ChatCommandCenterSheet` (**Session & Policy** card, right under **Rename session**):
  - Observe `PinnedSessionsStore.keys` (ensuring loaded via `LaunchedEffect(context)`).
  - Render **Pin to top** / **Unpin** with `PiIcons.Pin` / `PiIcons.PinOff`, subtitle matching the drawer sheet, disabled/hidden only when `activeSessionPinKey() == null` (e.g., an unsaved brand-new empty session before first write).
  - Tapping toggles `PinnedSessionsStore.toggle(context, key)` with `PiTactile.tick` and updates the row state immediately without closing the sheet (or closes cleanly with subtle toast/label flip—keep it open? Actually flipping the label in-place or showing a brief snackbar after dismiss; match the rest of `ChatCommandCenterSheet` rows which execute and dismiss via `onAction`).

### D7. Migration & edge cases
- **Session deleted:** Call both `PinnedSessionsStore.unpin(context, path)` and `ArchivedSessionsStore.unarchiveSession(context, path)`.
- **Archived project later becomes unavailable on Studio:** Still listed inside the Archived sheet with the existing `Unavailable` badge, and still unarchivable.
- **Session counts in the drawer footer:** When not searching, the right-aligned tabular count reflects **visible active** sessions (matching what the user sees above the fold), while the bottom Archived row displays the archived count. When searching, the count reflects all search hits (including archived).
- **Icons:** Check `PiIcons.kt` and add `Lucide.Archive` / `Lucide.ArchiveRestore` if missing.

### D8. Flat Recent chats view with project chips
- Add a persisted `drawerViewMode` (`Recent` | `ByProject`) preference in `ArchivedSessionsStore` (or a companion `SessionDrawerPrefs` inside the same file/prefs so there's only one small prefs file for drawer layout/archive state). Default: keep `ByProject` unless the owner flips the pill (or make `Recent` easy to pick in one tap — persisted across restarts).
- Expose a **Recent / By project** toggle in the bottom thumb-reach pill row of `SessionsScreen`.
- In **Recent** mode:
  - Skip project group headers and collapse state (except **Pinned** stays at the top and **Archived** stays as the compact bottom footer row).
  - Flatten all active sessions from `visibleGroups` (still honoring the `Current` / `All projects` and `Named` pills), sort descending by `lastActivityAt`, and display a compact project chip on every row (Scratch uses a lightbulb icon + warm subtle tint).
  - Hide the `Projects: Recent / A–Z` sort pill (not relevant when flat) and the `Threaded / Recent` ambiguity by keeping **Recent** mode strictly flat and recency-sorted.

### D9. Slim 2-line grouped session rows
- Replace the taller standalone `SessionCardItem` (~88dp with 2-line title, 8dp gaps, and card-per-row spacing) with a compact ~56dp **slim 2-line row** rendered inside a single hairline-divided rounded container card (`surfaceContainerLow` + `outlineVariant` border, matching `PinnedSessionsSection`'s polish):
  - **Line 1:** optional active dot + single-line `TextOverflow.Ellipsis` title + tiny pin/named indicators + right-aligned tabular age (`2m`, `3h`, `2d`).
  - **Line 2:** compact single-row inline chips — project chip (shown in **Recent**, **Pinned**, **Search**, and **Archived**; omitted inside **By project** headers), `Replying` (green dot) or `Active` accent pill, optional `Archived` / `Auto > Nd` pill, optional fork chip, and compact tabular message count.
  - **Trailing control:** compact `…` action button (or `×` unpin button in **Pinned**).
  - Active row uses subtle accent tint + dot + `Active` pill, with **no left vertical accent bar** on individual rows (keeping the existing vertical folder guide rail under expanded project headers in **By project** mode).
- Apply slim 2-line rows consistently across **Recent**, **By project**, **Pinned**, **Search**, and **Archived** (removing the visual mismatch between the 1-line Pinned rows and tall standalone cards).

### D10. Preserve glyph bounds in compact text
Reproduce the reported clipping in ChatTopBar.kt and ChatComposer.kt. Compare the same font and size against unconstrained text to distinguish line trimming from parent clipping or field scrolling. Inspect PiTheme.piPrecise's centered Trim.Both metrics and actual height constraints; do not assume either is the cause. Adjust only affected styles or containers. Treat 56dp as a target, not a hard cap. Preserve transcript metrics, cursor visibility, wrapping and horizontal ellipsis.

### D11. Proportional apostrophes in Plex contractions
The bundled Plex Sans SC fonts give U+2019 a default advance of 1000/1000 em in all four weights versus 254/1000 em for U+0027 in Regular. Compare shaped output on Android before choosing a proportional glyph or style for Latin contractions. Scope to display, not string replacement or global tracking. Preserve Chinese quotation marks, code, selection offsets and copied Unicode. Check streaming boundaries after the apostrophe.

## Verification Plan
- Unit tests: `ArchivedSessionsStoreTest.kt` (pure helpers + persistence encoding/decoding + cutoff & exemptions + roll-up) and active-session key resolver tests.
- Manual / A35 test phone checks (target-36 debug build):
  - Long-press project header → Archive project → Undo → re-archive → verify hidden in drawer, visible in Archived sheet, hits appear in search with `Archived` badge.
  - Long-press single session → Archive → verify hidden in drawer, searchable, unarchivable.
  - Set Auto-archive to 7 days → verify old unnamed sessions move to Archived while current, running, pinned, and named sessions stay visible; set back to Off → all return instantly.
  - Toggle **Recent** / **By project** pill → verify flat recency order with project chips on every row, Scratch tint, Pinned above, Archived footer below, and slim ~56dp grouped rows without vertical left accent bars.
  - Open a chat → tap top bar detail menu → toggle **Pin to top** / **Unpin** → open drawer and verify Pinned section updates immediately.
- CI & local guards: `./gradlew :app:testDebugUnitTest :protocol:test`, `check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`.
