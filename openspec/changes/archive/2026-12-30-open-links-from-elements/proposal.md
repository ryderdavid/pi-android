## Why

A card with products cannot open a product's page. A button of an element only sends a message to the assistant, so the links have to stand in the text under the card.

## What Changes

- A new block, `Link`: a tap on what it holds opens a web page. Nothing is sent to the assistant, and the card stays as it is.
- The address comes from the data of the card, never from its definition. The host is always shown.
- An app without the block shows the same card without the link.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `assistant-elements`: elements can open web pages.

## Impact

- pi-android: `A2uiElements.kt`, `PiChatCatalog.kt`, `A2uiElementCards.kt`, the catalog list of the daemon, the shared cases. Needs an app build; it can share one with `load-card-pictures`.
- pi-studio-extensions, a session of its own: `packages/pi-elements` learns the block and its stand-in, and its guide says when to use it. Loading it waits for the owner. Either half can come first.
