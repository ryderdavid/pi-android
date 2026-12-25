## Why

The live screen of `agent-live-view` is two taps away, on the agent's page. The owner expected to see it while the agent drives. He asked for it in the chat and got a screenshot.

## What Changes

- While the agent uses his browser or desktop, his chat shows his live screen above the message box. A tap opens it in full, and it can be closed.
- The agent is told that the owner sees his screen live, so he does not send screenshots of it.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `agent-computer`: the live screen in the chat.

## Impact

- `pi-remote-daemon`: one field in the agent's view and a line in his instructions. App: a panel in the chat. Needs both to be released; an older one on either side changes nothing.
- Showing files and pictures the agent sends in the chat is a separate matter.
