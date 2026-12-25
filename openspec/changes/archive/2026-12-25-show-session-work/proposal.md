## Why
Several chats run at once. A spec names its last chat only inside the project list, a claimed bead names no chat and leaves the ready list, and Sessions says nothing about what any chat is on. The project list cannot be reached from a chat that is already on a spec.

## What Changes
- Each Mac chat's row in Sessions gets a line with the spec and the bead it is on.
- The project list shows claimed beads under their spec, or in a card of their own, each with the chat that claimed it and a button to open it.
- A chat on a spec gets a row that opens the project list, and says when another chat is on the same spec.
- "Working now" is said only when the running chat's latest work is that spec.

## Impact
- Daemon: `spec-chats.ts`, `plan-progress.ts`, new `GET /api/v1/work`; additions to `plan` and `spec-chats`.
- App: `SessionSlimRow`, `SessionsScreen`, the live bench cards, a shared `PiIdTag`.
- Agents record nothing new: everything is read from chat history and the board.
