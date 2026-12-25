## Why

A focused or working message box throws an accent glow on all sides, which runs into the keyboard beneath it.

## What Changes

As in `design/boards/composer-glow`, direction B:
- The glow is replaced by a faint neutral shadow that falls upwards only.
- Focus is shown by an accent rim.
- The round accent buttons, Send and +, lose their glow too.

## Capabilities

### Modified Capabilities
- `ui-consistency`: the message box's surface.

## Impact

`PiComposerParts.kt`, `PiMaterial.kt`, `PiAccentOrb.kt`; every message box and round accent button.
