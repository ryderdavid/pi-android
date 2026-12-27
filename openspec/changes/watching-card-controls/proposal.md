## Why

A watch can only be paused or stopped from its card. Muse's jobs can also be run now, changed, and looked through. The prompt also tells every agent never to make a follow-up offer, which contradicts the one offer that `pi-routines` now asks for (`offer-to-watch` in `pi-studio-extensions`).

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
