# Proposal

## Why

Four bugs, all reproduced on the A35 on 2026-12-22 (`FreshChatLiveTest`):

- **`pia-xiu`.** A command's answer is applied to whatever conversation is on screen when it arrives. Ask for a new chat, open another conversation before the Mac answers, and the late answer empties the conversation now on screen. If the old connection was closed instead, "session.new: 会话已关闭" appears over it.
- **`pia-l5j`.** An unsaved chat in a Mac session is listed under the phone's default project, because its row uses the phone's own workspace folder. Forking a session in a Mac session sends the same wrong folder.
- **A new chat in Scratch from another project continues the latest Scratch conversation.** Found by the same tests, every time once Scratch has any history. The app let the Mac open the latest conversation and then replaced it, but skipped the replacement whenever its own background loading looked busy.
- **A crash.** When a connection closes with exactly one request waiting, two threads clear the same map and `toList()` throws, ending the app. Seen on the A35 once in four runs.

## What Changes

- An answer or error from a conversation the owner has left no longer reaches the one on screen.
- When a new chat really cannot open, the message says so in plain words.
- A new chat asks the Mac for an empty session outright. No daemon change is needed.
- Closing a connection from two threads is safe.
- A Mac session's own folder is used to list its unsaved chat and to fork into.

Out of scope: `/export` and import in Mac sessions, which also mix the two devices and need a file transfer (filed separately).

## Capabilities

### New Capabilities
- `session-switching`: what may and may not carry over when the owner moves between conversations.

### Modified Capabilities

None.

## Impact

App only: `HostEngineApi`, the view model's session operations. `idea-lab.ts` gains a slow new session for the test.
