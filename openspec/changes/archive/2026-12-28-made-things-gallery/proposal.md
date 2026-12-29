## Why

What the assistant makes is found only by scrolling back to where it came up, and not at all after his conversation was cleared. The owner chose the look on `design/boards/made-things-gallery`.

## What Changes

- A round button at the top right of the assistant's chat opens a gallery of the spaces, reports and cards made for the owner. Unfolded, it stands beside the chat.
- Rounded square previews show the thing itself, each with a name of one to three words.
- Filters for type, time and who made it; sorting, grouping, search; pin, rename, archive, and a way to where it came up.

## Capabilities

### New Capabilities

- `made-things`: the gallery and what is in it.

### Modified Capabilities

- (none)

## Impact

- `pi-remote-daemon/src/made.ts` and its routes, `StudioApi.kt`, new `app/studio/made`, the header of `AgentScreen.kt`
- Needs a daemon release and a new build of the app; both wait for the owner. With an older daemon the button is not there.
- No change to `pi-spaces` or to what the assistant is told.
