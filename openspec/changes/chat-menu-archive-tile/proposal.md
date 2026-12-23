## Why
The owner wants Archive within one tap at the top of the chat menu. System Prompt is opened less often.

## What Changes
- The chat menu's top tile that held System Prompt holds Archive chat (Unarchive when archived).
- System Prompt becomes a row in "Session & Policy", above Compact context.

## Capabilities
### Modified Capabilities
- `studio-session-library`: placement of Archive in the chat menu.

## Impact
`app/src/main/kotlin/app/pi/ui/screens/ChatTopBar.kt`. Beads: pia-08b.
