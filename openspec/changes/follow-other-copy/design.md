## Context

- An extension gets every agent event before the message is saved. Nested tool calls arrive without their parent, but their IDs are `<parent>/<n>`, which the app recognises.
- The app draws `agent` events, and turns any saved entry sent as `entry_appended` into the same row as when the chat is opened.
- The daemon reads `agent` events too: for attention alerts, and to know whether a session may move to a newer daemon.
- Rows are keyed by entry ID, so an entry must not be sent twice.

## Decisions

### D1. The working copy serves, followers connect
On taking the lock, a copy listens on a socket in a private temporary folder and names it in the lock file. It closes it with the lock. A follower gets first what is unfinished (the message being written, running tools), then each event. A follower that reads too slowly is dropped and connects again. Nobody following costs nothing but the listener.

*Alternatives:* a stream file needs clean-up, a size limit and polling. Routing through the daemon would leave out desktop Pi.

### D2. The file is the truth, the socket is the present
The follower reads what was added to the file and sends each new entry as `entry_appended`, unless the socket already delivered that message. A message that the file delivered first is dropped from the socket. So a working copy without a socket (an older package) is still followed, message by message.

An entry belongs to the shown branch if its parent is the last shown entry, or an ancestor with only non-conversation entries between. Otherwise the branch changed, and the chat is redrawn.

### D3. The host opts in
The extension announces itself on Pi's event bus; only a host that answers is given events. Desktop Pi doesn't answer and works as before.

### D4. Followed events are marked
The host adds `followed: true`. The daemon skips such frames for attention, running state and idle time. The app ignores the mark.

### D5. Reads come from the file while behind
Until the copy has synced, its own session lacks the followed messages. `session.entries`, `session.messages`, `session.tree` and a snapshot with messages then use a read-only view of the file at the last shown entry. State says `isStreaming` while the other copy works, so a phone that connects halfway joins the turn.

Nothing is written, and the copy's own session is not changed. It stays out of date for the lock until `/sync`.

### D6. Stop
Stop on the phone can't stop another process. It says where Pi is working.

## Component inventory

Nothing new is drawn. Rows, the busy state, notices and the take-over question are the existing ones.

## Risks / Trade-offs

- [Desktop copies opened before the update have no socket] → followed message by message until `/reload`.
- [Token and cost figures on the phone are the ones from before the followed turn] → right again after taking over.
- [A question asked in desktop Pi isn't shown on the phone] → answered on the computer, as before.
