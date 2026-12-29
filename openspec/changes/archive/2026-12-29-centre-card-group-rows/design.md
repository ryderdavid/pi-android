# Design

## Component inventory

- `PiCardGroupRow` (`ui/components`): already used by the picker; corrected in place. No new parts.

## Decisions

- **D1: fix the shared row, not the picker.** `Arrangement.Center` in both of the row's columns. It has no effect when the content fills the row, so other screens do not change, and the next row with a minimum height is right too.
