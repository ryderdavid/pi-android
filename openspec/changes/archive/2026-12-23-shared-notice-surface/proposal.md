## Why
The archive pop-up is filled with the same colour as the session cards behind it, so it reads as part of the list. The app-wide notice at the top of the screen already uses a lighter fill, so the app has two looks for one thing.

## What Changes
- Every in-app notice (archive Undo, project files, app-wide) is drawn by one component.
- An ordinary notice takes the chat header pills' fill, sheen and shadow, with accent on its icon, edge and action.
- Warning and error notices keep their existing fills.

## Capabilities
### New Capabilities
- `app-notices`: how in-app notices look.

## Impact
`PiNotice.kt` (new), `PiMaterial.kt`, `ChatTopBar.kt`, `ProjectSheets.kt`, `ExtensionUiHost.kt`. No new colour, shape or theme tokens.
