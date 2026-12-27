## Decisions

### D1. Check now
`routineSet` with `run`, without a turn started by the app. The card says "Checking now", or that it waits until Pi is free, from `view.checking`, and reads the routine again every few seconds until that is over: a check that fails reports nothing. Afterwards it says when it was checked last, because a check without a change leaves nothing in the chat.

### D2. Change
Sends `routine.change`, a request to the agent. It is drawn only when the card carries the action.

### D3. Past checks
Folded. Unfolded in the card: the last checks with time, value and what was found; a changed one stands out, a failed one says so. They come from `routineLoad`, so an old card shows the present list.

### D4. Which buttons
Check now and Change are full buttons side by side, because they are what the owner comes back for. Pause, Stop and Past checks are text. The offer of a change stays the only filled button.

## Component inventory

`PiSecondaryButton`, `PiTextAction`, `PiSpinner`, `PiType`. Nothing new is drawn.
