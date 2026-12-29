# Design
## Context
The index joins chat requests before evaluating release history. Android currently draws all actions at the current stop.
## Goals / Non-Goals
Keep the chat checklist authoritative. Never substitute a card, queue item, source checkout or installation preference for delivery. Do not change the original chat.
## Decisions
- Filter waiting checks centrally for list, detail, dot and answer, preserving sent receipts and independent questions. Recheck current evidence for submissions. Place release actions at Installed even if a repair is in progress.
- Match signed and installed phone evidence against the phone changes, and daemon receipts against daemon changes. Latest successful target wins, including rollback.
- For assistant tools, use the ready resident's SDK catalogue, matching active tool sources in immutable package copies to the change's packages and commit ancestry. Evidence is transient; no APK or lasting synthetic journal entry. Explicit direct receipts also count.
## Component inventory
| Element | Existing part |
| --- | --- |
| Delivery stop and caption | PiLineStop, PiCardGroupRow, PiType.caption |
| Release actions | Existing SignOffHere, PiPrimaryButton and SignOffItems |
| Other questions | PiTextAction at current stop |
## Risks / Trade-offs
A missing resident, missing package, incomplete scan or unproven version delays checks rather than guessing. A stale phone may still have a draft, so the server must reject premature answers.
