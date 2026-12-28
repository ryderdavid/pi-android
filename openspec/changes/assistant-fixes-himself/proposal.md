## Why

The owner's assistant cannot repair anything about himself. A mistake in his instructions, a card that does not work or a bug in the app has to be carried by hand into a coding chat. Changing a routine from its card takes a second question and a second card.

## What Changes

- He can open a coding session in an allowed project, after the owner's yes, and its result comes back to his chat as one message.
- He can change his instructions, his own card guidance and his settings after the owner's yes to the exact difference. Each change can be undone, and one that keeps him from starting is taken back by itself.
- A routine is edited on its card, without a message in the chat.
- Every card in his chat has a menu with "Something's wrong".
- He can open a note that his search found.

## Capabilities

### New Capabilities

- `assistant-coding-sessions`: opening, following and answering coding sessions.
- `assistant-self-update`: what he may change about himself, and how it is undone.
- `card-editing`: editing a routine on its card, and reporting a broken card.
- `assistant-notes`: opening a found note.

### Modified Capabilities

- (none)

## Out of Scope

- General access of the assistant to the Mac, its files, the repositories or the home network
- Merging, deploying or restarting without the owner
- Settings editors for cards that have no settings
- Workers and goals (`add-managed-delegation` in `pi-studio-extensions`)

## Impact

- Daemon: `coding-sessions.ts`, `self-update.ts`, a guard for the sessions he opens, `assistant-link.ts`, `agent-routes.ts`, `idea-extension.mjs`.
- SDK host: one request from an extension to its host.
- App: the approval card, a row that opens a session, the routine card, the card menu.
- `pi-studio-extensions`: rules in `pi-assistant`, saving in `pi-routines`.
- Needs `assistant-live-cards`. Each release needs the owner's yes.
