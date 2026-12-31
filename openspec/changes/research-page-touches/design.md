## Decisions

- **D1.** The list says that it does not lie on dot paper (`LocalDotPaper`), so its page and its fades are plain together. The grid of the chat beside it still belongs to the window and does not move with the handle.

- **D2.** The rail draws its ground from below the status bar, with the shared fade over 40 dp. Its line does the same. Behind it is the page. Tabs that are not chosen have no ground of their own any more; it had the colour of the bar.

## Component inventory

`LocalDotPaper`, `PiEdgeScrim`, `PiPaneDivider`. Nothing new.
