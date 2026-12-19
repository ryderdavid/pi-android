# Proposal

## Why

Each Studio daemon release is rolled out next to the running daemon so live sessions are not cut off. The new daemon relays old session IDs to the previous one, and the previous one keeps running until the next logout. After a week of releases, nine daemons are running on the Mac (ports 4173 to 4181), each relaying to the one before. Old sessions keep running old code, every reconnect walks the chain, and nothing ever retires.

## What Changes

- Add a rollout process: one script that builds and starts the new daemon release next to the running one, verifies it, moves the tailnet listener to it, then moves every open session onto it as soon as that session is idle.
- A session is idle when no turn is running or queued, no terminal is open in it, and no frames have moved for a short quiet period. A busy session is never moved; it moves when it next becomes idle.
- Moving a session keeps its session ID and conversation file. The previous daemon freezes the session, confirms it is idle, and stops its process; the new daemon starts a process on the same conversation file under the same ID. A prompt sent during the move is held and delivered after it, not lost.
- The phone reconnects to the moved session automatically on the same ID and shows the conversation unchanged, with no error.
- A previous daemon that holds no sessions and relays nothing exits and its temporary job is removed, so the chain collapses to one daemon. The LaunchAgent is pointed at the new release for the next login.
- Older daemons that predate this change cannot hand sessions over. The first rollout with this change leaves them relaying as today and lists them for one owner-approved retirement.

## Capabilities

### New Capabilities

- `studio-daemon-rollout`: Upgrading the Mac Studio daemon and moving open sessions onto the new release without interrupting work.

### Modified Capabilities

None. Builds on the live-session tracking added by `list-all-studio-projects-in-sessions` (D6, D7), which is a prerequisite.

## Impact

Daemon: a handover protocol between consecutive daemons, idle detection, session start on an existing file with a given ID, self-retirement. Scripts: a `rollout.sh` that replaces the hand-run rolling steps in `docs/pi-studio.md`. App: reconnect on a "moved" close without surfacing an error. No change to conversations, models or project files. Depends on `list-all-studio-projects-in-sessions` tasks 3.1 to 3.3.
