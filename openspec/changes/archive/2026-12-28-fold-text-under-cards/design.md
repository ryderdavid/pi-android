## Context

Drawn on `design/boards/folded-answers`. The owner chose the direction `link`.

## Decisions

### D1. The writer marks, the app folds
The full text begins after a line `<!--more-->` and ends at a line `<!--/more-->`, at the next card, or at the end. An app that does not know it draws nothing for these lines, so everything is visible there. The app never decides by itself what to fold: it could hide a warning.

### D2. Only under a card
Without a card before the mark, nothing is folded. While the answer is still being written the mark is enough, because a card of a package can arrive only at the end. A mark inside a code block is text.

### D3. What stays visible
Cards are never folded, so neither is a question to the owner. Warnings, what is unconfirmed and what the owner has to do go before the mark or after the end mark. This is taught, since no rule can recognise a warning.

### D4. Nothing jumps
More opens below the summary; the link moves to the end as Less. Less first brings the summary into view and folds then, so the chat does not land somewhere else. Open or not is kept when the row leaves the screen.

### D5. Everything is still there
Copying, selecting and reading aloud use the full text without the marks.

### D6. Order
The card comes first when it answers. A card that asks comes last, as before.

## Component inventory

| Element | Existing part |
|---|---|
| Text | `PiMarkdownText` |
| More, Less | `PiTextAction` is lighter and has its icon in front. New shared `PiMoreAction` in `PiControls.kt`, with `PiIcons.ExpandMore` |

## Risks

- **The writer folds something important.** D3 is in every prompt; checked with a real model.
- **An answer without marks** looks as today.
