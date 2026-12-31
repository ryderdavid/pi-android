## Decisions

- **D1. The fades are painted with the page, not the content masked.** The mock takes the content away with a mask. In the app that would need a layer of its own for each list. The fades already lie over the content in the page's colour; painted with the dotted page instead, each pixel comes out the same: content × (1 − a) + page × a. So there is no extra layer and nothing new per frame.
- **D2. One tile.** The dots are a small picture of the page with one dot, repeated by the graphics chip: one rectangle instead of about a thousand circles. The spacing is 22 dp rounded to whole pixels, or the dots would differ from each other.
- **D3. The dots belong to the window.** Every part that draws them asks where it is in the window and starts the pattern there. So a page, its fades and both panes show one grid, and it does not move when a pane or the keyboard does. As in the mock: equal margins left and right, the first row half a gap from the top.
- **D4. A place says that it lies on dot paper** (`LocalDotPaper`). The shared chat and page draw it only then. Colours other than the page's stay flat, such as the fade of a sheet.
- **D5. Values** are those of the canvas: radius 1 dp, `outlineVariant` over the page.

## Component inventory

`PiFloatingPage`, `PiEdgeScrim`, `PiDockScrim`, `PiChatEdge`: extended, not copied. The canvas of `BoardViewer` had dots of its own, which become the shared `PiDotPaper`. Nothing else is new.
