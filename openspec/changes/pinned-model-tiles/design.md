## Decisions

- **D1 One list.** Tiles, search and rows scroll as one, and search stops at the top. Not a `stickyHeader`: a focused text field in one recomposes without end (Compose 1.13, reproduced with only `PiSheet`, `LazyColumn` and `PiSearchField`). `PiListWithSearch` draws the field over the list, following an empty slot. The empty message is an item of the same list. The sheet has full height, so it does not jump while results change.
- **D2 Tiles fold away while there is a search text**, not on focus: after the keyboard is closed with Back the field may still have focus, and the tiles must be back.
- **D3 Who made it.** `ModelMakers.of(provider, id, name)`: a maker that serves its own models is known from the provider. For everyone else the publisher in the id decides (`mistralai/…`), then the first family name in the last part of the id or in the name (`qwen3.6`, `claude`). Unknown maker: the service's icon alone, as before.
- **D4 The small icon** sits on a disc in `surfaceContainerHighest` with a ring in the colour of the surface below, which cuts a gap into the maker's icon.
- **D5 Holding** opens the app's own popover with one row. It never selects the model.

## Component inventory

| Need | Used |
|---|---|
| Tile | `piInteractiveSurface` (new `onLongClick`), `PiShapes.card`, `PiType.chipLabel`, selected look of `ModelRow` |
| Icons | `PiIcon`, `PiProviderIcons`; new size `PiIconSize.Mark` (36), new `PiModelMark` |
| Hold menu | `PiPopover`; its row is taken out of `MadeScreen` as `PiHeldRow` and used by both |
| Search | `PiSearchField` in the new `PiListWithSearch`; replaces the picker's own field |
| Sheet | `PiSheet(fullHeight = true)` |
