# Rich replies from the agent

## Why

The owner's agent answers in plain text. In other chats answers come as native cards that can be read and tapped. The app can draw them, but the agent was never told about them, and his chat is not wired to send answers back.

## What Changes

- The agent is always taught the cards. There is no setting. The daemon keeps one marked section at the end of his instructions in Rakazo and leaves everything else in them alone
- His chat draws pi-ui blocks and a2ui surfaces with the main chat's own renderers
- A tap or a filled-in card goes to him as the owner's message and shows as a receipt
- Previews and notifications show words, never a card's source

## Capabilities

### Modified Capabilities

- `agent-chat`: Rich replies; Answering a card; Permission stays with Rakazo

## Out of Scope

- Handoff briefs, moves, design boards and archiving, which belong to coding chats
- Cards inside Rakazo's own app, which shows their source as text
- Live functions that a surface can call on the Mac
