## Why

The packages of `add-assistant-packages` (repository `pi-studio-extensions`) pass their tests against Pi, but the app does not fit them yet. Reading its code on 26 December 2026 showed:

- The app keeps the text it streamed and ignores the final text of a message, so a space shows as `[[space:…]]` until the chat is reopened.
- A space drawn as a `Canvas` asks to send raw JSON at each opening, starts a model turn for every save, and shows old data when an old card is opened again.
- Links to a text message do not open, and an invitation ends as a file on the Mac.
- A scheduled check shows its whole instruction in the chat each time.
- Pages have no network, so they could never show a picture.

## Who it is for

The packages were meant for the owner's personal agent, but they run only in Pi chats, because Rakazo loads no Pi extensions. The cards here are drawn in Pi chats. For the agent, `share-assistant-cores` (`pi-studio-extensions`) plans spaces, outbox and feed as MCP servers; `Space` and `HandOver` can then be drawn in his chat by a later change here. `Watching` stays with Pi chats, since the agent uses the schedules of its own service.

## What Changes

- The app takes the final text of an assistant message when it differs from what was streamed.
- A `Space` card opens the app in a sheet. Each tap is saved on the Mac at once, without a model turn, and the sheet always loads the present data.
- A `HandOver` card opens a text, an email or an invitation, filled in, in the owner's own app. He sends it there. The card never says that it was sent unless he says so.
- A scheduled check is one `Watch` card with a picture, the present value and its history, updated in place.
- Cards and pages show pictures of the things they are about.

## Capabilities

### New Capabilities

- `assistant-packages`: how the app draws what the assistant packages make.

### Modified Capabilities

- (none)

## Impact

- `protocol` (transcript, catalog), `app/ui/a2ui`, `app/ui/blocks`, `sdk-host/commands/a2ui.mjs` and its bundle, `pi-remote-daemon/src/a2ui-catalog.ts`
- `pi-outbox` and `pi-spaces` change too: tasks 1.6 to 1.9 of `add-assistant-packages`.
- Needs a new Studio daemon release and a new build of the app. Both, and installing the packages, wait for the owner's approval.
- Not included: pages for Library, Feed and Activity, and routines with every chat closed.
