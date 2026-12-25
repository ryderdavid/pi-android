## Cause

In the other chats a long press on a message opens a sheet with **Copy all** and **Select & copy** (`MessageActionTarget`). `AgentText` and `QuestionCard` draw the agent's words without it. `OwnerBubble` used Android's own text handles instead, so even there the gesture was a different one.

## Decisions

- **The same sheet, by the same component.** `MessageActionTarget` takes no session item here. The sheet then offers only copying: branches, labels, hiding from context and quoting belong to a Pi session.
- **His name is the title** of the sheet, not "pi reply".
- **One target for each bubble**, for both sides of the conversation. A question's answers stay outside it and keep their tap. Cards keep theirs too.
- **An approval keeps Android's text handles** for its text, and gets them for its facts: what is about to happen should be readable in place.

## Component inventory

`MessageActionTarget` and `MessageTextSelectDialog` from `ui/chat`. Nothing new.
