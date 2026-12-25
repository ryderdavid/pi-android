## Decisions

- D1 The daemon says who drives: `driving` is the run whose last tool acted on or looked at his screen (`browser_*`, `computer_*`, `open_path`, `launch_app`). It stays while that run works, while something waits for the owner (up to 30 minutes), and otherwise for 3 minutes after the last such tool, because he often ends with a question about what is on the screen.
- D2 The row stands in the box at the bottom, above the message box. The conversation already keeps clear of that box, so nothing is covered.
- D3 It is the same screen and state as the full one, view-only, and never wakes the computer or keeps it awake. A touch folds, unfolds or opens; it never reaches his screen.
- D4 Folded is the start, each time he begins to use his screen (the owner, 25 December 2026: small, like the thinking indicator, over the composer). Folded it takes so little room that it needs no way to close it. It folds while the keyboard is open. On a phone on its side a touch opens the full screen instead. Under the page or the full screen it is gone and loads nothing.
- D7 The row does not depend on the chat's own connection to the Mac: the picture comes straight from Rakazo, and a short interruption must not make it flicker.
- D8 One layout holds row and picture, and the picture always has its unfolded size; folded it is drawn small. So folding loads nothing again. A web page that changes its size was seen to be zoomed and cut.
- D5 If the picture does not come, the row leaves without a word. The full screen explains.
- D6 The line in his instructions is part of the section the daemon keeps (`CARDS_VERSION` 3).

## Component inventory

| Element | Built from |
|---|---|
| Row | the "Working…" card of the main chat: `ACTIVITY_CARD_SHAPE`, `ActivityStatusEmblem` and its pulse, now shared |
| Fold arrow | `PiIcons.ChevronRight`, turned as in `ActivityGroupBlock` |
| Picture | the page's WebView of `agent-live-view` |
