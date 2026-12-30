## Why

The owner chooses something with a specialist and says "order it". Today the specialist may not, and the assistant has to be brought in. He wants to go on with the one he talks with, and to approve there (2026-12-29).

## What Changes

- A specialist can ask for one step that binds the owner: buying, sending, booking or entering something in the calendar. The question stands in the thread under its name, with everything that counts.
- After the owner's yes the step is done once, by the one process that holds the wallet, the outbox and the logins. The specialist gets the result and tells him.
- Nothing is done without a yes to exactly that step, whoever asks.

## Capabilities

### Modified Capabilities

- `assistant-team`: steps that bind the owner, asked for by a specialist.

## Impact

- `pi-remote-daemon`: the request, the question, the hand-over and its record
- `pi-outbox`, `pi-wallet` and `pi-assistant` stay as they are. Needs `one-room`.
