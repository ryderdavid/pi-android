## Decisions

- D1 The daemon says who drives: `driving` is the run whose last tool acted on or looked at his screen (`browser_*`, `computer_*`, `open_path`, `launch_app`). It stays while that run works, while something waits for the owner (up to 30 minutes), and otherwise for 3 minutes after the last such tool, because he often ends with a question about what is on the screen.
- D2 The panel stands in the box at the bottom, above the message box. The conversation already keeps clear of that box, so nothing is covered and no row changes its height.
- D3 It is the same screen and state as the full one, view-only, and never wakes the computer: it sleeps when he is not using it. A touch opens the full screen and never reaches his.
- D4 Closed by the owner, it stays closed until he has stopped driving. It is hidden while the keyboard is open, on a phone on its side, and under the page or the full screen, and then loads nothing.
- D7 The panel does not depend on the chat's own connection to the Mac: the picture comes straight from Rakazo, and a short interruption must not make it flicker.
- D5 If the picture does not come, the panel leaves without a word. The full screen explains.
- D6 The line in his instructions is part of the section the daemon keeps (`CARDS_VERSION` 3).

## Component inventory

| Element | Built from |
|---|---|
| Panel | `piInteractiveSurface` with `PiShapes.card`, as the rows of the agent's page |
| Live dot, caption | `PiType.caption`, `PiTheme.palette.success` |
| Close | `PiIconSquareButton` with `PiIcons.Close` |
| Picture | the page's WebView of `agent-live-view` |
