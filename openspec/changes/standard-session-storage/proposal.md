## Why

Pi stores each chat in `~/.pi/agent/sessions/--<project path>--/`. The Mac daemon instead writes project chats straight into `sessions/` and Scratch chats into `knowledge-sessions/`. The two sides cannot list each other's chats: on 2026-12-23 desktop Pi could not list 48 project chats and 12 Scratch chats, and the phone could not list 19 chats started on the desktop.

The flat layout came from upstream, whose first engine passed an explicit `--session-dir`. Upstream kept it (`docs/session-lifecycle.md` at d8ac56af) so existing chats would not vanish and only one layout had to be read. The chat file format is already standard; only the folder differs.

## What Changes

- **SDK host**: with no `--session-dir`, use the SDK's own per-project folder for new, forked, imported and continued chats. List, search, read, rename and delete chats in per-project folders and in the old flat folders. An explicit `--session-dir` behaves as it does today.
- **Mac daemon**: stop giving Scratch its own folder. Recognise a Scratch chat by its project folder as well as by `knowledge-sessions`. Accept a chat's old path after it has moved.
- **Migration**: a daemon-run move of existing flat chats into the standard folders, with a preview, a backup, an undo, and no effect on live chats.

## Capabilities

### New Capabilities

- `standard-session-storage`: where Mac chats are stored, how both layouts are read, and how existing chats are moved.

### Modified Capabilities

- `studio-session-library`: the archive and pin requirement says chat files are never moved or edited. Narrow it to archive and pin actions.

## Impact

- `app/src/main/assets/guest/sdk-host/` (`controller.mjs`, `commands/session.mjs`, `commands/sessionlist.mjs`, `commands/library.mjs`, `commands/agent.mjs`, `host.bundle.mjs`), `tools/sdk-host/test.mjs`
- `pi-remote-daemon/` (`src/session.ts`, `src/server.ts`, `src/attention.ts`, a new migration module and script, tests)
- `docs/pi-studio.md`, `docs/sdk-host/`
- The app is expected to need no change; a task checks this.
- Not included: chats run by the phone's own engine, syncing chats between devices, and file locking between two programs using one chat.
