## Why

The native cards a chat can draw are a fixed list in the app (`PiChatCatalog.CUSTOM`). When none fits, the assistant can only build an HTML page (a space), which does not look or behave like the other cards. Each new card needs a change to the app and a release.

## What Changes

- The app gets a set of general building blocks and a frame, `Element`, that holds a card made of them. This needs one release. Later elements need none, unless they need a block that does not exist.
- A new package, `pi-elements`, gives the assistant a tool to define, check, look at, show, improve and undo elements, and keeps them on the Mac.
- A card carries its own definition, so messages that are already in a chat never change.
- What the owner says about cards is kept as short, readable lines that later elements follow. He can read, correct and undo them on the phone or in words.
- `WeekAgenda` is the first element. It is a definition, not code in the app.

## Capabilities

### New Capabilities

- `assistant-elements`: elements that the assistant defines, their limits, their versions and the owner's style.

### Modified Capabilities

- (none; an element is an A2UI surface under the rules of `generative-ui`)

## Impact

- pi-android: `protocol/.../a2ui` (`PiChatCatalog`, `A2uiSessionFold`, new guard), `app/.../ui/a2ui` (new files for blocks, frame, preview, sheet), `ui/components` (new shared parts), `AgentCardMenu.kt`, `pi-remote-daemon` (catalog lists, preview request).
- pi-studio-extensions: new `packages/pi-elements`, one line in the tool table of `pi-assistant`.
- Not touched, because `space-screen-glass` is changing them: `A2uiSpace*.kt`, `A2uiCanvas.kt`, `AgentCards.kt`, `StudioChatHost.kt`, `PiComposerParts.kt`.
- The release, and loading the package into the assistant, wait for the owner.
