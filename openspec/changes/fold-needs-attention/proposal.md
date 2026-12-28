## Why

The owner can fold Pinned at the top of Sessions but not Needs attention, which takes most of the screen when several chats wait. Folded, it should still say what waits.

## What Changes

- Needs attention becomes a card with a header that folds it, the same as Pinned.
- Folded, it shows its count and up to three chats on one line each, most urgent first, then "+N more".

## Capabilities

### Modified Capabilities
- `chat-attention`: the section on top of the drawer can be folded into a summary.

## Out of Scope

- Remembering folds after the app restarts. Pinned doesn't either.

## Impact

`SessionsAttentionUi.kt`, `PinnedSessionsCard.kt` (its frame moves to a shared `DrawerFoldCard.kt`), `SessionGroups.kt` and `SessionsScreen.kt`. No daemon change.
