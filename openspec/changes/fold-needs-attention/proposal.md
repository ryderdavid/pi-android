## Why

The owner can fold Pinned at the top of Sessions but not Needs attention, which takes most of the screen when several chats wait. Folded, it should still hint at what waits.

## What Changes

- Needs attention becomes a card with a header that folds it, the same as Pinned.
- Folded, only the header is left. It shows the count and the most recent chat: its title and status pill. (A three-line summary was built first; the owner wanted it to fold entirely.)

## Capabilities

### Modified Capabilities
- `chat-attention`: the section on top of the drawer can be folded into its header.

## Out of Scope

- Remembering folds after the app restarts. Pinned doesn't either.

## Impact

`SessionsAttentionUi.kt`, `PinnedSessionsCard.kt` (its frame moves to a shared `DrawerFoldCard.kt`), `SessionGroups.kt` and `SessionsScreen.kt`. No daemon change.
