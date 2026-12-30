## Component inventory

`PiApprovalButtons`, `PiPrimaryButton`, `PiSecondaryButton` (unchanged), `PiMarkdownText` for the folds, `PiDivider`, `PiIcons.ExpandMore`, the fold of `A2uiElementCards.kt` for shape, tint and row height. New in `ui/components`: `PiFoldingApproval`.

## Decisions

**D1. One more part of the approval block.** `folded: {name, place, summary, note?, parts: [{title, hint, text, exact?, open?}]}`. Title, facts and body stay for older apps.

**D2. The exact text.** The id, branch and folder of the session are chosen before the question, so the whole first message exists. It is the last fold, and this string is what the session gets.

**D3. Hints say what is in a fold.** The problem names its headings, or its first words. Done counts its points. Evidence names its kinds.

**D4. Evidence from outside is drawn, but loads nothing.** Pictures are not fetched, because a sender would learn that it was read. Logs and errors are drawn as code.

**D5. A short difference is open.** A `self_update` change of at most eight lines is unfolded from the start.

**D6. The sentence about outside text, or about what still asks him, stands above the buttons.** It is never in a fold.

**D7. What was picked is read from the conversation**, as Yes and No cards do already. If his next message names no option, the card stays open.
