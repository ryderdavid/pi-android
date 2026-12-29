## ADDED Requirements

### Requirement: A session keeps its chat
The record of a session SHALL stay with the chat that it was opened with, whatever an older daemon writes about another chat in the same worktree.

#### Scenario: Another chat in the worktree
- **WHEN** an older daemon records the end of a second chat there as the end of the session
- **THEN** the row keeps its state and leads to its own chat, and that chat can still report
