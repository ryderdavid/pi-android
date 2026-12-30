## Why

When the assistant hands work to a specialist, the owner sees nobody at work unless he opens the team. And when work is passed on to a conversation that is there already, not even a line appears.

## What Changes

- While somebody works, needs the owner or has just finished, the assistant and they stand in one row at the top of his chat: the same size, the same distance, centred. Team keeps its place on the right. A tap opens the conversation.
- With nobody at work he is large and in the middle, as before.
- Work passed on to an open conversation gets the line that new work gets (pia-tcij).

Agreed by the owner on 29 December 2026 on the board `crew-at-work`, revision 10. The board holds private artwork and stays out of git.

## Capabilities

### Modified Capabilities

- `assistant-team`: who is at work, in the assistant's chat.

## Impact

- App: `CrewHeader.kt` (new), `AgentScreen.kt`, `AgentRules.kt`
- `pi-remote-daemon`: `assistant-link.ts`
