# Answer a checklist in Changes

## Why

"It works" in Changes only ticks the item on the phone and opens the chat. The owner has to find the checklist there and send it. Often he does not land on it (the owner, 2026-12-28).

## What Changes

- The open checklist items of a change are answered in its detail, with the marks and notes of the checklist in the chat
- One button sends them and says what it does; the owner stays in Changes
- The Mac puts the answer into the chat that asked, which does the closing and fixing as before
- "Open in chat" goes to that very checklist, however far back it is, or says that it is not there

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `change-tracking`: adds Answer in place and The way to the checklist. Builds on changes-tab.

## Out of Scope

- Answering questions and approvals that are not checklists
- Closing or archiving by the Mac itself

## Impact

Mac daemon (one route, the change index), the change detail, the checklist card and the jump in a chat. pi-sign-off is unchanged.
