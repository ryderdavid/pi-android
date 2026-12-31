## Decisions

- **D1.** The list says that it does not lie on dot paper while it stands beside the chat (`LocalDotPaper`), so its page and its fades are plain together. Folded, list and chat are one page after the other and look alike. The grid of the chat still belongs to the window and does not move with the handle.
- **D2.** The rail draws its ground from below the status bar, with the shared fade over 40 dp. Its line does the same. Behind it is the page. Tabs that are not chosen have no ground of their own any more; it had the colour of the bar.

- **D3.** Holding Coding (openspec coding-recent) opens its menu to the right of the tabs when they stand at the side (`PiMenuPlacement.Side`): above the tab it had room for two and a half of its five sessions and lay over the other tabs.

## Component inventory

`LocalDotPaper`, `PiEdgeScrim`, `PiPaneDivider`. Nothing new.
