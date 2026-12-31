## Why

An empty coding chat shows the app icon once more, in a card with a glow. The owner wants it to look like "a chiseled line art detail of the background, rather than just a repetition of the existing app icon" (30 December 2026). He signed off the board `made-right` revision 8, screens `empty` and `emptydark`.

## What Changes

- The card, its shadow and its glow go. The outline of the brand's pi is cut into the page as a groove, with one side in shadow and one in the light.
- Two scribed lines at the top and foot of the letter run out to the edges of the page.
- There is no colour of its own: shadow is a darker tone of the page, light is the catchlight of every card.

## Capabilities

### Modified Capabilities
- `chat-welcome`: what stands above the greeting.

## Impact

`ChatScreenComponents.kt`, a new `CarvedPi.kt`, two alpha masks from `tools/carved-pi.py`. The start screen keeps the app icon. `pi_welcome_emblem.webp`, which nothing uses, goes.
