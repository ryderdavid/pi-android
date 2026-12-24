## Why

Pinned chats look like one more project folder (icon tile, guide rail, indented card), and each pinned chat is listed again under Recent or its project. On a phone cover screen the same chat can fill two of the seven visible rows.

## What Changes

- Pinned is one full-width rounded card. Its header is the card's first row; tapping it folds or unfolds the chats beneath it. No rail, no indent, no folder tile.
- A pinned chat is listed only in Pinned: it leaves Recent, its project folder and Needs attention while it is pinned, and returns when it is unpinned.
- A pinned chat that needs the owner shows its status and what it asked inside Pinned. While Pinned is folded, the header shows the most urgent status.

## Capabilities

### Modified Capabilities
- `studio-session-library`: the Pinned card, and one place per chat.
- `chat-attention`: where a pinned chat that needs attention is shown.

## Impact

`SessionsScreen.kt`, `SessionGroups.kt`, new `PinnedSessionsCard.kt`, and their tests. No daemon change. Supersedes D2 (rail and indent) and the "listed in both places" non-goal of `sessions-drawer-pinned-section`.

The agent's place in the drawer is a separate change, after the owner has chosen from the mockup.
