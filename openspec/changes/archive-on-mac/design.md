## Decisions

### D1 One state file on the Mac, not moved chats
`<agentDir>/studio-library.json` holds `{v, revision, sessions: {id: {at}}, projects: {cwd: {at}}, pins: [id], policy: {days, keepNamed}, applied: [opId]}`. Moving chat files would break reopening by path and the live-session match. Appending to a chat file could collide with the process that has it open.

### D2 Chats are keyed by session ID
The phone's keys are phone-side paths, which mean nothing on the Mac. The ID is in the file name (`<time>_<id>.jsonl`) and in every session row, so existing keys convert without opening chats. Projects use the Mac folder path, with the daemon's code-folder aliases applied.

### D3 Changes, not whole lists
Clients send operations (`archive`, `unarchive`, `archiveProject`, `unarchiveProject`, `pin`, `unpin`, `policy`), each with an ID. Recently applied IDs are remembered, so a retry after a lost reply does nothing twice. A stale phone therefore cannot overwrite newer state.

### D4 Safe with several writers
The daemon, an older daemon still draining sessions, and session hosts can all write. Every change takes a lock file, re-reads, writes a temporary file and renames it. A stale lock is broken after a timeout. An unreadable file is left where it is and reported (503); it is never overwritten.

### D5 A future time means pending
Archiving the open chat stores `at` five seconds ahead. Readers treat a chat as archived once `at` has passed. No timer has to survive, so a locked phone or lost connection does not cancel it. Undo is an ordinary `unarchive`.

### D6 The tool asks, then waits for the reply to end
`archive_chat` takes no arguments and only ever affects its own chat. It always calls `ctx.ui.confirm`, in every workspace. With no app attached it is refused. On approval it marks the chat, and `agent_settled` (unless the owner pressed Stop) writes the record and publishes a status the phone reacts to. Statuses are carried in state snapshots, so a phone that reconnects still sees it.

### D7 Leaving can fail
The phone leaves by the existing new-chat path (see pia-xiu). If that fails, the phone sends `unarchive`, stays in the chat and says so. A running reply is never interrupted: the menu action is disabled while a reply is running.

### D8 Phone cache and migration
The stores keep their Compose state and API. For a Mac session they are filled from the cached record, then the daemon. On first contact the phone sends its old entries as operations with fixed IDs and marks migration done only after the Mac confirms. The old preferences are kept. If the Mac already has a policy, the Mac's wins.

### D9 Older daemons
Without the `library` capability in `/api/v1/health` the phone keeps today's phone-only behaviour.
