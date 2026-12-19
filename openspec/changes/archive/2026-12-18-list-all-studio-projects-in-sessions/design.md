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

### D3. Switching attaches to a conversation, never reloads a busy process

Revised after build 47. That build reused the phone's current or parked connection and called `switchSession` on it. Loading a file into a process that is replying aborts the reply (seen on the Fold8 at 22:26:35 to 22:26:53), and when the host refused instead, the owner saw "Pi is busy". `host.turnRunning` also misses turns that started before the app reattached, so a client-side guard is not reliable either.

Rule, evaluated by the app on tap:

1. Ask the daemon for its live sessions (D6). If one holds the tapped conversation file, attach to that session ID. No `switchSession`.
2. Else, if the tapped file is in the current workspace and the current process reports idle in the same listing, `switchSession` in place (fast path).
3. Else, start a new daemon session in the file's workspace with that conversation file (D7) and attach to it.

The phone keeps at most one attached connection plus the existing parked one, and it parks or drops connections but never reuses them by loading another file. The build 47 "Pi is still working" guard and the parked-connection `switchSession` are removed. Unavailable folders keep their explanation. Failures leave the previous session attached and the list intact.

### D4. Collapse state

Hoist `collapsedGroups` into the session-list state holder (process lifetime, keyed by `cwd`), so it survives drawer close/reopen and Sessions↔Tree switches. Not persisted to disk.

### D5. Ordering and counts

Current workspace group first, then by the newest `lastActivityAt` in each group; this matches local mode. The header count uses the filtered row total, not just the current group.

### D6. Daemon tracks each process's conversation and turn state

The daemon already relays every frame between a client and its session process. `Session` records `sessionFile` and `running` from the frames it sees: the host's initial state (`sessionFile`, `isStreaming`), session-switch and new-session results, and `agent_start` / `agent_end` / `agent_settled` events. It does not inject frames. `GET /api/v1/sessions` (authenticated, same policy as the other routes) returns `[{sessionId, workspaceId, sessionFile, running}]` for live sessions, including those answered by the previous-daemon relay where the previous process supports the route. Knowledge sessions keep their existing policy; the listing exposes no transcript content.

### D7. Start a session process on a given conversation file

`POST /api/v1/sessions` accepts an optional `sessionFile`. The daemon resolves it to a real path inside the agent's session folders for that workspace kind (`sessions` for Code, `knowledge-sessions` for Chat), refuses anything else, and refuses a file whose recorded cwd does not equal the workspace path. The host opens it through its existing `session.open` file selection. If a live process already holds the file, the daemon returns that session instead of starting a second one.

## Risks / Trade-offs

- More live processes on the Mac → the existing `maxConcurrentSessions` cap applies; idle processes beyond it are closed oldest-first, never one that is running. A follow-up may add an idle timeout.

- Larger first load on Macs with many sessions → `session.list` already streams progress and the drawer shows partial rows; keep the existing cancel-on-close.
- Opening a conversation that is not live costs a process start (about a second on the Mac) → show "Opening…" during it; reattaching to a live one is immediate.
- A session's `cwd` may differ from any workspace path (e.g. started in a sub-folder) → shown as unavailable rather than guessed; revisit if common.
- `SessionsScreen.kt` overlaps `redesign-sessions-bottom-dock` → land one, rebase the other; no shared behavior conflicts.

## Implementation Notes

- **Task 1.1 (2026-12-18):** The SDK call a Code engine makes for `scope: all` (`SessionManager.listAll` on `~/.pi/agent/sessions`) returned 8 sessions across `pi-android` (5), `pi-studio-extensions` (2) and the `enable-open-chat-resource-reload` worktree (1). Chat sessions live in `~/.pi/agent/knowledge-sessions`, which only a Chat engine lists (5 sessions, cwds `~/.pi/knowledge` and the Open Chat folder). So the Code drawer lists every Code project and the Chat drawer lists Chat, as before; neither lists the other's folder. Showing both in one drawer would need the host to list a second folder and is not part of this change.
- The forced scope is removed outright (`currentFolderOnly` deleted); `SessionLibrary.listArgs` carries the query's scope and is unit-tested.
- Folder-to-workspace mapping and routing live in `studio/StudioWorkspaceIndex.kt` (pure, unit-tested). The Mac path of the session file is read through the current engine's library before the switch, because each Studio library maps paths privately.
- Cross-workspace opening is `openSessionInWorkspace` in `studio/chat/StudioSessionSteps.kt`, reusing `switchStudioAwait`, `awaitAttached` and the same 600 ms settle as the Chat/Code switch.

- Groups, labels, availability, ordering, counts, the Current filter, search grouping and the folding state are pure functions in `ui/screens/SessionGroups.kt`, tested on a four-project fixture (`SessionGroupsTest`). Search and Named are applied by the host; the drawer groups what comes back.
- Task 6.1 (on-device mode unchanged) is verified by tests and review, not on a device: the local library sends the same `session.list` arguments as before (tested), local taps take the unchanged in-place path, the `session.abort` on leaving and the turn guard on switching still apply to local engines, and groups default to available.
- Task 1.2 is superseded by D3: the app no longer loads a file into an existing process. The daemon's open-on-file was confirmed against roll32 on the Mac (one process per conversation, reused on a second open).

- Tasks 4.3 and 6.2 confirmed by the owner on the Fold8 (2026-12-18): switching sessions across projects, including while a reply was running, worked with no notice and the reply intact.

## Migration Plan

None. Reverting restores current-folder-only listing.
