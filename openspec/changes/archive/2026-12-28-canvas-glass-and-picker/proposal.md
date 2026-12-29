## Why

On 28 December 2026 the owner opened a board with three directions. The pill showed two, ending exactly at its edge. The third, which was the selected one, was out of sight, so he thought it was missing. He also found the colour of the controls over the canvas slightly off: they are flat card surfaces, while the full screen of a space has see-through ceramic. And in the setup of a plan the chosen project can be far down a long list, so it looks as if none is chosen.

## What Changes

- The directions pill shows an arrow and fades on every side where there is more, and opens at the current direction.
- The controls over the canvas are made of the shared glass of `PiGlass.kt`.
- The setup of a plan shows the chosen project above the search and the list.

## Capabilities

### Modified Capabilities

- `design-board-viewer`: more directions are announced, and the controls are of the shared glass.
- `openspec-brief-handoff`: the chosen project is in sight.

## Out of Scope

- Sheets with a dimmed board behind them stay opaque.
- The project lists of other sheets

## Impact

- `BoardViewer.kt`, `StudioHandoffSheet.kt`, `PiCodeChrome.kt` (its fade becomes the shared one), new `PiScrollEdges.kt`
