## Why

A watch can only be paused or stopped from its card. Muse's jobs can also be run now, changed, and looked through. The prompt also tells every agent never to make a follow-up offer, which contradicts the one offer that `pi-routines` now asks for (`offer-to-watch` in `pi-studio-extensions`).

## Where it applies

The card belongs to `pi-routines`, which runs only in Pi chats. The owner meant the assistant packages for his personal agent, which runs on Rakazo and cannot load them. There, Rakazo's own schedules and watches are used. "Check now", "Change" and "Past checks" for the agent's routines are **held until he has chosen between Rakazo and Hermes** (D5). What is described below is built for Pi chats and merged, and not released.

## What Changes

- The `Watching` card gets "Check now", "Change" and "Past checks".
- The prompt's rule against follow-up offers has one exception: an offer that a tool's own guidance asks for.

## Capabilities

### New Capabilities

- `watching-card`: what the owner can do from the card of a watch.

### Modified Capabilities

- (none)

## Impact

- `A2uiWatching.kt`, `PiChatCatalog.kt`, `idea-prompt.mjs` and what is generated from it, the lab
- Needs `pi-routines` with `run`, `change` and `past`. With an older one the new buttons are not drawn.
