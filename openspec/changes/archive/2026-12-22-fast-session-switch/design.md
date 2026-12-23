# Design

## Decisions

- **D1: `GET /sessions/:id/history?messages=0`** returns head, ready line and state only, and is passed along to previous daemons. The default is unchanged. A resync after a lost cursor still asks for messages, because nothing replays the history after it.
- **D2: a state without messages leaves the rows alone.** Attaching replays the branch page anyway.
- **D3: a small first page** (40 entries, 400,000 characters; the newest entry is always whole), then one ordinary older page through the existing prepend, which keeps the reading position.
- **D4: one marker for opening.** `FreshChat` also describes an existing conversation that is opening: title, file and last known rows. Holding, failure and superseding work as for a new chat. A new chat request or another tap replaces an opening conversation; only a second request for a new chat is ignored.
- **D5: last known rows** are kept in memory for the four most recent conversations, 80 rows each, and dropped by `PiMemoryTrimmer`. They are shown only until the real rows arrive.
- **D6: a tap during a switch waits** for the running one to finish instead of failing.
- **D7: the session list survives a switch on the same computer.** It was emptied on every switch and read again a second or more later. Row paths named the connection, so they also stopped resolving. They now name the computer, and the list is only cleared when the computer changes.
