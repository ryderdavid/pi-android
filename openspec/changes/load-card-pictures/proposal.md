## Why

A card of the assistant shows its photos only after a tap on each, unless his own picture search found them. A photo that he took from a shop's page is held back. The owner wants pictures in the assistant's cards to be there at once.

## What Changes

- Pictures whose address a web tool returned load by themselves, in the assistant's chat and in his specialists' conversations.
- The Mac fetches them, so that a shop does not see the phone, keeps them for a while, and hands them to the app.
- An address that stood in a mail, or that no tool returned, still waits for a tap.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `generative-ui`: which pictures load by themselves in the assistant's cards.

## Impact

- `pi-remote-daemon`: new `found-pictures.ts`, `public-fetch.ts`, `card-pictures.ts`; `assistant-link.ts`, `crew-view.ts`, `agent-routes.ts`, `agent-cards.ts`
- App: `A2uiImages.kt`, `AgentCards.kt`, `AgentStore.kt`, `StudioApi.kt`
- Needs a daemon release and an app build. With only the new daemon, the photos load by themselves too, but from the phone.
