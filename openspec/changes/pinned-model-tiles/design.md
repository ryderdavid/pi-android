## Decisions

- **D1 One list.** Tiles, search and rows scroll as one, and search stops at the top. Not a `stickyHeader`: a focused text field in one recomposes without end (Compose 1.13, reproduced with only `PiSheet`, `LazyColumn` and `PiSearchField`). `PiListWithSearch` draws the field over the list, following an empty slot. The empty message is an item of the same list. The sheet has full height, so it does not jump while results change.
- **D2 Tiles fold away while there is a search text**, not on focus: after the keyboard is closed with Back the field may still have focus, and the tiles must be back.
- **D3 Who made it.** `ModelMakers.of(provider, id, name)`: a maker that serves its own models is known from the provider. For everyone else the publisher in the id decides (`mistralai/…`), then the first family name in the last part of the id or in the name (`qwen3.6`, `claude`). Unknown maker: the service's icon alone, as before.
- **D4 One size** (board `pinned-tile-logos`, direction b). Every logo stands on the same plate, `surfaceContainerHighest`, 44 in a tile and 32 in a row. The files fill their canvas differently, so the icon script measures each outline and writes `PiLogoFits`: centred, sized halfway between equal width and equal area. The service's disc sits on the plate's lower right corner in a ring of the surface below and takes no room, so nothing moves with or without it. Logo and a name of one line are centred together in the tile; a longer name makes its row taller and moves no logo.
- **D5 Holding** opens the app's own menu with one row. It never selects the model.

## Component inventory

| Need | Used |
|---|---|
| Tile | `piInteractiveSurface` (new `onLongClick`), `PiShapes.card`, `PiType.chipLabel`, selected look of `ModelRow` |
| Icons | `PiIcon`, `PiProviderIcons`, `PiIconSize.Hero` and `Control`, `PiSpacing.glyphBox`, `PiShapes.cardInner`; new `PiModelMark` |
| Hold menu | `PiMenu` (shared-menu) |
| Search | `PiSearchField` in the new `PiListWithSearch`; replaces the picker's own field |
| Sheet | `PiSheet(fullHeight = true)` |
