## Why

After the owner sends a message the chat shows nothing until Pi's first thinking, tool or reply. With a slow model that can take a long time and looks like a dead app. Between tools the folded card says "Completed 3 steps" although the turn is still running.

## What Changes

- The folded tool card appears as soon as the turn starts and says "Working…". It becomes the ordinary card, in the same place, when there is something to show.
- Between tools the card stays running: "Working… · 3 steps".
- After 10 seconds without output the card shows how long the wait has been.
- While a turn runs, thinking before the first tool is shown in this card instead of a separate box.

## Capabilities

### New Capabilities

- `chat-activity`: what the chat shows while Pi is working.

### Modified Capabilities

- (none)

## Impact

- `app/.../ui/chat/activity/ActivityGroupProjector.kt`, `ActivityGroupBlock.kt`, `ui/screens/ChatScreen.kt`
- `pi-remote-daemon/scripts/idea-lab.ts` (a slow scripted reply for the test), a live test
- App only. Design: `design/boards/working-card`.
