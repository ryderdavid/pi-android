## Why

The owner prefers the other direction of `design/boards/drawer-agent-dock` (B, "Beside the search"): the agent as a round button in the search row, which speaks only when there is something new. In his own chat, the swipe that opens Sessions everywhere else does nothing.

## What Changes

- The raised dock and the agent's strip go. He is a round button left of the search field.
- A bubble above him shows a question, a failure, an unread message or that he is out of reach.
- A rightward swipe in his chat pulls the Sessions drawer in, as in every other chat.

## Capabilities

### Modified Capabilities
- `agent-chat`: how he appears in Sessions.
- `chat-gestures`: the swipe in his chat.

## Impact

`AgentBeside.kt` replaces `AgentDock.kt`; `SessionsScreen.kt`, `AgentScreen.kt`, `PiRoot.kt`; `piBottomDock` is removed.
