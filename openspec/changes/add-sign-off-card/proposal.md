## Why

After an install the owner checks a few things by hand. The agent shows them as a list without buttons, so the answer has to be typed, the chat counts as finished, and opening it clears the reminder. The package `pi-sign-off` (change `add-sign-off` in `~/Code/pi-studio-extensions`) keeps such a checklist. This change draws it and keeps the reminder.

## What Changes

- A new card, `SignOff`: each item gets a ✓ or a ✕, a ✕ opens a note, and one button says what it will do.
- A chat can hold its place under "Needs attention" until the thing it waits for is settled. The list says how many items are left, such as "4 to check".
- The SDK host tells packages that it can draw the card, and passes their request for attention to the daemon.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `chat-attention`: a package can hold a chat's attention until it releases it.
- `generative-ui`: the sign-off card.

## Impact

- App: `ui/a2ui/A2uiDecisions.kt`, `A2uiChrome.kt`, `studio/attention`, `ui/screens/SessionsAttentionUi.kt`, `SessionSlimRow.kt`; `protocol/.../PiChatCatalog.kt`
- Host and daemon: `sdk-host` (new bundle), `a2ui-catalog.ts`, `attention.ts`, `server.ts`; `docs/sdk-host/protocol.md`
- Needs a daemon rollout and an app build. With an older app the chat still shows "Needs you"; with an older daemon it behaves as today.
