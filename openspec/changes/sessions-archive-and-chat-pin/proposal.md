## Why

As the owner accumulates projects, temporary worktrees, and older conversations across local and Mac Studio workspaces, the Sessions drawer gets noisy. At the same time, those older sessions should never be deleted or lost—they need to stay retrievable and searchable while staying out of the default drawer view.

Separately, pinning a session currently only works from the Sessions drawer's action sheet. When the owner is already inside an important conversation and wants to keep it at the top of the drawer, they should be able to pin or unpin it directly from the chat detail menu (`ChatCommandCenterSheet`).

## What Changes

- **Standard IBM Plex Sans:** Replace the SC variant across UI and chat. Remove the apparent space after the curly apostrophe in English contractions such as “I’ll” without rewriting messages.

- **Single-line text clipping:** Preserve the full height of letters in the chat title, subtitle, composer, compact chips and slim session rows, including the bottom of “g” in “archiving” and “thing”. Keep horizontal ellipsis for long labels.

- **Local archive store (`ArchivedSessionsStore`)**: Add a `SharedPreferences`-backed store (mirroring `PinnedSessionsStore`) holding:
  - `archivedProjectCwds`: canonical project folder paths manually archived by the owner.
  - `archivedSessionKeys`: individual session file keys (`summary.file.absolutePath`) manually archived by the owner.
  - `autoArchiveDays`: nullable/int threshold (`0 = Off`, `7`, `14`, `30`, `90`).
  - `autoArchiveKeepNamed`: boolean exemption for named sessions (default `true`).
  - No SDK JSONL files, `~/.pi/agent/settings.json`, or Mac daemon data are modified.
- **Project archiving in the Sessions drawer**:
  - Long-pressing a project folder header opens a `PiSheet` with **Archive project** / **Unarchive project** (and an Undo snackbar on archive).
  - Guardrails: **Scratch** and the **current** project cannot be archived while active. Worktrees sharing a repo root can be archived individually or via their parent group's sheet.
- **Individual session archiving**:
  - Add **Archive** / **Unarchive** to the session action sheet (`…` / long-press on any session card in `SessionsScreen`), with Undo snackbar.
  - Deleting a session also cleans up its archived key (matching `PinnedSessionsStore.unpin`).
  - Archiving an active session is disallowed or warns until switched away (matching delete safety; default: disallow with a concise message when it is currently open and running, or allow manual archive only when it is not the current session).
- **Auto-archive old sessions (computed at render time)**:
  - Evaluated dynamically against `SessionSummary.lastActivityAt`, so changing or disabling the threshold immediately updates what is visible without touching disk.
  - Safety exemptions: **current** session, **live/running** Studio sessions, **pinned** sessions, and (when enabled) **named** sessions are never auto-archived.
  - Non-current project folders whose sessions are all archived (manually or by age) roll into the Archived section instead of leaving empty folder headers in the drawer.
- **Hidden by default, always retrievable & searchable**:
  - The default Sessions drawer hides archived projects and archived sessions behind one compact **Archived** entry at the bottom of the list (omitted entirely when 0 items are archived).
  - Tapping **Archived** opens a dedicated Archived sheet/view grouped by project, showing why each item is archived (`Project archived`, `Archived`, or `Auto > Nd`), with one-tap **Unarchive** (project or session), open-on-tap, and **Delete**.
  - Searching in `SessionsDock` always searches **both** active and archived sessions. Archived search hits carry a muted `Archived` pill, can be opened directly, and offer **Unarchive** in their long-press sheet.
- **Auto-archive settings UI**:
  - Add a **Session archive** card under **Settings → Chat & Appearance → Messages** (`ChatMessagesScreen.kt`), beside `app.sessions.resumeLast`, with:
    - **Auto-archive old sessions** picker (`Off`, `7 days`, `14 days`, `30 days`, `90 days`).
    - **Keep named sessions visible** toggle (default `On`).
    - **Manage archived (N)** row opening the same Archived view/sheet.
- **Flat Recent chats view in the drawer**:
  - Add a **Recent / By project** view toggle in the drawer's bottom pill strip (persisted locally alongside archive state).
  - In **Recent** view, active sessions appear in a single flat list sorted by most recent activity (not folded into project groups), while **Pinned** stays above it and **Archived** stays collapsed below it.
  - Every row in **Recent** view displays its project in a compact inline chip (with Scratch distinguished by lightbulb/warm tint).
- **Slim 2-line grouped session rows**:
  - Replace the taller standalone per-session cards (~88dp) with compact ~56dp 2-line rows inside a single hairline-divided rounded card container across **Recent**, **By project** (under the existing folder guide rail), **Pinned**, **Search**, and **Archived**:
    - Line 1: optional active dot + single-line ellipsized title + subtle pin/named markers + tabular relative age.
    - Line 2: compact chips — project chip (when not already under a project header), `Replying` / `Active` status pill, optional `Archived` reason pill, optional fork chip, and compact message count.
    - Trailing compact `…` action button (or `×` unpin button in Pinned); no left vertical accent bar on individual rows.
- **Pin / Unpin from the chat detail menu**:
  - Add **Pin to top** / **Unpin** to the **Session & Policy** card inside `ChatCommandCenterSheet` (`ChatTopBar.kt`), alongside **Rename session**.
  - Add a shared active-session key resolver helper reusing `SessionLibrary.hostFileOf(guestPath)` (falling back to the matching `isCurrent` row in `sessionList`) so local and Mac Studio sessions resolve to the exact same key used by `PinnedSessionsStore` and `SessionsScreen`.
  - Optionally expose **Unarchive session** if the user opened an archived session directly from search (hidden or disabled for the normal unarchived current session).

## Capabilities

### Modified Capabilities
- `studio-session-library`: Project archiving, individual session archiving, age-based auto-archiving with safety exemptions, bottom Archived browser, full-scope search including archived hits with badges, flat Recent chats view with project chips, slim 2-line grouped session rows, and chat detail menu Pin/Unpin.

## Impact

- **App**:
  - `app/src/main/kotlin/app/pi/ui/components/PiIcons.kt`: add `Archive` (`Lucide.Archive`) and `ArchiveRestore` (`Lucide.ArchiveRestore`) icons if absent (keep existing `FolderZip` untouched).
  - `app/src/main/kotlin/app/pi/ui/screens/ArchivedSessionsStore.kt`: new pure + `SharedPreferences`-backed store for archived project cwds, archived session keys, auto-archive threshold, `keepNamed`, and pure classification/partition helpers.
  - `app/src/main/kotlin/app/pi/ui/screens/SessionsScreen.kt`: project header long-press `PiSheet`, session action sheet Archive/Unarchive, Undo snackbar, bottom **Archived** row + Archived browser sheet, `Archived` pill on search hits, **Recent / By project** toggle pill + flat recency list, and slim 2-line grouped session rows across drawer views.
  - `app/src/main/kotlin/app/pi/ui/screens/SessionGroups.kt`: partition helper separating active vs archived `SessionGroup`s / rows while honoring current, running, pinned, and named exemptions.
  - `app/src/main/kotlin/app/pi/ui/PiSessionViewModel.kt`: expose active-session pin key resolver reusing `sessionLibrary.hostFileOf`.
  - `app/src/main/kotlin/app/pi/ui/chat/PiSlashCommands.kt`, `ChatTopBar.kt`, `ChatScreen.kt`: add `ChatAction.TogglePinSession` (and hook `PinnedSessionsStore.toggle` into `ChatCommandCenterSheet`).
  - `app/src/main/kotlin/app/pi/ui/settings/ChatMessagesScreen.kt` & `SettingsHome.kt`: add auto-archive threshold control, `keepNamed` toggle, **Manage archived** entry, and settings search keywords.
- **Tests**:
  - `app/src/test/kotlin/app/pi/ui/screens/ArchivedSessionsStoreTest.kt`: unit tests for encode/decode, manual project/session archive, auto-archive cutoff math, exemptions (current, running, pinned, named), empty-group roll-up, and search badge classification.
  - Extend `app/src/test/kotlin/app/pi/ui/screens/PinnedSessionsStoreTest.kt` (or new helper test) covering active-session key resolution fallback.
- **Daemon / SDK host**: No changes required; official Pi JSONL files and `sdk-host` commands stay untouched.
