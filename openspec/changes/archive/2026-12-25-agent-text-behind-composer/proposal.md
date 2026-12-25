## Why

In the agent's chat the conversation ends in a straight line at the top of the message box, with dark corners around it. In the main chat it passes behind the box.

## What Changes

- In the main chat the last line no longer darkens above the box, unless a status row is there that needs it.
- The conversation runs to the bottom of the screen, behind the message box, and fades out behind it. The newest message still rests above the box.

## Capabilities

### Modified Capabilities
- `agent-chat`: the conversation behind the message box.

## Impact

`AgentScreen.kt`, `ChatScreen.kt`, `PiMaterial.kt` (`PiDockScrim`, shared by both).
