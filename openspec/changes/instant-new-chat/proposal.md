# Proposal

## Why

Tapping New chat leaves the old conversation on screen until a session has been opened on the Mac and the phone has reconnected to it. In the owner's log of 2026-12-21 the reconnect alone took about 0.75 s. An empty chat needs nothing from the Mac, so there is no reason to wait before showing it.

## What Changes

- A new chat appears as soon as it is requested; the session opens behind it.
- Messages, commands and session settings used before the session is ready are held and delivered to the new session, never to the previous one.
- If the session cannot be opened, the previous chat returns and unsent text and images go back to the composer.

## Capabilities

### New Capabilities

- `new-chat`: What the owner sees and can do while a new session opens.

### Modified Capabilities

None.

## Impact

Android only: the view model's new-session paths, `StudioSessionSteps.kt` and `ChatScreen.kt`. No daemon, host or protocol change. Keeping a spare session process warm on the Mac is left out; it would shorten the hidden wait, not the visible one.
