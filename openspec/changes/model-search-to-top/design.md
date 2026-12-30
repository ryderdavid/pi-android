## Spec

Board `design/boards/model-search-to-top`, revision 4, direction `a`, screens `open`, `tapped`, `typed`, `results`, `none`, `narrow`. Replaces D2 of pinned-model-tiles, where the tiles folded away on the first letter.

## Decisions

- **D1 Two layers.** Title, tiles, list and footer stay where they are. The field and what it finds are one surface over them. At rest only the field shows, following its place in the list; searching, the surface slides to the top with `PiMotion.standard`. The field is one node throughout, so it keeps focus and keyboard.
- **D2 Focus opens, the keyboard closes.** The surface comes up when the field gets focus or the keyboard opens for it. It goes when the keyboard is on its way out (`imeAnimationTarget`, so both move together) and nothing is typed. Focus is given up a moment later, so that changing the input method does not end the typing.
- **D3 Back.** The keyboard takes the first Back itself. With a text the surface stays; the next Back empties the field and returns to the favorites.
- **D4 Never over the footer.** At rest the field's place is held inside the list's visible part, at the bottom as at the top, and tiles are cut off beside it.
- **D5 No jump.** The found list starts where the list under it was scrolled to.
- **D6 What is covered stands still.** The keyboard goes over title, tiles and footer; it does not squeeze them. So the tiles are there until search reaches them, and search returns to one fixed place.
- **D7 Covered means gone.** What is covered takes no touches and is not read by a screen reader.

## Component inventory

| Need | Used |
|---|---|
| Field | `PiSearchField`, unchanged |
| List with search | `PiListWithSearch`, extended by title, footer and found list |
| Sheet, colour | `PiSheet`, `PiSheetChromeMetrics.containerColor` |
| Movement | `PiMotion.standard` |
| Rows, tiles, empty card, footer | as they are in `ModelPickerSheet` |
