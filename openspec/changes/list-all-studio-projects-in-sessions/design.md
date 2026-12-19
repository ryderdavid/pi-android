# Design

## Context

Baseline: `main` at `78efece7`. Paths are relative to `app/src/main/kotlin/app/pi/`.

- `domain/SessionLibraryRepository.library()` returns a Studio `SessionLibrary` with `currentFolderOnly = true` and `extraSessionDirs = ["knowledge-sessions"]`. `SessionLibrary.list()` then sends `scope: current` to the remote engine's `session.list`, regardless of the query scope. That single flag is why other projects vanish.
- The remote engine is a Pi process the daemon starts in one workspace's directory (`pi-remote-daemon/src/session.ts`). `session.list` with `scope: all` reads the whole agent session directory on the Mac, so rows from every project are already available to it; rows carry `cwd`.
- `ui/screens/SessionsScreen.kt` already groups rows by `cwd` into collapsible groups (`allGroups`, `collapsedGroups`), marks the current one, and shows the "All projects / Current" pill only when there is more than one group. `collapsedGroups` uses `remember`, so it resets whenever the drawer leaves composition.
- `ui/PiSessionSessionOps.switchSessionImpl` calls the SDK `switchSession(path)` inside the current engine. That is correct within one workspace and wrong across workspaces on Studio.
- Studio workspace switching exists: `switchStudioAwait(StudioProfile(endpoint, token, workspaceId))` plus `awaitAttached(workspace, sessionId, …)` (used by `studio/StudioMode.kt` and the handoff flow). The daemon's `GET /api/v1/workspaces` returns `id`, `name`, `path` for `knowledge`, every `repo:<name>` under the code root, and prepared `worktree:` projects.

## Goals / Non-Goals

**Goals:** list every Studio project; open each session in its own workspace; keep the existing group UI and local behavior.

**Non-goals:** daemon changes, new session storage, cross-device sync of collapse state, merging local and Studio lists, or the bottom-dock layout (separate change).

## Decisions

### D1. Lift the forced scope, keep it a query choice

Remove `currentFolderOnly` from the Studio library construction (keep the parameter only if tests or another caller still need it; otherwise delete it, per the no-dead-code rule). Studio then honours `SessionListQuery.scope`, whose default is already `All`. The `Current` pill continues to filter client-side as it does locally. Alternative considered: a second remote call per workspace. Rejected: one `scope: all` call already returns everything with `cwd`.

### D2. Map groups to workspaces

On Studio, fetch the workspace list once per drawer open (off the main thread, cached for the drawer's lifetime, refreshed on pull/refresh) and build `canonical path → workspace id`. Map each row's `cwd`: exact path match first; `knowledge-sessions` rows map to `knowledge`. A `cwd` with no match marks its group unavailable. Paths are compared after normalising trailing slashes; no prefix guessing, so a sub-folder session is not attributed to a parent repo it was not started in. Group label prefers the workspace name, falling back to the existing short path.

### D3. Route opening by workspace

In `switchSessionImpl` (or a Studio-specific wrapper it delegates to): if not on Studio, or the row's workspace equals the current transport workspace, keep today's in-place `switchSession`. Otherwise:

1. Refuse while a turn runs (`isTurnRunning()`), with the existing busy message.
2. `switchStudioAwait` to the target workspace (new daemon session), then `awaitAttached`.
3. In the newly attached engine, call `switchSession(path)` for the chosen file, then navigate to chat.
4. On any failure, show an error; if the old session is gone, remain in the newly attached empty session rather than a dead one. The list is not cleared.

Reuse the generation counter already in `switchSessionImpl` so a second tap during the switch cancels the first. Unavailable groups never reach this path.

### D4. Collapse state

Hoist `collapsedGroups` into the session-list state holder (process lifetime, keyed by `cwd`), so it survives drawer close/reopen and Sessions↔Tree switches. Not persisted to disk.

### D5. Ordering and counts

Current workspace group first, then by the newest `lastActivityAt` in each group; this matches local mode. The header count uses the filtered row total, not just the current group.

## Risks / Trade-offs

- Larger first load on Macs with many sessions → `session.list` already streams progress and the drawer shows partial rows; keep the existing cancel-on-close.
- Cross-workspace open costs a reconnect (seconds) → show the existing switching indicator; same-workspace opens stay instant.
- A session's `cwd` may differ from any workspace path (e.g. started in a sub-folder) → shown as unavailable rather than guessed; revisit if common.
- `SessionsScreen.kt` overlaps `redesign-sessions-bottom-dock` → land one, rebase the other; no shared behavior conflicts.

## Implementation Notes

- **Task 1.1 (2026-12-18):** The SDK call a Code engine makes for `scope: all` (`SessionManager.listAll` on `~/.pi/agent/sessions`) returned 8 sessions across `pi-android` (5), `pi-studio-extensions` (2) and the `enable-open-chat-resource-reload` worktree (1). Chat sessions live in `~/.pi/agent/knowledge-sessions`, which only a Chat engine lists (5 sessions, cwds `~/.pi/knowledge` and the Open Chat folder). So the Code drawer lists every Code project and the Chat drawer lists Chat, as before; neither lists the other's folder. Showing both in one drawer would need the host to list a second folder and is not part of this change.
- The forced scope is removed outright (`currentFolderOnly` deleted); `SessionLibrary.listArgs` carries the query's scope and is unit-tested.
- Folder-to-workspace mapping and routing live in `studio/StudioWorkspaceIndex.kt` (pure, unit-tested). The Mac path of the session file is read through the current engine's library before the switch, because each Studio library maps paths privately.
- Cross-workspace opening is `openSessionInWorkspace` in `studio/chat/StudioSessionSteps.kt`, reusing `switchStudioAwait`, `awaitAttached` and the same 600 ms settle as the Chat/Code switch.

## Migration Plan

None. Reverting restores current-folder-only listing.
