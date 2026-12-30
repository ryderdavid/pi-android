## Why
The shared menu does not look like the rest of the app: typed characters for icons, private sizes, no style for the current choice, a last row cut in half, and it covers the bar or button it belongs to. The owner approved the board `design/boards/shared-menu` on 2026-12-29.

## What Changes
- Rows take the app's icons, a selected state (accent, tint, check on the right) and a colour for deleting.
- Rows are at least 48 dp and grow with the text; the menu is as wide as its content within limits.
- Shape and sizes are theme tokens. Long menus fade at the edge and open with the current choice in view.
- A menu stands clear of its anchor and inside the screen. The project menu stands above the whole start bar.
- Every caller moves from `symbol` to `icon` and `selected`; the file sort menu marks its current order.

## Capabilities
### Modified Capabilities
- `ui-consistency`: one menu for the whole app.

## Impact
`PiMenu.kt` (moved out of `PiCommon.kt`), `PiScrollEdges.kt`, `PiTheme.kt`, and the screens that open a menu. Beads: pia-na4t.
