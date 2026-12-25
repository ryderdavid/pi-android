## Cause

`AgentText` and `QuestionCard` draw `PiMarkdownText` without a selection scope. In the main chat the block around it provides one (`SelectableContent` in `BlockChrome.kt`). `OwnerBubble` has its own, which is why only the owner's words can be selected.

## Decisions

- **One scope for each bubble**, with the shared `SelectableContent`. A selection can run through a whole bubble. It can't run into the next one, as in the main chat.
- **Cards stay out of it.** They turn selection off themselves, and their buttons must keep the tap.
- **Answer buttons in a question stay out too.** Only the question and its detail are in the scope.
- **While he is writing**, do what the main chat does, so the text doesn't flicker.

## Component inventory

`SelectableContent` from `ui/blocks/BlockChrome.kt`. Nothing new.
