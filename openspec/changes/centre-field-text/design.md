# Design

## Component inventory

- `PiTextField` (`ui/components`): already used by the cards; corrected in place. No new parts.

## Decisions

- **D1: fix the shared field, not the plan card.** Other growing fields have the same fault.
- **D2: decide by room, not by a new parameter.** If the minimum height minus the padding is less than two lines of the field's text style, the text is centred. This follows the text size setting. Once the text is taller than the minimum, centred and top are the same place, so nothing jumps while typing.
- **D3: move the text area as a whole.** Placeholder and input keep a common top edge, so the cursor stays on the first line of a placeholder that wraps.
