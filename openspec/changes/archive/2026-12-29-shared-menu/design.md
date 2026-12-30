## Component inventory
- Surface: `piSurface(Floating)` in `surfaceContainerHigh`, unchanged, through `PiPopover`.
- Icons: `PiIcon` with `PiIcons`. Selected tint: the strengths `PiChip` uses (13 % light, 18 % dark).
- Fade: `piScrollEdgeFade`, which gains a vertical form. Bringing the choice into view: `scrollToShow`.
- New tokens: `PiShapes.menu` (16 dp, as a card), `PiShapes.menuRow`, `PiSpacing.menuMinWidth`, `menuMaxWidth`.

## Decisions
- The place comes from a `PopupPositionProvider` that knows the measured menu, so no height is calculated beforehand. If the wanted side is too small and the other has more room, the menu goes there.
- The height limit is the room on that side, not a fixed 320 dp.
- Only rows with an icon keep room for it, so a list of names has no empty strip.
- `PiPopover(below)` keeps its placement for its three other callers.
- Menus whose labels come from elsewhere (code blocks, trees) stay without icons.
