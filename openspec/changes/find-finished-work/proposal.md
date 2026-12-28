# Find finished work by itself

## Why

Work was listed under Ready to build only if its chat ran a command. Two nearly finished efforts did not, so the owner saw no card at all and took it for a fault (2026-12-28).

## What Changes

- The Mac finds work that is in no build from Git and the plans, with no command needed
- Work that is not finished is listed too, as still being worked on, without a tick
- The Builds card stays when there is nothing to build, and says what went out last

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-line`: adds Found work, Unfinished work and Nothing to build. Builds on show-builds-in-line and send-ready-builds. The card no longer disappears.

## Out of Scope

- Projects that have never recorded a build
- Judging finished work by anything but Git and its plan

## Impact

The Mac daemon and the Builds card. `ready` still works.
