# Proposal

## Why

A file attached in a Mac session never reaches the Mac (`pia-hq2`). The app copies it into the workspace folder on the phone and sends Pi that relative path. Pi runs on the Mac, finds nothing there, and the owner is not told.

## What Changes

- In a Mac session, attaching or sharing a file sends it to the Mac over the app's existing connection, which runs over Tailscale. The message names the file by its real path on the Mac.
- The file's chip shows progress, and can be cancelled or retried. A message cannot be sent until its files have arrived.
- The daemon gains one upload route and one to remove an upload that was never sent.
- Images too large to go inside a message take the same route. Images that fit are unchanged.
- Sessions on the phone's own engine are unchanged.

## Capabilities

### New Capabilities
- `studio-attachments`: getting a file from the phone to the Mac and into a message.

### Modified Capabilities

None.

## Impact

- Daemon: new `src/attachments.ts`, one line in `server.ts`, one optional setting. Files are kept in `~/.pi/attachments`, outside every project.
- App: the composer's attachment handling and file chip. `StudioApi` gains upload and delete.
- A new app with an older daemon says the Mac needs an update. An older app with a new daemon behaves as it does today.
