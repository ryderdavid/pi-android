## Why

The `/` key of the message box types a slash but leaves the cursor in front of it, so what is typed next lands before the slash. With text already in the box, the slash goes to the start of the text instead of where the cursor is. Its command list is a small window above the message box, though there are dozens of commands.

## What Changes

- The `/` key is a pill, `/ Commands`. It opens every command in a picker that covers the message box and the screen above the keyboard, with its own search at the bottom
- A picked command is typed where the cursor is when there is text in the box; the app's own commands run and leave the text alone
- The cursor ends up behind what a key of the message box typed, also after the app changed workspace

## Capabilities

### New Capabilities

- `composer-quick-keys`: the `/`, `@` and `!` keys of the message box, the command picker, and where the cursor is afterwards

### Modified Capabilities

None.

## Impact

The app's message box, `ChatScreen.kt` and the command list. No host change.
