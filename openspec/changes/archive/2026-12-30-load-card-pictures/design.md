## Context

A card is written by a model that also reads mail and web pages. An address can carry data: hostile text could make him write `https://somewhere/?q=<something private>`, and loading it would send that out. So D13 of `add-a2ui-chat-surfaces` loads only an address that a tool returned. In the assistant's chat the daemon names those addresses, and until now it named only those of the tool `space`.

## Decisions

### D1. What counts as found
An exact address in the result of a web tool: his picture search, web search, the browser, the shell and the files of his own computer. The list is closed; a new tool is not on it by itself.

Not found, also if such a tool returned it:
- an address that a mail tool or a mail search returned, before or after. A picture in a mail tells its sender that it was read.
- an address that he wrote himself in a tool call before any tool returned it, since a shell can print what it was given.

### D2. The whole conversation counts
The rule reads the conversation's file and not only the page that is shown, so a card is the same after a restart and further up. The file only grows, so only what is new is read.

### D3. The Mac fetches
`GET /api/v1/agent/picture?url=`, for signed-in phones only: https, public addresses at each redirect, at most 8 MB, 20 seconds, four at once. What is not a JPEG, PNG, WebP or GIF by its first bytes is refused. Large ones are made smaller (1280 px). Kept in the agent directory, at most 300 and 150 MB, the longest unused go first. A cookie or a referrer is never sent.

The route does not decide what may load by itself: a tap asks for the same.

### D4. In the app
Only the assistant's screens ask the Mac; other chats stay as they are. A daemon without the route answers 404, and the app then loads the picture itself, as before. If the Mac does not answer, the app tries twice more and then says that the picture did not load; it never goes around the Mac.

### D5. He is told
Card guidance: copy a picture's address exactly as a web tool returned it.

## Component inventory

| Element | Existing part |
|---|---|
| Picture, placeholder of its size, note | `A2uiRemoteImage` with `PiSkeletonBlock`, unchanged |

## Risks

- **A page can be hostile too.** Its picture's address tells its owner nothing that opening the page did not.
- **A shell can build an address in pieces.** It can also reach the network by itself, which the assistant's own rules check; this adds no new way out.
