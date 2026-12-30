# Design

## Component inventory
- `ToggleContent` / `Modifier.toggleContent`: the tap and the scroll anchor, unchanged. Folded, the modifier is used so that the target is as wide as the words.
- `piSurface`, `PiShapes.card`: only for the opened card.
- `PiIcon`, `PiIcons.ChevronRight`, `DiffStatsBadges`, `ThinkingLevelPill`: unchanged.
- New shared part `PiBeacon`: the pulsing dot was drawn twice (activity and thinking) with the same fault.

## Decisions
- **One centre.** Two centred boxes are each rounded to whole pixels. At 2.81 px per dp the 18 dp circle lands half a pixel away from the 7 dp dot; at 3.0 the dot is the one that is off. `PiBeacon` draws both circles around the centre of one box, which is exact at every density. The pulse is read while drawing, so it causes no layout.
- **Same geometry.** Padding, emblem and row heights stay, so nothing moves from Working to a tool to finished. The thought line takes the same inset and emblem size, so the marks stand under each other.
- **Headline in two texts.** The action may be shortened, the step count may not.
- **Chevron stays beside the words when opened**, so it does not jump away under the finger.
- Rows folded are 40 dp or lower as before; Compose extends the touch target to 48 dp.
