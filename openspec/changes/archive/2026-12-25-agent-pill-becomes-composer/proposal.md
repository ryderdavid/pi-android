## Why

The agent's dock in Sessions and the message box in his chat are the same place on screen, but one leaves and the other arrives as unrelated things.

## What Changes

As in `design/boards/agent-pill-morph`, direction A:
- In Sessions he is in a floating pill with the size, shape and place of his chat's message box, made of the header pills' material, with his name and one line.
- While the drawer moves over his chat, the pill stays in place and turns into the message box, and back. He fades in the pill and already stands in the header.
- In the small header he is centred between the pill's edge and his name.

## Capabilities

### Modified Capabilities
- `agent-chat`: how he appears in Sessions, and the way into his chat.

## Impact

`AgentPill.kt` replaces `AgentDock.kt`; `AgentScreen.kt`, `SessionsScreen.kt`, `PiRoot.kt`; `piBottomDock` is removed.
