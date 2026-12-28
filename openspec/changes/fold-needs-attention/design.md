## Decisions

### D1. One foldable card
The frame of `PinnedSessionsCard` (header, chevron, segments, animation) moves to `DrawerFoldCard`, and both sections use it. It takes an optional summary that takes the place of the rows while the card is folded.

### D2. The summary
At most three lines, in the section's own order, so a question always comes before unread replies. A line holds the chat's title, what it asked or said in the space that is left, and the same status pill as its row. Tapping a line opens the chat and holding it opens its actions, like the row. "+N more" counts every chat that is not on a line, also replies the unfolded section leaves out, and unfolds the card.

### D3. Mark all read
It stays in the header while the card is unfolded. Folded, the chats behind "+N more" are not in sight, so it is absent.

### D4. State
`SessionGroupCollapse.attentionCollapsed`, for the app process, like Pinned.

## Component inventory

`slimGroupSegment` and `slimGroupColors`, `DrawerSessionRow`, `AttentionPill`, `PiIcon`, `PiType`, `piClickable`. New: `DrawerFoldCard`, taken out of `PinnedSessionsCard`.

## Risks

- The lines are lower than a full touch target. They span the whole width, and unfolding gives the full rows.
