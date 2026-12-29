## Why

The owner wants every product shown with a product card, by anyone in the assistant's crew. The assistant could not see to that: `self_update` refuses a specialist's instructions, so a rule had to go into each brief and was missing when the owner wrote to a specialist himself. And the specialists have no tool for element cards.

## What Changes

- `self_update` reads and changes the instructions and card rules of each specialist, and one part shared by all. Same rules as for the assistant's own: exact difference, the owner's yes, checks, history, undo, and back again if a specialist does not start with it.
- A change counts in new conversations at once, and in existing ones from their next turn. Work that is running finishes with what it began with.
- Specialists list, read and show the assistant's elements, and look up photos. Making and changing elements stays with the assistant.
- A report keeps its cards whole, and the photos in them load as in the specialist's own conversation.

## Capabilities

### Modified Capabilities

- `assistant-self-update`: the crew's instructions and card rules as targets.
- `assistant-team`: what applies to all, and cards in side conversations.

## Impact

- `pi-remote-daemon`: `self-update.ts`, `self-tools.ts`, `crew.ts`, `crew-roster.ts`, `crew-team.ts`, `assistant-link.ts`, `server.ts`
- `pi-studio-extensions`: `pi-elements` and `pi-spaces` lend a part of themselves to a specialist
- App: nothing needed. One line under a specialist's card, which says who gets a tap, is in `short-handoff-card`.
