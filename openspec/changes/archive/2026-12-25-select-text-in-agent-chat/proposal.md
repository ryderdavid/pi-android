## Why

In every other chat, a long press on a message offers to copy it or to select part of it. In the chat with the owner's agent a long press on his words does nothing, so an address, a code or a command from him can't be copied.

## What Changes

- A long press on a message in the agent chat opens the same sheet, with **Copy all** and **Select & copy**. It works for his words, his questions, what he says about a failure, and the owner's own messages.
- The facts of an approval can be selected in place, like its text.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `agent-chat`: selecting text.

## Impact

- `app/src/main/kotlin/app/pi/studio/agent/AgentMessages.kt`, `ui/chat/MessageActions.kt` and a test on the test phone. App build only.
