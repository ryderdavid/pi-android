## Why
Opening the Sessions drawer with a swipe rarely works: the swipe is ignored near the edge, in the right half and on anything tappable, and nothing moves until it has travelled 64 dp in a nearly straight line. Swiping up on the folded composer only unfolds it, so the chat menu takes two swipes. Pin is buried in the menu's list although it is used more often than Export.

## What Changes
- The Sessions drawer follows the finger. A rightward swipe can start anywhere in the chat outside the system's back zone, including on cards, buttons and text and while a reply is streaming. A flick or a short pull opens it; pulling back cancels. A left swipe closes it the same way.
- Swiping up on the composer opens the chat menu whether the composer is folded or not, with a shorter swipe. Tapping the folded composer still unfolds it.
- The chat menu's Export tile becomes Pin chat / Unpin chat. Export moves into Session & Policy, next to Import. The old Pin row goes away.

## Capabilities
### New Capabilities
- `chat-gestures`: the swipes that open and close the Sessions drawer and the chat menu.
### Modified Capabilities
- `studio-session-library`: placement of Pin in the chat menu.

## Impact
Android app only: `PiRoot.kt`, `ChatScreen.kt`, `SessionsScreen.kt`, `ChatTopBar.kt`, new `SessionDrawerMotion.kt`. No host, daemon or protocol change.
