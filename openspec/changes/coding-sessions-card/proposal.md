# A single card for coding work

## Why

The daemon posts a message for each step of a coding session. The messages hold reports meant for the assistant, bury the rest of the conversation and hide what is still open. Some of them are false: work that goes on is reported as ended.

## What Changes

- All coding sessions share a card that changes where it stands. It comes down, with one notification, when a session starts to wait
- `report_back` takes a brief text for the person beside the report for the assistant, who still gets the latter unseen
- Rows have a button to the place that is meant: chat, board, checklist, approval. Back leads to where the reader left
- The assistant's own cards can hold such a button
- Records get a new file, out of reach of older daemons, and work that goes on stays "working"

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `assistant-coding-sessions`: results come in the card, and only confirmed ends count
- `agent-cards`: buttons to places in the app

## Out of Scope

- Such buttons in elements the assistant defines (pi-elements refuses local functions; it is in pi-studio-extensions)
- Answering an approval in the card
- Side conversations of specialists

## Impact

Daemon: `coding-sessions.ts`, new `coding-card.ts`, `coding-guard.ts`, `coding-tools.ts`, `assistant-link.ts`, `agent-routes.ts`, `attention.ts`, `server.ts`. App: new `CodingCard.kt` and `StudioPlaces.kt`, `AgentMessages.kt`, `AgentScreen.kt`, `ChatScreen.kt`, `PiRoot.kt`. A daemon release and a build are needed.
