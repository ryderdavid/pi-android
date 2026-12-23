## Why

When all the work in a chat is done, the progress report stops at the steps. The owner asked to be offered to archive the chat then (pia-22y).

## What Changes

- With nothing left, the card ends with an "Archive chat" button. The card also closes the answer that finishes the last step.
- Tapping it sends `chat.archive`; the agent calls the existing `archive_chat` tool, which asks for approval in the app.
- Offered only where that tool exists: Mac sessions, not sessions on the phone.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `auto-idea-mode`: the finished state of the progress report card.

## Impact

- `pi-remote-daemon/src/idea-prompt.mjs`, `idea-extension.mjs`, tests, trigger eval, golden gallery. No app change; needs a daemon release.
