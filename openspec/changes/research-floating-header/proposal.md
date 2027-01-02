# Proposal

## Why
Feed and Artifacts got a floating pill as header (build 174). The owner asked for a similar treatment of Research, and chose the version that counts new answers (2027-01-01).

## What Changes
- The list of questions has the same pill: the mark, "Research", and a line while questions are being looked up. Search stays beside it. The list passes behind it under the fade of the chats, dots included.
- The mark counts answers he has not opened. Their rows have a small dot. At none the icon of the tab stands there.

## Capabilities
### Modified Capabilities
- `research`: header of the list, new answers.

## Impact
`ResearchScreen.kt`, `ResearchStore.kt`, `ResearchLogic.kt`, `PiPlacePill.kt`. Nothing on the Mac. Open questions already have the header of a chat.
