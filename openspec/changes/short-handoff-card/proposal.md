## Why

The card on which the owner approves a coding session shows the whole handover as a wall of unformatted markdown. He wants it short and foldable, less than one screen, with the detail in folds.

## What Changes

- Folded, the card shows a short name, the project, one or two sentences on what he gets, and the buttons. This does not depend on the length of the handover.
- The problem, how to tell that it is done, the evidence and the exact text unfold in place, with their markdown drawn.
- `coding_session` has a new field `gist` for the sentences. Without it the card shows the title.
- The text that is approved is made before he is asked, and that same text is sent.
- A change by `self_update` uses the same card.
- Under a specialist's card in the assistant's chat, a line says who gets a tap.

Agreed by the owner on 29 December 2026: `design/boards/handoff-card` in `pi-studio-extensions`, direction "Buttons under the summary".

## Capabilities

### Modified Capabilities

- `assistant-coding-sessions`: what the approval shows and what is sent.

## Impact

- `pi-remote-daemon`: `coding-sessions.ts`, `coding-tools.ts`, `self-update.ts`, the approval block
- App: `PiApproval.kt`, `AgentMessages.kt`
- An older app ignores the new part and shows the card as before. An older daemon sends none, and the app draws the old card.
