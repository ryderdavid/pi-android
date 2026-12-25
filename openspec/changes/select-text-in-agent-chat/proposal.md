## Why

In the chat with the owner's agent, a long press on the agent's words does nothing. The owner's own bubbles can be selected, and so can every reply in the other chats. An address, a code or a command from the agent can't be copied.

## What Changes

- The agent's words can be selected and copied like a reply in any other chat. So can his questions, the facts of an approval, and what he says about a failure.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `agent-chat`: selecting text.

## Impact

- `app/src/main/kotlin/app/pi/studio/agent/AgentMessages.kt` and a test on the test phone. App build only.
