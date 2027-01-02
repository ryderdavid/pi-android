# Design

Spec: board `tab-bar-ground`, revision 8, direction c (`parity.json`).

## D1. The dots are a layer under what scrolls

`PiScrollingPaper(list)` stands under a `LazyColumn` and draws the tile that the canvas of design boards has too (`PiDotPaper.drawPaper`). A lazy list does not know how far it has been scrolled, so `PaperTravel` follows its rows and keeps their places as numbers, because the list moves the row objects it has given out: the first row that is there in this frame and was there in the last one says how far everything moved. That covers a finger, a fling, a jump to the end and an answer that grows. When no row is left from before, the dots stay where they are; nobody can see that.

It reads the list's layout while drawing and never while composing, so scrolling composes nothing. It is a layer of its own, so only the dots are drawn again. One shader is made per theme, and none per frame.

The chat's `TailGlide` moves its list only while drawing. The dots get the same shift.

## D2. Page and fades are plain

`piPage` drew the dots on the page and again in every fade, so that the fades could not be seen. With D1 the fades have to cover the dots as they cover the rows. `piPage` and its second shader go away; pages are `background`, fades are `piFade`.

## D3. The tabs

`PiTabBar` and `PiTabRail` take `colorScheme.background`, without `PiDivider` and without the side's edge. The tabs stay where they were: the bar keeps the 1 dp that the line had.

## Component inventory

`PiTabBar`, `PiTabRail`, `PiDotPaper`, `PiFloatingPage`, `PiChatEdge`, `PiDockScrim`, `PiEdgeScrim`. New: `PiScrollingPaper`, in `ui/components`.

## Not changed

Beside an answer the list stays plain, and the line between the two stays, because it is dragged to resize.
