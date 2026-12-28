## Decisions

### D1. One foldable card
The frame of `PinnedSessionsCard` (header, chevron, segments, animation) moves to `DrawerFoldCard`, and both sections use it. The header has room for a line of text after the count and for a chip before the chevron.

### D2. The folded header
It names the most recent chat with its title, as far as it fits, and its status pill. The owner asked for the most recent, so it can be a new reply while an older question waits; the count covers both, and the Sessions button still counts what waits on the owner. Tapping anywhere on the header unfolds.

### D3. Mark all read
Only while the card is unfolded, when the chats are in sight.

### D4. State
`SessionGroupCollapse.attentionCollapsed`, for the app process, like Pinned.

## Component inventory

`slimGroupSegment` and `slimGroupColors`, `DrawerSessionRow`, `AttentionPill`, `PiIcon`, `PiType`, `piClickable`. New: `DrawerFoldCard`, taken out of `PinnedSessionsCard`.

## Risks

- At large text sizes little of the title fits. The count and the pill keep their room.
