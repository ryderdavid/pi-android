# Proposal

## Why

Reopening the app while the Mac session is working shows the running step as finished with an error. On 2026-12-22 the Fold8 reattached at 20:37:29 during a command that ran from 20:27:19 to 20:38:46: the card read "Completed 1 steps · 1 non-zero", the composer offered no stop button, and the owner's messages looked unanswered.

The app rebuilds the conversation from saved entries when it attaches. The rebuilt transcript always starts as "no turn running", and a step without a result outside a turn is shown as failed. That was right when pi ran inside the app and died with it. A session on the Mac outlives the connection.

## What Changes

- Attaching to a session whose turn is running keeps that turn running: the open step shows as running, and stop, steer and follow-up are offered.
- A step that never got its result and that a later prompt has passed is still shown as ended without a result, also while a turn runs.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `session-switching`: what a returning owner sees when the session is still working.

## Impact

App and `:protocol` only. The Mac already reports `isStreaming` when a client attaches; no daemon or host change. `scripts/idea-lab.ts` gains a slow command for the live test.
