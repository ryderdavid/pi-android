## Why

Across multiple active repositories and Scratch conversations, the owner often juggles 2–4 focal sessions at a time that live in different project folders. Scrolling past collapsed groups or hunting across folders adds friction. A compact **Pinned** section at the very top of the Sessions drawer puts those focal sessions one tap away, with narrower rows and glanceable chips (project, live/active state, worktree/fork, message count) and zero clutter when nothing is pinned.

## What Changes

- **Persistent pinned sessions store**: Add `PinnedSessionsStore` (backed by `SharedPreferences`, process-wide observable `StateFlow` / Compose state) storing an ordered list of pinned session file keys so pins persist across app restarts and preserve pin order (most recently pinned first).
- **Compact Pinned section at the top of the drawer**: Render a collapsible `Pinned · N` grouped card above **Scratch** and the **Current** project whenever at least one listed session is pinned (and hidden completely when 0 are pinned or while searching).
- **Narrower pinned rows with useful chips (no left accent bar)**: Each pinned row uses a slim two-tight-line layout inside a single grouped container with hairline dividers:
  - Line 1: active dot (when current) + single-line title + tabular-nums relative age.
  - Line 2: compact chips — project chip (`Scratch` with lightbulb icon or repo/worktree name with folder icon), live status chip (`Replying` with dot when a Mac Studio turn is running in that session, or `Active` when it is the open session), optional fork/named indicator, and compact message count.
  - Trailing quiet unpin button (`×`) with its own tap target; tapping the row opens that session in its own workspace via the existing `openSummary` flow.
  - No left vertical accent bar on active pinned rows (keeps active tint + dot + `Active` chip); the existing vertical folder guide rail under expanded project folders stays intact.
- **Pin / Unpin actions**: Add **Pin to top** / **Unpin** to the session action sheet (`…` / long-press on any session card, and long-press on a pinned row), and show a subtle pin indicator on regular session cards that are pinned.

## Capabilities

### Modified Capabilities
- `studio-session-library`: Compact collapsible Pinned section above Scratch with narrower rows, useful chips (project, live/active status, message count), persistent pin storage, and Pin/Unpin controls.

## Impact

- **App**:
  - `app/src/main/kotlin/app/pi/ui/components/PiIcons.kt`: add `Pin` (`Lucide.Pin`) and `PinOff` (`Lucide.PinOff`) icons.
  - `app/src/main/kotlin/app/pi/ui/screens/PinnedSessionsStore.kt`: new pure + SharedPreferences-backed store for pinned session keys (ordered, deduplicated, testable).
  - `app/src/main/kotlin/app/pi/ui/screens/SessionsScreen.kt`: render the Pinned section above Scratch, fetch Mac Studio `liveSessions()` in the background on drawer open to light up the `Replying` chip, add Pin/Unpin to the session action sheet, and show a subtle pinned indicator on session cards.
- **Tests**:
  - `app/src/test/kotlin/app/pi/ui/screens/PinnedSessionsStoreTest.kt`: unit tests for pin/unpin ordering, persistence encoding/decoding, pruning/resolution against listed summaries, and collapse state.
- **Daemon**: No daemon changes required (`GET /api/v1/sessions` / `liveSessions()` already exposes live running sessions).
