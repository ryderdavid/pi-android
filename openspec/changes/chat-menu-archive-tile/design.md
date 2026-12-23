## Context
The chat menu is a 2x3 tile grid followed by grouped rows.

## Decisions
- Archive keeps its existing action, so the five-second Undo still guards an accidental tap; the tile drops the old row's subtitle.
- System Prompt sits next to Compact context because both concern what is in the model's context.
- A chat with no session key yet shows no archive tile, as it showed no archive row; the other two tiles share the width.
