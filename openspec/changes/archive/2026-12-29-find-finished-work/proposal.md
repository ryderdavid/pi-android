# Find finished work by itself

## Why

Work was listed under Ready to build only if its chat ran a command. Two nearly finished efforts did not, so the owner saw no card at all and took it for a fault (2026-12-28).

## What Changes

- The Mac finds work that is in no build from Git and the plans, with no command needed

Keeping the card and listing what is not on main are keep-builds-card, which landed while this was made; its version is used.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-line`: adds Found work. Builds on show-builds-in-line, send-ready-builds and keep-builds-card.

## Out of Scope

- Projects that have never recorded a build
- Judging finished work by anything but Git and its plan

## Impact

The Mac daemon and the Builds card. `ready` still works.
