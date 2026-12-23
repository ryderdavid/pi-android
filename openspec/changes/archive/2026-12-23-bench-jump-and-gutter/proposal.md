## Why

The What's next list names specs with open tasks but not the chat that was working on them, so picking one up means searching the drawer. On the folded phone the bench's bar also takes a tenth of the screen above the composer for something the owner only glances at. Both were requested and chosen on `design/boards/live-bench-jump`.

## What Changes

- Each spec in the What's next list gets a button. It jumps to the last unarchived chat that worked on the spec, which the row names, or starts a new chat with a draft when there is none.
- On a narrow screen the bench is summed up as pills in the status strip below the composer, drawn by the same component as extension statuses. The bar above the composer stays for the collapsed bench on a wide screen.
- `beads: enabled` is no longer shown in the strip, since it says nothing. Other Beads states still are.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `live-bench`: jump and new chat buttons; the narrow summary moves to the status strip.

## Impact

- `pi-remote-daemon`: `src/spec-chats.ts` and a read-only route. Needs a daemon release.
- App: `studio/bench/`, `ExtensionPanels.kt`, `ChatScreen.kt`, `StudioApi.kt`. Needs an app build.
- Out of scope: buttons on ready issues, opening an archived chat from the list.
