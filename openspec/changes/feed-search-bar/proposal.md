# Proposal

## Why

Every page has a message box above the tabs except Feed, which has nothing there and no way to find an item again. The owner wants a search bar in that exact spot, in the same design, with the list fading away behind it as on the other pages (2026-12-31).

He also found that Send in the box for a new chat cannot be found by name: it is called "Start a new chat", while an open chat's is called "Send".

## What Changes

- Feed has a search bar where the other pages have their message box. It finds items by their words, within the chosen filter.
- The Send button of the new-chat bar is named "Send".

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `feed`: a search bar at the bottom.
- `sessions-bottom-dock`: the new-chat bar's Send has the name of every other Send.

## Impact

`AgentScreen.kt`, `FeedView.kt`, `FeedModel.kt`, `StartBar.kt`. Nothing on the Mac.
