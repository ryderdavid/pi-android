## Decisions

### D1. The launcher goes in front of the same command
`ProgramArguments` becomes `<launcher> <label> -- <node> <rolling.ts> <pid> <port>`. The launcher accepts this shape for `com.pi.remote-daemon.roll*` from the releases folder only and refuses anything else, so a mistake fails the health check and the rollout undoes itself.

### D2. Which process is the daemon
launchd now reports the launcher's process ID. The daemon is its child, and that child owns the port. `PreviousSessions` checks that the process it was given listens on the previous port, so it must be given the child. `daemonPid` returns the child when the job's process is the launcher, and the job's own process otherwise. Old and new daemons can be in one chain.

### D3. Without the launcher
If the app is missing the daemon starts directly, as today, and the rollout says so. A daemon with prompts is better than none.

### D4. Signals and exit
The launcher passes SIGTERM and SIGINT on, and ends with the daemon's exit code or signal, so `bootout`, `KeepAlive` and the graceful close are unchanged.

### D5. Replacing the launcher later
Daemons run for days, so a new launcher build must not take access away from launchers already running. `studio-launcher/tests/swap.py` checks this.

### D6. Not covered
Full Disk Access does not include controlling other apps with Apple Events. The launcher does not ask for that, so AppleScript that controls another app fails in chats on the new daemon. Agents used it three times in 30 days. The owner chose to leave it out.

## Component inventory

No UI.
