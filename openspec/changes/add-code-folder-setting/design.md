## Context

Moving the code to another drive broke session opening, and fixing it meant editing config and session files by hand on the computer.

## Decisions

- Keep previous folders as aliases instead of rewriting saved sessions, so history files stay untouched
- Require confirmation because the code folder limits which files the phone can reach
- Accept only an existing folder in the home folder or on a mounted drive, never a whole drive or the home folder itself
- Apply the change without restarting the daemon, as the Scratch folder setting does

## Live changes and compatibility

Use authenticated GET/POST control/code. Require the displayed root and explicit confirmation. Validate canonical paths, including the mounted volume boundary and configured Scratch subfolder. Atomically replace a private settings file in agentDir before publishing the new root; leave deployment credentials untouched. Report validation failures separately from conflicts and storage errors.

Refuse changes during running turns, terminals, or frozen handovers on this daemon. Previous daemons and their migration are out of scope. On success retire idle local hosts and reconnect to Scratch; prevent stale opens. Older servers without the route still support Scratch.

List exact historical paths alongside current projects, including validated worktrees. Match by full path only, never basename or filesystem access through an alias. Use the SDK cwd override for Studio file opens. Preserve existing session-directory, checkout and Scratch checks.

## Verification

- When the owner opens Studio settings while connected, verify the current folder path is shown
- When the owner enters a valid folder and confirms, verify the project list reflects the new folder without a restart
- When the owner enters a missing folder, a drive root or the home folder, verify the setting stays unchanged and the app explains why
- When the owner opens a session saved under an earlier path, verify it opens in the matching project
