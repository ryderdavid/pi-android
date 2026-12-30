## Why

Tapping search in the chat's model picker leaves the field below the favorites. With more than two rows of tiles the keyboard leaves no room for it, and the field is drawn over the note and the buttons at the bottom. The owner wants only search and the models to choose from while he searches.

## What Changes

- Tapping search slides the field to the top of the sheet. The field and the models below it cover the title, the favorites, the note and the buttons.
- With nothing typed, closing the keyboard brings the favorites back. With a text, the first Back closes the keyboard and the next one brings them back.
- At rest, search stays in sight above the note, also when the favorites need more room than there is.

Not changed: tiles, rows, pins, what search finds, and the picker in Models settings.

## Impact

`ui/components/PiListSearch.kt`, `ui/chat/ChatSheets.kt` (`ModelPickerSheet`), their device tests. Board: `design/boards/model-search-to-top`, revision 4, direction a.
