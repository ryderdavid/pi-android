# Proposal

## Why

`pi-design-boards` (planned in `~/Code/pi-studio-extensions`, change `add-design-boards`) lets Pi draw several screens and directions as files in a project. Pi Studio needs a way to look at them: today it can only open one HTML canvas at a time, with no overview, comments, versions or adjustments.

## What Changes

- A `board` block in an answer shows a native card with the board's screens. Opening it shows the whole board, which pans and zooms.
- The owner can switch direction and revision, comment on any element, adjust the values Pi exposed, change text, and open a screen as a live page.
- Feedback goes back as one message that names each element, after the owner taps Send.
- Idea mode points design requests at boards when the tool is available, and keeps `sketch` for rough layouts.

Out of scope: drag and resize, on-phone editing of board files, and boards in the phone's own engine.

## Capabilities

### New Capabilities
- `design-board-viewer`: showing a board, moving around it, and sending feedback.

### Modified Capabilities

None.

## Impact

- App: one new pi-ui block and a viewer under `app/pi/studio/board`. It reads files through the existing workspace file API, so there is no new endpoint.
- Daemon: prompt text only.
- Older app builds show the block as "Could not draw this" with its source.
