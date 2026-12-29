# Proposal

## Why

"Note for Pi (optional)" in the plan card sits near the top of its box (owner screenshot). `PiTextField` places the text of every field that can grow at the top, also when the box is only one line tall.

## What Changes

- `PiTextField` centres its text vertically when its minimum height has no room for a second line. Taller writing boxes still start at the top.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `ui-consistency`: text in a one-line-tall field is centred.

## Impact

`PiTextField.kt`, and with it every growing field of one line's height, such as the notes in the plan and sign-off cards.
