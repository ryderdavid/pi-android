## Why

The full screen of a space has a title bar above the page and a line below it. Both take room from the page and look heavy, and to have something changed the owner has to leave the page. The owner chose the look on `design/boards/space-screen-glass`.

## What Changes

- The page fills the whole screen. A round Back button and a message box float over it as see-through ceramic.
- The message box writes to the chat the space belongs to. The answer appears as a short note over the page, and the page is brought up to date.
- Whether a change is saved is a small label that goes away by itself, unless something is wrong.

## Capabilities

### New Capabilities

- `space-screen`: the controls over a space on its own screen.

### Modified Capabilities

- (none in `openspec/specs`; replaces the bar and the line of D5 in the open change `spaces-in-the-timeline`)

## Impact

- `ui/components` (new `PiGlass.kt`, `PiComposerParts.kt`), `ui/a2ui/A2uiSpace*.kt`, `A2uiCanvas.kt`, `AgentCards.kt`, `StudioChatHost.kt`
- No change to `pi-spaces`, the daemon or the host. The card in the chat stays as it is.
- Needs a new build of the app, which waits for the owner.
