## Decisions

### D1. An arrow, not only a fade
A fade shows nothing when a label happens to end at the edge, which is what happened. On a side with more, the content fades out and an arrow stands in its place. Tapping it goes on by most of a pill's width. At the end of the row the arrow of that side is gone.

### D2. The current direction is in sight
The pill opens scrolled to the current direction, clear of the arrows, and follows when it changes.

### D3. One glass
The top bar, revision, directions and actions use `piGlass` with `PiGlassBody.Text`, because they carry words. The words are in `palette.text`: grey ones could not be read in a dark theme over a bright screen. The feedback panel of a wide screen has a field and quieter text and uses a new, more solid `PiGlassBody.Panel`. The ground is the page colour, the dots and the screens. No colours of its own, so a change in `PiGlass.kt` reaches the canvas and the spaces alike. `PiGlassPace` watches while the camera moves and turns the blur off if it is slow.

The loading state and the live screen have the same bar over a plain page.

### D4. The chosen project has a place of its own
Above the search is a row with the chosen project, or the words that none is chosen. Moving the chosen row to the top of the list was the alternative: the list would then shift under the finger with every tap. Scrolling to it would hide the summary of the plan and the search. The list keeps its order and its check. With six projects or fewer, where there is no search either, the list is short enough and has no such row.

## Component inventory

| Element | Existing part |
|---|---|
| Glass | `piGlassGround`, `piGlass`, `PiGlassPace` |
| Fade at the edge | drawn in `PiCodeChrome`; becomes the shared `piScrollEdgeFade` and is used by both |
| Row with arrows | none fits. New shared `PiScrollRow` in `ui/components` |
| Chosen project | `PiCardGroupRow` and `PiIconTile`, the same row as in the list |

## Risks

- **Blur while the board is moved costs frames.** `PiGlassPace` gives up by itself, as for spaces.

## Evidence (28 December 2026, emulator with Android 16)

- `BoardViewerTest` (9 tests) at phone size, three of them unfolded; `HandoffChosenRepositoryTest` (3); `PiScrollRowTest` (6).
- On the owner's kind of paper the controls were darker than the page and are now slightly lighter (254, 250, 235 on 253, 246, 227).
- Build 118 on the Fold8: the owner confirmed all three changes, and that moving the board is smooth.
