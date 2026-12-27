## Why

The mic in the assistant's message box uses Send's raised style with a grey surface colour, so it looks like a metal bubble. And Send in the main chat has no name of its own, only a label on its action, so an app that looks for a button called "Send" can miss it.

## What Changes

As in `design/boards/assistant-voice-key`, direction A:
- The mic rests on the same flat disc as Send with nothing to send. It takes the accent only while it listens.
- The voice strip ends in a cross on the same disc. It had a square like the button below it, but it drops what was said, while the button sends it.
- Send and Stop carry their name themselves in every message box.

## Capabilities

### Modified Capabilities
- `ui-consistency`: round buttons beside a message box, and their names.

## Out of Scope

- Spaces, Feed and live card controls in the assistant's chat.

## Impact

`PiComposerParts.kt`, `VoiceParts.kt`, and the screens that named the buttons themselves. No daemon change.
