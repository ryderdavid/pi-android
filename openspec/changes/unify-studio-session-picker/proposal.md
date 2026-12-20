## Why

After `unify-chat-into-idea-mode` removed the old Chat/Code mode split, Scratch became an ordinary workspace alongside the Mac's projects — yet opening the Sessions picker from a Scratch session still shows only the legacy `knowledge-sessions` list (`Scratch` + `knowledge`) and hides every project on the Mac. Conversely, opening the Sessions picker from a project session hides all Scratch sessions. Both sides should show the same unified session picker across every project and Scratch.

## What Changes

- **SDK Host (`sdk-host`)**: Add `--extra-session-dir` support so `session.list` (`scope: "all"`) scans, searches, and incrementally indexes both the primary `sessionDir` and any extra session directories, and `session.read` / `session.rename` / `session.delete` operate cleanly across all configured session directories. Rebuild `host.bundle.mjs`.
- **Mac Studio daemon (`pi-remote-daemon`)**: Pass the counterpart session folder via `--extra-session-dir` (Scratch passes `agentDir/sessions`; project workspaces pass `agentDir/knowledge-sessions`, omitted when `sessionRoot` isolates per-cwd storage). Also pass `trust: true` when `Session.openFile()` opens a Scratch session file directly so Scratch's `.pi/settings.json` persona still applies.
- **Android app**: Remove the `scratchEngine` vestige in `StudioWorkspaceIndex`, `SessionGroups`, and `SessionsScreen`, replacing it with file-based Scratch detection (`knowledge-sessions`) so every row maps to its true Mac workspace (`SCRATCH_WORKSPACE` vs `repo:*` / `worktree:*`) regardless of which workspace is currently open. Prefer the daemon workspace label in search results too.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `studio-session-library`: Require the Studio Sessions drawer to list both project sessions and Scratch sessions (including legacy `knowledge` sessions) identically whether opened from Scratch or from a project workspace, and to open, search, rename, and delete sessions across both folders in their own workspace.

## Impact

- `app/src/main/assets/guest/sdk-host/` (`main.mjs`, `controller.mjs`, `commands/sessionlist.mjs`, `commands/library.mjs`, `host.bundle.mjs`) and `tools/sdk-host/test.mjs`
- `pi-remote-daemon/` (`src/session.ts`, `test/live-sessions.test.ts` or new test coverage)
- `app/src/main/kotlin/app/pi/` (`studio/StudioWorkspaceIndex.kt`, `ui/screens/SessionGroups.kt`, `ui/screens/SessionsScreen.kt`) and unit tests (`StudioWorkspaceIndexTest.kt`, `SessionGroupsTest.kt`)
- No file migration required; existing `~/.pi/agent/knowledge-sessions` and `~/.pi/agent/sessions` files stay in place, and older app/daemon combinations remain compatible.
