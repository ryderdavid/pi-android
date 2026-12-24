## Why

The agent was an ordinary session card fixed above the list: the hardest place to reach with a thumb, always taking list space, and barely different when he needs an answer.

## What Changes

- With an agent configured, the filters and search sit on one raised dock, and the agent stands on it: his strip is the dock's top row and his head peeps over its edge (`design/boards/drawer-agent-dock`, direction A).
- The whole strip opens his chat. It shows one line of his latest message, or two and the status when he needs the owner.
- The strip steps aside while searching or while the keyboard is open.

## Capabilities

### Modified Capabilities
- `agent-chat`: where and how the agent appears in Sessions.

## Impact

New `AgentDock.kt` replaces `AgentSessionRow.kt`; `AgentCharacter`, `AgentArtwork` and `SessionsScreen.kt` change. Without an agent nothing changes. No daemon change.
