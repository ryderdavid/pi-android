# Proposal

## Why

When Pi Android is connected to a Mac Studio, the Sessions drawer lists only the project the current session runs in. Starting a session in another project makes the previous project's sessions disappear from the drawer, so the owner cannot see or return to work in progress elsewhere. Local (on-device) mode already lists every folder as a collapsible group; Studio mode does not.

The cause is deliberate but too blunt: `SessionLibraryRepository.library()` builds the Studio library with `currentFolderOnly = true`, forcing `session.list` to `scope: current`. That restriction exists because the remote engine runs in one workspace's directory, and switching to another project's session file inside it would run that conversation in the wrong workspace.

## What Changes

- In Studio mode, list sessions from every project and worktree on the Mac (`scope: all`), grouped by project folder exactly like local mode: one collapsible group per project, the current project first and marked Current, the rest ordered by most recent activity.
- Opening a session from another project switches the Studio connection to that project's workspace first, then opens the session there. It never opens another project's session inside the current workspace's engine.
- Map each group to a Studio workspace (repository, prepared worktree, or Chat) from the Mac's workspace list. A group whose folder is not an available workspace stays visible, labeled as unavailable, and cannot be opened from the drawer.
- Remember which groups are collapsed while the app runs, and show the existing "Current project / All projects" filter when more than one project is listed.
- Local (on-device) mode is unchanged.

## Capabilities

### New Capabilities

- `studio-session-library`: Listing, grouping and opening Mac Studio sessions across projects from the Android Sessions drawer.

### Modified Capabilities

None. The only main spec, `generative-ui`, is unaffected.

## Impact

Android: `domain/SessionLibraryRepository.kt`, `session/SessionLibrary.kt`, `ui/screens/SessionsScreen.kt`, the session-switch path in `ui/PiSessionSessionOps.kt`, and Studio workspace switching in `studio/`. Daemon: none expected; workspace listing and session creation already exist, to be confirmed in task 1. No protocol, SDK host or data migration. Shares `SessionsScreen.kt` with the pending `redesign-sessions-bottom-dock` change; whichever lands second rebases onto the first.
