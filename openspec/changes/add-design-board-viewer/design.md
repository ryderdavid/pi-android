# Design

## Context

The file format belongs to `add-design-boards` (D1, D5 there). The viewer reads `design/boards/<slug>/board.json` and `.renders/manifest.json`, then the images and element maps of the shown revision.

## Decisions

### D1. Native board, live page on request
The board draws PNGs in Compose. A dozen WebViews would use too much memory and stutter while panning. One WebView opens only for the screen the owner chooses to use live, with the same lockdown as the A2UI canvas.

### D2. Decode for the zoom level
Images are fetched once per revision into the app's cache directory. They are decoded at the size shown and again when a zoomed screen needs detail. Bitmaps sit in a bounded cache registered with `PiMemoryTrimmer`.

### D3. Comments use the element map
A tap picks the smallest element under the point and outlines it. No page is loaded. A tap that hits nothing comments on the whole screen.

### D4. Tweaks and text need the live page
Sliders set the CSS variables declared in `board.json` on the live page. Tapping text there offers an edit. Neither changes files: both are sent as feedback and Pi makes the change.

### D5. Feedback is one ordinary message
Send uses the composer's own path, so it steers or queues like typed text. The message names the board, revision, direction, screen and element id. Unsent feedback is kept per board and revision until it is sent or cleared.

### D6. Layout
Full screen on every device. On the cover screen the tools sit at the bottom within thumb reach and the comment sheet stays above the keyboard. Unfolded, the comment list is a side panel.

### D7. Colours
Controls use Pi's theme. Screens keep their own look.

## Risks
- **Large boards on a slow link.** The card loads small images first, and each screen shows its own loading state.
- **A revision removed on the Mac.** The viewer says it is gone and offers the latest.
