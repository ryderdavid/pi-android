## Component inventory
`PiApprovalButtons` with `PiPrimaryButton` and `PiSecondaryButton` (new: `tall`, 48 dp as drawn), `PartOf` (the fold of `PiFoldingApproval`), `A2uiCheckMark` (new: size), `PiTextAction`, `PiDivider`, `PiIcons`. New: `PiRequestCard`.

## Decisions
**D1. The card travels beside the words.** `{tone, place, service, note?, yes, items: [{call, title, item, done, rows: [{label, value, group?, id?}], about?, warn?, exact}]}`. Whoever cannot read it has title and message. A card that is too large or malformed is dropped, never shown in part.

**D2. Leaving out.** The phone answers `allow` with `left`, a list of calls. The Mac refuses calls that are not on the card, and a list that leaves nothing. To the host it says `{yes: true, left}`. The host counts that as yes only if the extension gave it a way to hear what was left out; else it is no.

**D3. What is said afterwards.** An item is `doing` from the yes until its call ends, then `done` or `failed`. If the work is over without a word, `unsure`. So "Added" is never said before the service confirmed it.

**D4. Plain text.** Values are drawn with `Text`, never as markdown, and are no links.

**D5. Rows are measured in one `Layout`,** without subcomposition, because the card stands in a lazy list.

**D6. Every item's own warning is drawn in its row** when several stand together. The board shows no such case.
