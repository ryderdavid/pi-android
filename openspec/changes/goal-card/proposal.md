## Why

A goal keeps Pi working for an hour or more, often while the owner is elsewhere. The phone shows it as the extension's terminal line: cut off, and opened into a sheet with arrow keys and Tab. What a check found, whether Pi needs the owner, and how to change or stop the goal are not visible.

## What Changes

- A line above the message box shows the goal, how long it has run and how the last check went. It says when the goal needs the owner
- Tapping it opens a sheet with the whole goal, the last check's reason, checks, cost and time, and Edit and Stop
- The goal's messages in the chat are cards: set, not met yet, near a limit, paused, stopped, met. A paused goal offers Carry on and Stop
- `/goal` without text opens the sheet, or a form for a new goal with a cost and a time limit
- The host answers `goal.get`, for a goal that was set further back than the part of the chat the phone has loaded

## Capabilities

### New Capabilities

- `goal-card`: how a goal is shown, set, changed and stopped on the phone

### Modified Capabilities

None.

## Impact

The app's dock, transcript blocks and `/goal` handling, and one read-only command in the SDK host. The `pi-goal-loop` extension is not changed. Approved board: `design/boards/goal-card`.
