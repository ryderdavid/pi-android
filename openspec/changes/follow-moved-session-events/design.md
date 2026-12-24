## Evidence

On 2026-12-24 roll56 went live at 08:32:37. The affected chat ran the rollout and finished its reply at 08:33:57. Once idle it moved: its new host process started at 08:34:19. The owner's next message arrived at 08:34:57 and Pi worked on it until 08:35:44, while the owner's 08:35 screenshot shows the sent message and no activity.

## Decisions

### D1. `host.ready` starts the counters again
`host.ready` is always the first event of a host process. `PiHostClient` takes its `seq` and `epoch` as they are instead of comparing them. After a resync the transport writes the snapshot's `ready` line into the stream before it reconnects, as it already does when a new app process attaches. Writing it into the stream, rather than calling a reset, keeps it in order with lines from the old process that are still unread.

### D2. The resync state replaces the stored one
`HostStateStore` keeps the newest state by `(epoch, seq)`, which means nothing across processes. A state read for a resync replaces it. A state read by `refresh()`, where the process is the same, is still compared.

### D3. Positions belong to a process
Each daemon `Session` has a random `host` value, sent in `caught_up` and in the history reply. The phone returns it as `host` when it reconnects. A different value means `resync_required`. Without it the daemon only checks that the number fits its buffer, which a phone that slept through the move can pass by accident. A relaying daemon passes it on. Missing values keep the old behaviour, so versions can be mixed.
