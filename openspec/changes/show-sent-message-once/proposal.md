## Why

Each message the owner sends in the assistant's chat is drawn twice for a moment. The Mac shows the message on the live stream before it answers the send request, and until that answer the phone also draws its own copy.

## What Changes

- The phone's own copy is hidden as soon as the conversation shows the same message.
- It stays stored until the Mac has answered, so a message that is turned down is still shown as not sent.

## Capabilities

### Modified Capabilities

- `agent-chat`: a sent message is shown once at every moment.

## Impact

`AgentRules`, `AgentStore`, `AgentModels`, `AgentScreen` in the app. The daemon does not change. Chats with specialists are not covered (pia-ij5).
