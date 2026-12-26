## Context

The cursor lived in a state that was made anew for each workspace revision, which also changes once while the app starts. The keys' callbacks are remembered for the life of the screen, so they went on moving the first, abandoned cursor. The text itself is one lasting state, so it did change.

## Decisions

- D1 One cursor state for the life of the screen. A new workspace revision resets it (end of the text, no prompt history position) instead of replacing it, so every callback sees the same cursor
- D2 The picker is the app's full-height sheet, which already ends above the keyboard. It has no title: the rows get the space. Few matches sit at the bottom, by the search
- D3 Enter, or the round button, takes the closest match, which is marked in the list: the exact name, then a name that starts with the text, then one that contains it
- D4 Picking with an empty box does what tapping a row of the list above the box does: run, or wait for arguments. With text in the box, the app's own commands run and leave the text alone, because as text they would mean nothing; any other command is typed at the cursor, with the spaces it needs
- D5 Typing a slash by hand still lists commands above the box, as in Pi. Moving the keyboard to another field in the middle of a word could lose letters
- D6 `!` still goes to the front: it makes the whole text a shell command

## Component inventory

| Element | Built from |
| --- | --- |
| `/ Commands` pill | the `/btw` pill, now `ComposerWordPill` for both |
| Picker | `PiSheet` full height, as the side chat |
| Search | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton`, `PiIconSquareButton` |
| Rows and headings | those of `SlashPalette`, now `SlashCommandList` for both |
