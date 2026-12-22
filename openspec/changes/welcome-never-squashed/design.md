# Design

## Context

`ChatEmptyWelcome` is given `fillMaxSize` minus the top bar and dock. `Column` passes each child only the height that is left, and `size()` / `heightIn()` obey that limit, so late or large children are compressed.

## Decisions

- **D1: a plain `Layout`, not scrolling or scaling.** It measures each piece with unbounded height, then picks the pieces that fit and centres them. No `SubcomposeLayout` or `BoxWithConstraints`. Scrolling would hide the folder row under the composer; scaling would make text and touch targets small.
- **D2: fixed drop order.** Quick row, emblem, greeting, folder row. The folder row is the only control needed to start in the right place, so it goes last.
- **D3: gaps belong to the piece below them.** The gap is skipped when that piece is first, so centring stays true.
- Pieces left out are measured but not placed, so they are neither drawn, touchable nor announced, and their state survives until there is room.
