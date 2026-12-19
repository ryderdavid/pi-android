# Proposal

## Why

When Pi Android is connected to a Mac Studio, the Sessions drawer lists only the project the current session runs in. Starting a session in another project makes the previous project's sessions disappear from the drawer, so the owner cannot see or return to work in progress elsewhere. Local (on-device) mode already lists every folder as a collapsible group; Studio mode does not.

The cause is deliberate but too blunt: `SessionLibraryRepository.library()` builds the Studio library with `currentFolderOnly = true`, forcing `session.list` to `scope: current`. That restriction exists because the remote engine runs in one workspace's directory, and switching to another project's session file inside it would run that conversation in the wrong workspace.

## What Changes

- In Studio mode, list sessions from every project and worktree on the Mac (`scope: all`), grouped by project folder exactly like local mode: one collapsible group per project, the current project first and marked Current, the rest ordered by most recent activity.
- Switching sessions only changes which conversation the phone is watching. If the conversation is already running in a process on the Mac, the phone reattaches to it. Otherwise a fresh process starts in that conversation's project and opens it. A conversation is never loaded into a process that holds another one, so a turn in progress keeps running while you look elsewhere, and switching is never refused because Pi is busy.
- The daemon reports its live processes: which project, which conversation file, and whether a turn is running.
- Map each group to a Studio workspace (repository, prepared worktree, or Chat) from the Mac's workspace list. A group whose folder is not an available workspace stays visible, labeled as unavailable, and cannot be opened from the drawer.
- Remember which groups are collapsed while the app runs, and show the existing "Current project / All projects" filter when more than one project is listed.
- Local (on-device) mode is unchanged.
- Build 47 shipped a first version that reused a connection and loaded the tapped file into it. That aborted a running turn once and showed "Pi is still working" / "Pi is busy" refusals. This revision replaces it.

## Capabilities

### New Capabilities

- `studio-session-library`: Listing, grouping and opening Mac Studio sessions across projects from the Android Sessions drawer.

### Modified Capabilities

None. The only main spec, `generative-ui`, is unaffected.

## Impact

Android: `domain/SessionLibraryRepository.kt`, `session/SessionLibrary.kt`, `ui/screens/SessionsScreen.kt`, the session-switch path in `ui/PiSessionSessionOps.kt`, and Studio workspace switching in `studio/`. Daemon: tracks each live process's conversation file and turn state from the frames it already relays, and adds an authenticated live-session listing; it also accepts a conversation file when starting a session process. Ships as a daemon release rolled out alongside the running one. `migrate-sessions-on-daemon-rollout` builds on the same tracking. No protocol, SDK host or data migration. Shares `SessionsScreen.kt` with the pending `redesign-sessions-bottom-dock` change; whichever lands second rebases onto the first.
