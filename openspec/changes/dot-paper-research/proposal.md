## Why

The owner wanted a little texture on the page of Research, very fine, as if its ceramic were etched. Of four drafts he chose the dots he knows from the canvas behind his design boards: "Dot paper everywhere" (31 December 2026). The spec is the board `research-etched`, revision 4, direction `c`, with its sliders at 1.

## What Changes

- The page of Research shows dot paper: behind the list, the answers and the empty page, light and dark, folded and unfolded.
- The dots stand still while the content moves over them. They run on behind the header, the message box and the system's bars, where the content fades out as before.
- The canvas behind design boards draws its dots with the same part. It looks as it did.
- Cards, buttons, message box and tabs stay smooth. No other place changes.

## Capabilities

### Modified Capabilities
- `research`: what its page looks like.

## Impact

New `PiDotPaper.kt`. `PiFloatingPage.kt`, `PiMaterial.kt` (the fades), `ChatScreen.kt`, `ResearchScreen.kt`, `BoardViewer.kt`. Goldens of Research.
