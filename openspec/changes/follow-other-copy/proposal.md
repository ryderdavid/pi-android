## Why

A chat started on the computer also opens on the phone. `pi-turn-lock` correctly refuses messages there while the computer works, and offers to take the chat over. But the phone shows only what the file held when the chat was opened. The owner wants the copy that isn't driving to show the reply as it is written.

## What Changes

- **`pi-turn-lock`** (`~/Code/pi-studio-extensions`): the copy that works offers its events to other copies on a local socket. A copy whose host can show them follows that socket, and the chat's file for everything else.
- **SDK host**: passes followed events on to the app, and answers reads of the chat from the file while its own copy is behind.
- **Mac daemon**: a followed turn is not its own: no attention alert, and it doesn't hold up moving the session to a newer daemon.

The lock and `/sync` keep their rules. Only the wording of the take-over question changes where the messages are already shown.

## Capabilities

### New Capabilities

- `live-following`: what a copy of a chat shows while another copy works in it.

### Modified Capabilities

- (none)

## Impact

- `packages/pi-turn-lock` in `~/Code/pi-studio-extensions`
- `app/src/main/assets/guest/sdk-host/`, `host.bundle.mjs`, `tools/sdk-host/test.mjs`, `docs/sdk-host/protocol.md`
- `pi-remote-daemon/src/session.ts` and tests
- No app build: the events are ones the app already draws.
- Not included: showing the phone's reply live inside desktop Pi's terminal. Pi gives extensions no way to add another copy's messages to the terminal transcript; `/sync` still loads them.
