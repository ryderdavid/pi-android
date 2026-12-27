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

### D5. The same buttons for the personal agent: held
Nothing is built for it before the owner has chosen a service. What each allows, read in the source of Rakazo 0.41.0 and Hermes 1.1.1 on 26 December 2026. On the owner's Rakazo only the list and the history were called, with the daemon's present sign-in; running and changing were not tried.

| | Rakazo (`/rpc`) | Hermes (`/api/jobs`) |
|---|---|---|
| Check now | `routines/testRun` starts a run and leaves the schedule alone; a `clientNonce` makes a repeated press safe | `POST …/run`; also switches a paused job on |
| Change | `routines/update`: name, prompt, times, end, on or off, watch | `PATCH`: name, prompt, schedule, repeat, on or off, time zone |
| Pause | `routines/update` with `active` | `POST …/pause`, `…/resume` |
| Past checks | `routines/history`: time, state, error, and the message if there was one | the dashboard has `/api/cron/jobs/{id}/runs`; not found in the `/api/jobs` interface |

So Rakazo lets the app do all three. Two limits for the later card: a quiet check leaves no finding in the history, so it can say when he looked but not what he saw; and there is no stored number, so no price line as in `Watching`. In both services "Change" can stay a sentence to the agent, who has the tool for it.

The parts would go into the connector contract of `add-agent-connectors` as an optional `routines`, so that the app needs no knowledge of the service.
