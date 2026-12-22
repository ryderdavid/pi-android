# Tasks

## 1. Mac
- [x] 1.1 `library-state.ts`: read, locked atomic change, repeat-safe operations, pending times, damaged-file handling. Tests include concurrent processes.
- [x] 1.2 Daemon routes and `library` capability. Tests for auth, validation and aliases.
- [x] 1.3 `archive_chat` tool: confirm, wait for the reply to end, publish the status. Tests for approve, decline and no app.

## 2. Phone
- [x] 2.1 `StudioApi` calls, cached record, offline queue and one-time migration. JVM tests.
- [x] 2.2 Archive, pin and policy stores read and change the Mac's record in Mac sessions.
- [x] 2.3 Leave the chat with a five-second Undo, driven by the tool's status and by a new Archive row in the chat menu.

## 3. Verify
- [x] 3.1 Daemon tests, JVM tests, bundle and static guards.
- [x] 3.2 Galaxy A35 against a test daemon: reinstall, offline change, approve, Undo, failed leave.
- [ ] 3.3 Roll out the daemon and, when the owner asks, install on the Fold8.
