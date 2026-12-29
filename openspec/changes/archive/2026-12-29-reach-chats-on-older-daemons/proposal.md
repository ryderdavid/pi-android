## Why

On 29 December 2026 the assistant could not answer a coding session. Each try said "The session is moving to a newer daemon. Try again in a minute", for hours. Nothing was moving: the new daemon had 8 of 8 chats and skipped every chat of the older one. Three chats were left there.

## What Changes

- A full daemon makes room for a chat that it takes over, as it does for one that is opened.
- A reply to a session on an older daemon takes that session over first. If it is working there, the reply is kept and delivered by itself.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `assistant-coding-sessions`: a reply arrives wherever the session is.

## Impact

- `pi-remote-daemon`: `server.ts`, `coding-sessions.ts`, tests. No change of the app.
