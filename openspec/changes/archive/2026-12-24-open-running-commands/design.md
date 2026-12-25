## Context

pi writes a tool result to the session only when the call ends. Until then its output exists only as `tool_execution_update` events, which a client that attaches later never receives.

## Decisions

- **D1: The host keeps the running calls.** `RunningTools` holds the last partial result per top-level call, from `tool_execution_start` to `_end`, and is cleared when a session is bound or the agent ends. Partial results are cumulative and already capped by pi, so only the latest is kept. Nested calls (`parentToolCallId`) are not rows and are left out.
- **D2: Sent with history, not with state.** The newest page of `session.entries` and a snapshot with messages carry `runningTools`. Routine `state` pushes do not, because they are frequent and output can be 50 KB.
- **D3: The reducer restores it before the rows are published.** It only fills a row that is still pending, and never replaces longer output. An older host sends no field and behaves as before.
- **D4: The shell card always opens.** Its body starts with the whole command when the header had to shorten it, limited to 12 lines until "Show whole command" is tapped. A pending call with no output says "No output yet".
- **D5: sideload28 is no longer built, but its runtime code stays.** Built-in Termux works only under target 28, so it cannot be used in new builds. Removing that code is a separate decision. `-Ppi.targetSdk=28` still works by hand.

## Risks

A call that ends between the host's reply and the rebuild keeps its row pending until the turn ends. That race exists today (pia-2x0) and is not made worse.
