## Context
The drawer is a full-page overlay in `PiRoot`, raised through `session.raiseOverlay` and animated by `AnimatedVisibility`. The chat's swipe detector waited for an unconsumed touch, so every `clickable` blocked it, and a list still moving (streaming, or a fling) takes the touch at once.

How others do it: Discord accepts horizontal swipes from most of the screen, which also avoids Android's back gesture (https://discord.com/blog/how-discord-made-android-in-app-navigation-easier). Material's drawer follows the finger and opens past half way or at 400 dp/s.

## Decisions
- **D1 One position.** `SessionDrawerMotion` holds the drawer's position, 0 closed to 1 open. The button, `/resume`, the back gesture and the swipes all move that one value, so any of them can take over from another mid-way. The terminal keeps its `AnimatedVisibility`.
- **D2 The overlay stays the truth.** While the finger is down the drawer is only drawn. `raiseOverlay` / `closeOverlay` run on release, so back handling, the keyboard and pending navigation behave as before.
- **D3 Claiming a swipe.** The touch may already be consumed by a `clickable`. A swipe is claimed at the touch slop once it is more horizontal than vertical; vertical first gives it to the list. Once claimed, moves are consumed on the initial pass so nothing underneath reacts.
- **D4 Moving list.** If the transcript was already moving at touch down, its consumption is not a reason to give up.
- **D5 Sideways content keeps its swipe.** A code block or table that can scroll left keeps the gesture. If it is already at its start, the unused movement reaches the drawer through nested scroll.
- **D6 Release.** A flick of 300 dp/s decides by direction. Otherwise 72 dp or a quarter of the width, whichever is less, is enough. Lower than Material because the drawer covers the page and an unwanted opening is undone by one swipe.
- **D7 Back zone.** The start zone excludes `WindowInsets.systemGestures`, so it is the whole width with button navigation. No exclusion rectangles: Android advises against them for drawers.
  The detector wraps the chat and the unfolded side pane together, because the drawer covers both.
- **D8 Composer.** Swipe up always opens the chat menu, at 40 dp, and leaves the fold state alone.
- **D9 Tiles.** Pin replaces Export in place, so the other five tiles do not move. Export is a one-off task and is also `/export`. A chat with no saved session shows no Pin tile.

## Risks
- The drawer is first composed as the swipe is claimed, so the first frame can lag. It then jumps to the finger. On an emulator its frames cost the same as scrolling the transcript; a phone has not been measured.
