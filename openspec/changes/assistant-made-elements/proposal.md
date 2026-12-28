## Why

The native cards a chat can draw are a fixed list in the app (`PiChatCatalog.CUSTOM`). When none fits, the assistant can only build an HTML page (a space), which does not look or behave like the other cards. Each new card needs a change to the app and a release.

## What Changes

Everything about elements lives in an extension on the Mac. The app only draws.

1. **First, without a build.** A new package, `pi-elements`, gives the assistant a tool to define, check, show, improve and undo elements, and keeps them, their versions and the owner's style. It turns a definition and its data into parts that the installed app already draws. `WeekAgenda` is the first element.
2. **Then one build.** The app gets eleven general blocks for what the parts of today cannot do, tells the extension which blocks it has, and can send the assistant a picture of an element. The same definitions then look better without being changed.

- Creating, changing or undoing an element needs no build and no restart. Loading the package needs one restart of the assistant, once, after the owner's yes.
- A card carries its own finished parts, so messages that are already in a chat never change.
- What the owner says about cards is kept as short, readable lines that later elements follow.

## Capabilities

### New Capabilities

- `assistant-elements`: elements that the assistant defines, their limits, their versions and the owner's style.

### Modified Capabilities

- (none; an element is an A2UI surface under the rules of `generative-ui`)

## Impact

- Step 1, pi-studio-extensions: new `packages/pi-elements`; one line in the tool table of `pi-assistant`, which would otherwise ask the owner at every use.
- Step 2, pi-android: `protocol/.../a2ui` (`PiChatCatalog`, `A2uiSessionFold`, new guard), new files in `app/.../ui/a2ui`, shared parts in `ui/components`, `AgentCardMenu.kt`, `pi-remote-daemon` (catalog lists, picture request).
- Not touched, because `space-screen-glass` is changing them: `A2uiSpace*.kt`, `A2uiCanvas.kt`, `AgentCards.kt`, `StudioChatHost.kt`, `PiComposerParts.kt`.
- Loading the package and the release wait for the owner.
