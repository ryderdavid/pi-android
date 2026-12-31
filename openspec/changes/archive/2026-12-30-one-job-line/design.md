## Spec

Board `jobs-line-soft-fade`, revision 8, direction `a`. Screens running, failed, list, job-mark, chat-images, assistant-images, images, images-dark, images-narrow.

## Component inventory

`PiCard`, `PiQuietPill` (+N), `PiCardGroupRow` (recent jobs), `PiSheet`, `StudioCanvasHeader`, `piFloatingCapsule` (Clear and the cross), `piScrollEdgeFade`, `PiSpinner`, `PiEdgeScrim` and `PiDockScrim`. New in `ui/components`: `PiChatMark`, taken out of `A2uiRoutineMark`, which now uses it. Gone: `PiDockWords`.

## Decisions

**D1. The line shows the newest job that runs, else the newest result.** Only that one decides on the warning colour. `+N` counts the others the package still has lines for.

**D2. Recent jobs come from `jobsLoad` without an id** (the package answers with six). Lines that it does not name are added, so that `+N` never promises more than the page has.

**D3. The quiet note is made from `job.ended`'s details**, which old chats have too. A tap loads that id. A job that is gone from the Mac shows what the note says. Pi still gets the whole text.

**D4. The fade ends at the first thing as wide as the page**: the lowest card above the attachments, else the box. A dock without anything above its box fades behind the box. `PiDockScrim` does this sum for all; `PiFloatingPage` learns the box's place from an alignment line in the same frame.

**D5. The assistant's images are drawn from what the Mac stored**, so until then their square has a spinner. One that failed is the wide card with its reason and retry.
