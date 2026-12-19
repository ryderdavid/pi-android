# Proposal

## Why

The portable package can only open a fresh session in the project it is already running in, so from Chat it stays in the Chat folder (and in read-only Chat it does not load at all). Handing an existing change from Chat, or from a Code session in another project, needs the Mac host to authorize the source, resolve the destination and provision the session, and needs the Android client to present the review natively. Today both ends hard-code "Chat source, new change".

## What Changes

- Mac daemon (`pi-android/pi-remote-daemon`): add a **continue** intent to the handoff control API beside the existing new-change intent. Continue accepts any live session this daemon owns (Chat or Code) as source and an existing project or prepared worktree as destination, verifies the named change exists there, and writes nothing to the repository or task board.
- Daemon: preview returns the same identity facts as the portable packet (project, worktree, branch, revision, change, task progress, warnings) plus what will and will not be created; confirmation is single-use, expires, re-checks the source and destination, and returns the same session on a retried confirmation instead of provisioning twice.
- Daemon: advertise handoff capabilities in the health response so clients can tell what the host supports.
- Daemon: a request to create a change whose name already exists is rejected with a distinct "already exists — continue instead" result. A continue request is never converted into creation.
- Android (`pi-android/app`): make Start in Code reachable from Code sessions; add a Continue path in the handoff sheet that lists existing changes for the chosen project; show the preview; on confirm switch to the destination and place the packet in the composer as a draft.
- Android: when the host does not advertise continue, hide the action's primary path and explain the limitation with the manual note option.
- Existing new-change behavior and wire shape stay as they are.

Code lives in: `~/Code/pi-android` (`pi-remote-daemon/` and `app/`). This change is planned here for now; see design decision 1.

Out of scope: moving handoff logic out of the daemon into the package; the Sessions drawer redesign; rolling out a daemon or signing and installing an Android build; any change to new-change generation.

## Capabilities

### New Capabilities
- `cross-workspace-handoff`: host-authorized, client-presented handoff of an existing change from any owned session to a fresh session in a chosen project, alongside the unchanged new-change path.

### Modified Capabilities

None in this root. `pi-android/openspec/specs` is empty, so there is no existing requirement to amend.

## Impact

- `pi-remote-daemon/src/handoff.ts`, `server.ts` (health, reservation), new tests beside `test/handoff.test.ts` and `test/promotion.test.ts`.
- `app/.../studio/chat/StudioControl.kt`, `StudioHandoffSheet.kt`, `StudioChatHost.kt`, and the Code-side entry point; unit tests under `app/src/test/kotlin/app/pi/studio/`.
- `docs/pi-studio.md` Start in Code section.
- Wire compatibility: additive. Old client + new daemon keeps working. New client + old daemon shows the limitation.
