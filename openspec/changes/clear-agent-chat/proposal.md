## Why

The agent's conversation never ends, and a small local model repeats earlier answers in it, also when they have become wrong. Clearing it helps, but today the owner has to leave the app and do it in Rakazo.

## What Changes

- "Clear chat" on the agent's page. It asks first, then deletes the conversation in Rakazo and returns to the empty chat.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `agent-chat`: clearing the conversation.

## Impact

- `pi-remote-daemon`: one Rakazo call, one route, one field in the agent's view. Needs a daemon rollout.
- App: a row and a dialog on the agent's page. Needs an app build. With an older daemon the row is absent.
