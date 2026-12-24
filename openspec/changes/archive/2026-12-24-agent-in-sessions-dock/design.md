## Decisions

### D1. The dock
`surfaceContainerHigh`, 24 dp top corners, a hairline and a soft upward shadow. The list runs 24 dp beneath it, so rows show behind the corners, and has as much extra bottom padding, so the last row can be fully revealed. Without an agent the controls stay on the page as before.

### D2. Size and overhang
His body is 76 dp tall in every state, on a strip of 60 dp, or 68 dp with two lines. With larger text the strip grows and he grows with it, always 8 dp above the edge. The artwork has empty margins, so his body is measured once from the idle frame's pixels when it is cut out; every pose uses that scale and ground line. Without artwork the neutral icon sits inside the strip.

### D3. States
Question, answer and failure use the status pill and two lines. An unread message shows a dot, and he waves once. Out of reach he loses his colour rather than turning transparent, because the dock's edge would show through him. The chat screen draws the same state, so it changes too.

### D4. Searching
The strip hides while there is a query or the keyboard is visible. The dock itself stays, so the search field does not change.
