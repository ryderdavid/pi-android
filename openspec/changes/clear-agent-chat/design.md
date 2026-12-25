## Decisions

- D1 Uses Rakazo's own `threads/clear`, as its "Clear conversation" does. Read in the source of 0.41.0: it deletes the messages, stops a running answer and its helpers, and keeps notes, files, instructions and routines. It cannot be undone, so a dialog says this first.
- D2 The view carries `canClear`. An app shows the row only then, so an older daemon is never asked for something it cannot do.
- D3 Afterwards the daemon forgets its own lines about stopped runs and an old failure. The app forgets sent messages it still waits to see. A draft and messages not yet sent stay.
- D4 The row is on his page and not in the chat, because it is rare and destructive.
- D5 If it fails, the dialog stays open and says so. Trying again is safe: clearing an empty conversation changes nothing.

## Component inventory

| Element | Built from |
|---|---|
| Row | `PageRow` of the agent's page, with `PiIcons.Delete` |
| Dialog | `PiDialog`, `PiDialogTitle`, `PiDialogBody`, `PiDialogActions`, `PiDialogAction` in the error colour, as when deleting a session |
