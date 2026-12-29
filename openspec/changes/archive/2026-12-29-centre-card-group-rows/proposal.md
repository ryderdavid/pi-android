# Proposal

## Why

In the folder picker, one-line project names and "Add folder" sit near the top of their rows (pia-98n, owner screenshot 2026-12-29). The rows have a 52 dp minimum height, and `PiCardGroupRow` lays its content out from the top.

## What Changes

- `PiCardGroupRow` centres its content vertically when the row is taller than the content.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `ui-consistency`: rows of a card group keep their content centred.

## Impact

`PiCardGroup.kt`. Rows without a minimum height look the same as before.
