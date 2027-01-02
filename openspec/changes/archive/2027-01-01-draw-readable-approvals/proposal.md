## Why
Questions about requests showed the tool's name and raw JSON. `readable-approvals` in pi-studio-extensions (pse-24a) now makes cards from the very request. This change carries them to the phone and draws them as the owner signed them off on 1 January 2027 ("Build and install it", board `readable-approvals`, revision 4, there).

## What Changes
- The Pi host passes a bounded `card` beside title and message of `ui.confirm`, and a yes may leave out single items.
- The Mac service checks the card, keeps it with the question, takes the left-out items, and follows each approved call to its end.
- The app draws labelled rows, ticks for several requests, warnings, the exact request in a fold, and one line once answered.
- Older apps and hosts go on showing title and message, which say the same as text.
- Unchanged: what asks, and that only a yes is a yes.

## Capabilities
### New Capabilities
- `readable-approvals`: cards about requests, from the host to the phone.

## Impact
`sdk-host/ui/context.mjs`, `pi-remote-daemon` (`request-card.ts`, `assistant-link.ts`, `crew-view.ts`, `agent-routes.ts`), `remote-transport`, `PiRequestCard.kt`, `AgentMessages.kt`, `ExtensionAskCard.kt`.
