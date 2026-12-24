## Why

After a daemon rollout the owner sometimes sends a message and the phone shows nothing: no working indicator, no reply. Pi is working; closing and reopening the app shows the conversation.

An idle chat moves to a new host process at a rollout. The new process numbers its events from 1 and its epochs from 0. The phone reconnects and reads the new state, but keeps the old counters, so it treats every live event as a repeat and drops it, and rejects the new state as older. Command replies are not numbered, so the message itself looks sent.

## What Changes

- **App**: reading a snapshot after a resync starts the event and state counters again.
- **Daemon and app**: a reconnect names the process its position belongs to. A position from another process always gets a resync, even when the number happens to fit.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `studio-daemon-rollout`: a client that follows a moved session keeps receiving its live events.

## Impact

- `remote-transport/.../RemoteTailscaleTransport.kt`, `StudioApi.kt`
- `app/.../host/PiHostClient.kt`, `HostState.kt`, `engine/PiEngineSession.kt`
- `pi-remote-daemon/src/session.ts`, `server.ts`, `previous-sessions.ts`
- The app build alone fixes the reported bug. The daemon part closes the case where the phone was offline during the move, and needs a rollout. Either works with the older version of the other.
