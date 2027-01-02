# Proposal

## Why
The filters of Feed take a row of their own, which the owner would rather read stories in (2027-01-01). Having seen them beside the title he asked for the header of the chats: a floating pill, with the page running up behind it to the top of the screen. He chose "One pill" with the unread count.

## What Changes
- Feed and Artifacts have one floating pill with a mark, the title, the status line and the filters. Feed's settings and Artifacts' order stay beside it as a round button.
- The page passes behind it under the same fade as the chats.
- Feed's filters stand side by side where they fit, else they are one drop-down. Artifacts' filters are drop-downs.
- The mark of Feed counts what he has not seen: a story is read once its headline was on the screen for a second. At none, and in Artifacts, the icon of the tab stands there.
- Feed's status line is short. The reason of a failure is in What it follows.

## Capabilities
### Modified Capabilities
- `feed`: header, filters, unread count, status line.
- `made-things`: header and filters.

## Impact
`PiFloatingPage`, new `PiPlacePill`, `AgentScreen.kt`, `FeedView.kt`, `FeedStore.kt`, `FeedFollows.kt`, `MadeScreen.kt`. Nothing on the Mac. Research's list, Team, Coding and Changes stay as they are.
