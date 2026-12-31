# A card that opens another chat

## Why

The owner, 2026-12-30: "We should add a feature that you can produce an A2UI card that jumps over to another chat in the app." He had asked which session holds something. Pi found it, and could only describe the way: Coding, Scratch, a name, a time. Only sessions that his assistant had started could be opened from a card.

## What Changes

- Pi can look for a chat by words (`find_chat`) and show what it found as a card. The card is the row the chat has in Sessions.
- The card holds only the ids. Name, project, state and last line are read from the Mac while the card is on screen.
- A tap opens the chat. Back leads to the chat with the card, where it stood.
- The same card works in coding chats, in Scratch and in the assistant's chat.
- Signed off as board `chat-cards`, revision 2: "Yes, for the assistant too".

## Capabilities

### New Capabilities

- `chat-cards`: finding a chat, its card, opening it and coming back.

## Impact

- Mac: `chat-find.ts`, `chat-cards.ts`, `server.ts`, `idea-extension.mjs`, `a2ui-catalog.ts`.
- App: catalog entry `Chats`, `A2uiChats.kt`, `SlimSessionRow` with an arrow, `ChatJumps.kt`, `ChatScreen.kt`.
- Both the Mac service and the app have to be updated. Without the new service there is no `find_chat`, so no card is written.
