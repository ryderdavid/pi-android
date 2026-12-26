## Why
At the end of a job the owner taps "Archive chat" on the finished report. The tap goes to the agent, which calls `archive_chat`, which asks again in a pop-up. The tap already was the decision. The Undo bar that follows is also silent about how long it lasts, and five seconds is short.

## What Changes
- Tapping "Archive chat" leaves the chat at once, the same way as Archive in the chat menu: no agent turn, no pop-up.
- The Undo bar counts down the seconds and lasts ten seconds instead of five, everywhere the drawer offers Undo for an archive.
- Asking the agent in words to archive still asks for approval.

## Impact
- App: `StudioChatHost`, `PiSessionArchiveOps`, `SessionsScreen`, `LibraryRecord`, `SessionLibrarySync`.
- Daemon: `UNDO_MS` and the tool's reply text. The button does not depend on it.
