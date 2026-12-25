## Why

The bottom of Sessions held filters, a bubble, the agent, search and +. The owner rarely searches, and wants the agent's whole row and his last message back.

## What Changes

As in `design/boards/drawer-quiet-bottom`, direction A:
- The top bar has the overflow menu, search, view and +, in that order.
- Search is a button that turns the top bar into the field.
- The filter pills become one view menu. Filters that are on are chips above the list.
- The dock at the bottom belongs to the agent alone. While he works it says what he is doing.

## Capabilities

### Modified Capabilities
- `sessions-bottom-dock`: search, filters and + move to the top.
- `agent-chat`: how he appears in Sessions.

## Impact

`SessionsScreen.kt`, new `SessionsViewControls.kt`, `AgentDock.kt` in place of `AgentBeside.kt`, `PiCommon.kt` (the popover shared with `PiMenu`), `PiMaterial.kt`. No daemon change.
