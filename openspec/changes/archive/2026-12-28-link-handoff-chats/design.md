## Decisions

### D1. The record
`studio-handoffs.json` in the agent directory, written under the lock that `library-state.ts` uses, because a daemon that still drains older sessions writes it too. A link holds the reserved session, the title, the change, the fingerprint of the card, and for both chats the workspace and the conversation file. Chats are compared by the ID in the file's name, so a chat that moves to another folder keeps its link. No conversation text is kept.

### D2. Which conversation is the worker
Only the session ID is known when a handoff is confirmed; the conversation opens later. The continue flow even opens one and then another in the same process. So the newest unsaved conversation of the reserved session counts until its first turn begins, and from then on the link holds. A saved conversation that is opened in that process is somebody else's and is neither linked nor renamed.

### D3. The name
Set by the Mac with `session.name` when the conversation opens, as it does for the assistant's coding sessions. `pi-session-naming` takes it for a name given by someone else and never changes it.

### D4. Reading
`GET /sessions/:id/handoffs` answers `{source, workers}`. Each chat has what the Sessions drawer needs to open it, its present name, and a state: `new` (nothing sent yet), `working`, `waiting` (it needs the owner, by the same record as the attention list) or `idle`. A worker that never got a message and whose process has ended does not exist and is left out, so the card offers the setup again.

The app reads it when a chat is attached and when a turn ends. While there is a worker it reads again every 10 seconds, only while the app is in the foreground. An older Mac answers 404 and is not asked again.

### D5. Where it shows
The card finds its worker by the fingerprint. A continued change has no card and the card may be far up, so both directions are also pills in the status strip, before the bench. Hiding the strip's statuses does not hide them, because nothing else would bring them back. Opening goes through `openSessionRow`, which attaches to a running chat without disturbing it.

### D6. Failure
The links are a convenience. If the file cannot be read or written, the handoff and the chats work as before, without links.

## Component inventory

`StatusStripPill`, `ExtensionFooterStatusStrip`, `PiPrimaryButton`, `GenBlockCard`, `BenchPulse`, `PiIcons.ChatOpen`, `PiIcons.Reply`. Nothing new is drawn.
