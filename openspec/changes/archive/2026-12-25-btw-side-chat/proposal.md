## Why

While Pi works on something long, the owner often wants to ask a small question or note an idea. Today that means steering the running turn, queueing a follow-up that stays in the conversation for good, or opening another chat that knows nothing about this one. Ideas mentioned on the way have nowhere to go.

## What Changes

- A `/btw` pill beside the Ext pill in the message box opens this chat's side chat, or reopens the one it already has: a drawer on a narrow screen, a pane beside the chat on a wide one
- The side chat knows the main conversation and can read the project's files. It cannot change them, run commands, or add anything to the main chat by itself
- The pill lights up when an answer has arrived that the owner has not seen, also while the message box is folded
- An answer can be brought back to the main chat as a summary the owner edits first, or as the whole side chat
- An idea can be pinned: Pi writes it to the project's Beads board as a deferred issue. It can be edited or undone in place, found again in a list, and started later
- Typing `/btw` with a question in the message box asks it there

## Capabilities

### New Capabilities

- `side-chat`: the side conversation of a chat, its pill, what may leave it, and pinned ideas

### Modified Capabilities

None.

## Impact

The SDK host (`sdk-host/side/`, `commands/side.mjs`), the daemon's idle check, and the app's composer and canvas slot. An app connected to an older Mac service does not show the pill. Implements pia-ds4 from the approved board `design/boards/side-chat`.
