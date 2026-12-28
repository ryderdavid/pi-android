## Component inventory

Nothing new is drawn. `Space`, `HandOver` and `Watching` are the cards of coding chats, and `A2uiSessionStore` already makes the calls.

## Decisions

### D1. One route, the host's own command
`POST /api/v1/agent/card/call {surfaceId, callId, name, args}` becomes `a2ui.call` in his process, with the host's limits (4 KB in, 256 KB out, 60 s). No list of names here: only a function that a package of his claims can run, and the host refuses the rest. Coding chats have the same.

### D2. No is an answer, silence is not
A package that says no gives 200 with `{error, code}`, so the app shows the reason and does not try again. A process that is away, moving or too slow gives 503, and the app keeps the owner's change and saves it later, as in coding chats. Saving twice is harmless: `pi-spaces` knows a change by its `from`.

### D3. Not a message
A call starts no turn, adds nothing to the conversation and does not wait behind messages or a Stop.

### D4. Older and newer together
An app that asks a daemon without the route gets 404 and says that the Mac needs an update. A daemon that still relays to the one before passes the call on like the others.

### D5. Pictures
A card loads a picture by itself only if a tool supplied its address. His screen has no tool results, so the daemon names those addresses with the text (`links`). Only what `space` found counts: he reads mail, and loading a picture from one would tell its sender so. Other pictures wait for a tap, as before.

### D6. Approvals
`pi-assistant` already has rules for `space` and `feed`. Taking things out of the owner's data and changing the feed's brief go through its second check. The owner's own taps in a space are his and are not checked.
