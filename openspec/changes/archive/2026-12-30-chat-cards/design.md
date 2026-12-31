# Design

## D1 The card carries ids only
`{"component":"Chats","ids":["<id>",…]}`, 1 to 6. The id is the one in the chat's file name, which archives, pins and the feed use too. Names and states come from the Mac, so the model can neither misspell nor invent them.

## D2 `find_chat` writes the card
As with `sign_off` and `space show`, the tool returns the text of the card. Nothing is added to the instructions of every chat. It is registered in every session but those of the specialists. It only reads.

The search runs in the session's own process, not in the daemon, which serves the phones: a pass over all chats is some hundred megabytes. It looks at names and at what the owner and Pi wrote, not at tool output. Rank: how many of the words, where (name, owner, Pi), then the newest. The chat that asks is left out.

## D3 One reading for all chats
`chats.load` answers with file, workspace, folder, name, first message, state, attention and last line, from the same code as the links of a handoff. The card asks through the agent function `chatsLoad`, so it works wherever cards are drawn. It asks when it appears, when the attention list changes, and every five seconds while it is on screen. The assistant's own chat and the side conversations of the specialists are not coding chats: for the card they do not exist.

## D4 Opening and coming back
The assistant's chat keeps its way (`StudioPlaces`). Between chats `ChatJumps` keeps a trail: the chat that was left, its lines with their offsets, and whether it followed the newest one. Back takes the last step while the opened chat is on screen. Going to any other chat ends the trail. Both can hold at once: from the assistant to a chat, from there to another, and the same way back.

## D5 What it looks like
Board `chat-cards`, revision 2. While the Mac has not answered, the card says that it is looking; a chat that is gone says so in its row.

Two things differ from the drawing, because the card is the real row and the drawing was not: the row is 8 dp lower (its lines are set tighter), and the project chip has the lighter fill that it has in Sessions. The owner is shown both before a release.

## Component inventory
- Row: `SlimSessionRow` with its chips; new trailing `Open`, an arrow in place of the three dots.
- Group of rows: `PiCardGroupPosition`, `slimGroupSegment`.
- Archive reason: the rule of the Sessions list.
- Opening: `StudioAttention.opening` through `ChatAttentionEffects`.
- Notice: `pushNotice`.
