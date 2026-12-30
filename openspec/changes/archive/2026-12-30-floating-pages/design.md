## Decisions

### D1. The page
`PiFloatingPage(top, dock) { space -> ... }` measures the parts first and gives the content the space that they take, so nothing moves in a second pass. The content fills the whole page, the area of the status bar too. The lowest row of the top and the dock's box are where it fades out: above that row and below that box it is gone. Both fades are the ones of the chat (`PiEdgeScrim`, `PiDockScrim`), and their reach is the token that was meant for it, `PiSpacing.composerGradientFade`, which the chat now uses too. At rest the first and the last line are clear of them.

It measures by `SubcomposeLayout`, once for a page. The rule against that is for rows of a conversation.

### D2. The chats
They keep their own code: their dock changes its height with every line and is tuned to follow the newest text. They already look like this.

### D3. Filters
`PiFilterRow`: chips of 32 dp in a row of 48, from edge to edge, with the page's margin at both ends.

### D4. Tokens
No part of this has numbers of its own. The scale got one name, `PiSpacing.tapTarget` (48 dp), which was called after the first button that used it. The list beside a chat has the width and the line of `PiTwoPane` (`piListPaneWidth`, `PiPaneDivider`). `FigureSize` names the three sizes of a character. The pages of the last days were moved to `PiSpacing`.

### D5. The guard
`scrim`: `PiEdgeScrim(` and `PiDockScrim(` outside `ui/components`. The chats are recorded; nothing may be added. `spacing`: a number in `padding` or `spacedBy` that has a name in `PiSpacing`. What was there is recorded and may only become less.

## Component inventory

| Element | Built from |
|---|---|
| Page | new `PiFloatingPage`: `PiEdgeScrim`, `PiDockScrim` |
| Filters | new `PiFilterRow`: `PiChip` |
| Search in Coding | `RoundButton`, as in Artifacts |
