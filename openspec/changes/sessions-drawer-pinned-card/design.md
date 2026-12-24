## Decisions

### D1. One card, header included
The header and rows are segments of one card (`slimGroupSegment`, `slimGroupColors`, 14 dp radius), at the page gutter like every other list card. The pin icon has no tile. The chevron points down when folded and up when unfolded, at the trailing edge; project folders keep theirs. The header is at least 48 dp tall.

### D2. One place per chat
`withoutPinned` removes the chats shown in Pinned from the groups that feed both Recent and By project, after the archive partition. It takes the chats actually shown, not the stored pins, so a pin that is filtered out can never make a chat disappear. Fork lines are recomputed for the rows that stay.

A project left with no rows leaves By project, except Scratch and the current project, whose headers carry `+`; those say that their chats are pinned. Search stays a flat ranked list with every hit in it, because Pinned is hidden there. The count includes pinned chats once.

### D3. Attention
Pinned chats are left out of Needs attention. Their rows show the same pill and text as they would there. A folded card shows the most urgent pill, or Replying. "Mark all read" covers only the chats listed under its own heading.

### D4. Separators
Separators in every session list run edge to edge. They were inset by 12 dp while the active row's tint was not, so the tint stuck out past them.

## Risks

- A question from a pinned chat no longer sits above the other pins. Pins are few and at the top of the drawer, and the pill is filled.
