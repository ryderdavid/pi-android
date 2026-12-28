## Why

A `Space` card shows only a cover. To use the app behind it, it has to be opened in a sheet, and the sheet covers the chat, loads the page again each time and forgets what was half typed. A small app such as a list is something to use where it is shown.

Reading the code also showed:

- The same space shown twice without a change in between draws an error card, because both cards have the same surface id.
- Changes that wait for the connection are kept only as long as the app runs.
- Whatever a chat's store asks to show over the chat (a link to confirm) is drawn only if something else redraws the chat after the store was made.

## What Changes

- The page of a space runs in its card in the chat, with a limited height.
- An expand button opens the same running page on a screen of its own. Back returns to the chat where it was.
- Spaces no longer use a sheet.
- Changes that wait for the connection survive a restart of the app.
- The same space can be shown several times.

## Capabilities

### New Capabilities

- `space-display`: where and how a space is used.

### Modified Capabilities

- (none in `openspec/specs`; replaces the sheet of D2 and D3 in the open change `draw-assistant-packages`)

## Impact

- `app/ui/a2ui` (`A2uiSpace*.kt`, `A2uiCanvas.kt`, `A2uiSessionStore.kt`), `StudioChatHost.kt`, `AgentCards.kt`, `protocol` (`A2uiSessionFold`)
- No change to `pi-spaces`, the daemon or the host.
- A canvas keeps its sheet: it is a separate card with a question before it sends.
- Needs a new build of the app, which waits for the owner.
