# Coding updates live in Coding

## Why

The assistant's chat holds a live card for the coding sessions, and each report is put into his conversation. The owner wants that chat free of it. The list in Coding says less than the card, so the card cannot simply go.

## What Changes

- The card stands at the top of the list in Coding, with the same rows, details and ways
- The assistant's chat gets no card, notice or hidden report, in any state
- A session that needs the owner notifies as itself, and a tap opens it in Coding. Finished work is silent
- `coding_session status` gives the latest full report; the assistant's guidance says that he has to ask
- The approval of a start and one button to the session stay in the chat

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `assistant-coding-sessions`: where updates are, what the assistant gets
- `chat-attention`: which entries of these sessions notify

## Out of Scope

- Chats the owner opened himself
- The crew's reports, which stay in the assistant's chat

## Impact

Mac daemon (`coding-sessions.ts`, `coding-card.ts`, `assistant-link.ts`, `server.ts`, the tool's texts) and the app (`SessionsScreen.kt`, `CodingCard.kt`, `studio/agent`, `studio/attention`). It needs a build and a daemon rollout.
