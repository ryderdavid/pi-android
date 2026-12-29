# Design

## Component inventory

- `CodingCard` as it is, moved. Nothing new is drawn
- The list's `item` sections, `SessionGroupCollapse` for what is folded
- `StudioPlaces` for the ways, `StudioAttention` for opening and notifying

## Decisions

### D1. The rows travel with the attention list
`coding` stands beside `builds` in what the daemon sends to watchers. Older apps ignore it. The rows are worked out from the records each time; place and announced waits are no longer kept. The daemon sends the list again when the rows change, also when another daemon wrote the record.

### D2. No duplicate rows
A session on the card is left out of Needs attention. It is left out of Working now, Recent and Older too while its row on the card is in sight; behind a folded line it stays where it was. Pinned chats stay pinned, and By project lists all chats of a project, as before. A filter by project holds for the card. Search shows chats only.

A row stays for as long as the record waits. Looking at the chat puts its reminder aside and not the row.

### D3. Nothing reaches the assistant by itself
The daemon writes no message into his conversation. Messages from before stay in the file: marked ones are not drawn, older ones look as they did. The card was never part of the file, so it is gone.
The app leaves out a card that an older daemon still sends.

### D4. The latest report
A record keeps `last`: state, summary, tests, the words for the owner, and when. New work does not clear it. `status` with an id gives it whole, with what waits and the files that are not on main.

### D5. Notifying
The entry of the chat itself speaks. It is quiet only if nothing waits. Its text is the one written for the owner. A question is never quiet. A process that is gone calls after ten minutes, in its own chat's name.
An older daemon that still has a session writes quiet entries and `called`. The daemon with the assistant then writes the entry again without quiet and takes `called` away. A call older than ten minutes is dropped: the older card has made it.

### D6. Back
From the card, a place opens as any chat of the list does, so Back leads to the list. From the assistant's chat it leads back there, as before.
