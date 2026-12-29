# Design

## Decisions

### D1. Make room
`adopt` skipped a chat when the daemon was full, although `start` ends the chat that was idle for longest when one is opened. Taking over now does the same. A chat with a phone on it, work, a terminal or a waiting question is never ended; if all are such, it is tried again later. An ended chat keeps its conversation and opens again. Each chat moves once, so this comes to an end.

### D2. Take it over when it is needed
A reply moves the session right away if it is idle. Moves happen one at a time, also between this and the regular round.

### D3. Kept until delivered
If the session works, or cannot be moved yet, the text is kept in its record under `mail` and sent in the round of `tend`, in order. It is taken out after the session has it. A stop between the two can deliver it twice, which is better than never. At most 20 wait.
Only the daemon that has the assistant delivers.
