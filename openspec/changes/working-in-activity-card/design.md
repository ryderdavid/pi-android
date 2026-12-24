## Decisions

### D1. The last card carries the state
While a turn runs, `ActivityGroupProjector` marks the last row's group as running when nothing in it is, with the step kind `Waiting`. The height rule is already shared by running and settled cards, so the change never moves the list.

### D2. A separate last item when there is no card
After the owner's message or a finished paragraph there is no group. The card is then its own list item after the rows, not a row: search, unread counts and the saved reading position are computed from rows and must not see something that disappears.

### D3. When it appears
At once, except after a paragraph or an error, where it waits half a second: a reply's last paragraph ends a moment before the turn does, and the card would flash.

### D4. Thinking
A lone thinking block at the end of a running turn is drawn as a one-step card, under the key the card has once a tool follows. It keeps its own box when the owner has thinking open by default, and once the turn has moved past it.

### D5. The timer
Counted on the phone from when the wait began, shown from 10 seconds. The host's clock is not used, so reopening a chat restarts it.
