## Why

On build 130 the owner saw the list in Coding end behind an opaque block above the entry field, and break off at a hard edge below the filters, where every chat passes softly behind its controls. Changes, Team, Feed and Artifacts have edges of their own too. There was no shared part for this, so each page drew its own.

## What Changes

- One shared page with floating parts at the top and at the bottom. What scrolls passes behind them and fades out, as in the chats.
- Sessions, Changes, Team, Feed and Artifacts use it. Their filters are one shared row that reaches the edges of the screen, and their round buttons are the same.
- The guard against things drawn by hand counts scrims as well.
- Unfolded, the pages in the list's place are told its width, so that Changes does not try to show two parts in it.

## Capabilities

### Modified Capabilities
- `ui-consistency`: scrolling behind floating parts.

## Impact

New `ui/components/PiFloatingPage.kt` and `PiFilterRow.kt`; `PiTopBar`; `SessionsScreen.kt`, `ChangesPane.kt`, `ChangeDetailPane.kt`, `studio/team`, `studio/feed`, `studio/made`; `tools/check-ui-consistency.mjs`. The entry field itself is being rebuilt in another change (`start-bar`) and is only given its place here.
