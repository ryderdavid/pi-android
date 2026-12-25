## Why

On 25 December 2026 one unanswered macOS privacy prompt from a nightly Python job blocked every program that had to be checked for access to an external drive, including two Pi daemons and the local model server. Prompts keep returning because each runtime (Node, Homebrew Python, bash) is approved separately, and an upgrade makes it a new program to macOS.

Studio Launcher (`~/Code/studio-launcher`) is one signed app with Full Disk Access. macOS attributes the file access of a job it starts to the launcher. The Mac's other background jobs already use it. The Pi daemons, which start every chat's tools, do not.

## What Changes

- `rollout.ts deploy` starts the new daemon through Studio Launcher when it is installed, and directly as before when it is not.
- `rollout.ts` finds the daemon behind the launcher, so status, the link to the previous daemon and retirement keep working with either kind.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `studio-daemon-rollout`: daemons start through the launcher.

## Impact

- `pi-remote-daemon/src/rollout.ts`, `scripts/rollout.ts` and their tests; `docs/pi-studio.md`
- No app or protocol change. Running daemons are not restarted; the next rollout is the first to use the launcher.
