# Design

Spec: board `coding-pill-bolder`, revision 6, direction `b`, signed off 2027-01-01 (see `parity.json`).

## Decisions
1. **One form.** With a status, `PiSwitchPill` always joins it with the project. Width no longer decides.
2. **Needs you is not a filter in the pill.** It has its own button, so the pill says Filter or the project while it is on.
3. **The number stays while another choice loads**, so that the stages do not jump.
4. **Large text:** the figures in the status switch give way to the words.
5. **Not drawn on the board:** the project at the end of the search field stays as it was. Without a Mac, Sessions and Tree have the bold type too.

## Component inventory
| Element | Built from |
|---|---|
| Views, drop-downs | `PiPlacePill.kt`: `Segment`, `Picker`, `Joined`; type of the title of `PiPlacePill` |
| Status in the menu | `PiSeg` with `figure`, `counts` and the new `dense` |
| Needs you | `PiChip` with the new `waits` |
