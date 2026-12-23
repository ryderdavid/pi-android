# Design

## Source of the flag

`PiEngineSession.state` is set to `Busy` or `Ready` from the snapshot's `isStreaming` on attach, and from every `agent_start` / `agent_end` / `agent_settled` after it. It is read at the moment the rebuilt transcript is swapped in, under `transcriptLock`. A turn that ends while the page is being fetched has already set `Ready`, or its event is folded into the new transcript right after the swap. Passing the snapshot's value along instead would leave a finished turn running for ever.

`HostState.isStreaming` was not used: `state` events are debounced, so it lags behind `agent_start`.

Only attaching carries the turn over. A new, switched, forked or rewound session starts idle, so those paths keep the old behaviour and cannot inherit a stale `Busy` from the session that was left.

## Steps abandoned by an earlier crash

While a turn runs, rows without a result are shown as running. A call with a later prompt after it cannot be running: pi delivers prompts, including steering, only once the calls before them have ended. The reducer closes those when it rebuilds or prepends history.

## Known limit

Events that arrive while the page is being projected are still dropped with the old transcript (see `seedHistory`). This window is unchanged. If a step ends exactly in it, its card stays open until the turn ends.
