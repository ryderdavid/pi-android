# Proposal

## Why

The tab bar is a strip of its own colour with a line on top. The message box above it already separates what scrolls from the tabs, so the strip is one edge too many. Trying the page's colour showed a second thing on Research: its dots stand still while the text slides over them.

Ryder compared four versions on the board `tab-bar-ground` and chose "No line, dots scroll" (revision 8, direction c, 2027-01-02).

## What Changes

- The tab bar has the page's colour and no line, on every tab. Unfolded, the tabs at the side do the same.
- On Research the dots move with the list and with an answer, and fade out with them behind the header and the message box. There are none where nothing scrolls: under the message box and behind the tabs.
- On the empty page of Research the dots stay where they are and fade at the same edges.

## Capabilities

### Modified Capabilities

- `app-tabs`: what the tabs stand on.
- `research`: the dots belong to what scrolls. This reverses "the dots stand still".

## Impact

`PiTabBar.kt`, `PiDotPaper.kt`, the fades in `PiMaterial.kt` and `PiFloatingPage.kt`, `ChatScreen.kt`, `ResearchScreen.kt`, the mockup kit's tab bar. No data, protocol or settings change.
