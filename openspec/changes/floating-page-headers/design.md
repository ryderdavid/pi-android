# Design

Spec: board `floating-page-headers`, revision 4, direction `d` (see `parity.json`).

## Decisions
1. **Frame.** `PiFloatingPage(floating = true)` draws `PiChatEdge` over the top instead of its own fade, with the same height and clock rule as a coding chat. Other pages are untouched.
2. **Pill.** `PiPlacePill` in `ui/components`: `piFloatingCapsule`, 42 high. A filter is 34 high and never narrower than that, so the narrowest is a circle.
3. **Side by side or one drop-down.** By the width of the title, the longest status line there can be, and the filters, in the type in use. Not by the line of the moment: the header must not jump.
4. **Artifacts on a narrow phone.** Three drop-downs can be wider than the pill. They scroll inside it, as the row did. Not drawn on the board.
5. **Archived** was a chip of its own and is now the last row of the type menu. Not drawn on the board.
6. **Unread.** `readUpTo` (a time) and the ids read since, kept on the phone. It starts from the `seen` that is there, so an update does not count old stories. `onVisibilityChanged` of Compose with one second, for the headline, between the header and the search bar. When nothing is unread the time moves up and the ids are dropped. The dot of the tab keeps its own rule.

## Component inventory
| Element | Built from |
|---|---|
| Place, fade | `PiFloatingPage`, `PiChatEdge` |
| Pill | `piFloatingCapsule`, `PiType.rowTitle`, `PiType.label`, `PiType.chipLabel`, `piHairline` |
| Drop-down | `PiMenu` |
| Settings, order | `RoundButton`, `PiPopover`, as before |
