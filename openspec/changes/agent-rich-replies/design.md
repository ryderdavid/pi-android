## Decisions

- D1 Rakazo gives the agent his instructions, so that is where he learns the cards. The daemon writes them with `bots/update` and `expectedInstructions`, which refuses the write if anything changed meanwhile
- D2 The section has fixed first and last lines and a version. The daemon adds it when missing and replaces it only with a higher version, so an older daemon that is still running never fights a newer one
- D3 It is checked on every connection and every 30 seconds with the agent's other data, and written at most once in ten minutes
- D4 Rakazo allows 20,000 characters. If the owner's own text leaves too little room, a short version is used; if that does not fit either, nothing is written and the log says so
- D5 Rakazo cuts a message sent with `message_user` at 500 characters. The section tells him to put a card only in his final reply, which is not cut
- D6 The Confirm surface is not taught. Pressing it would look like permission, but only Rakazo's approval holds an action back. The section says so
- D7 An answer is sent like any message, under its own name, as `A2UI action: {json}`. The daemon turns such messages into receipts, and error reports into nothing, so the owner never reads JSON
- D8 Nothing is repaired by itself. A card that cannot be drawn offers "Try again", and only that sends anything
- D9 A reply that ends with a card to answer counts as needing the owner, by the rule the other chats use

## Component inventory

| Element | Existing part |
|---|---|
| Blocks and surfaces | `PiMarkdownText` with `GenUiFence` and `A2uiFence` |
| State of the surfaces | `A2uiSessionStore`, given a small `A2uiLink` instead of the SDK host |
| Receipt | `A2uiReceiptRow` |
| Link question | `A2uiLinkConfirm` |
| Prose around a card | the agent's bubble (`piSurface`, `PiShapes.bubbleAgent`) |
