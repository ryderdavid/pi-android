## ADDED Requirements

### Requirement: Board preview for tracked changes
The interactive design preview SHALL show a change in its actual stage, keep related records accessible from a compact card and let the owner try sign-off in place without modifying real records.

#### Scenario: Look up a related record
- **WHEN** the owner opens a sample change, session, Beads issue or OpenSpec document
- **THEN** closing the record returns to the same card and column

#### Scenario: Respond on the board
- **WHEN** the owner unfolds a delivered item's checklist and chooses a check or a problem
- **THEN** the mock shows what a separate submit would do, leaves unmarked items pending and keeps the owner on the board

#### Scenario: No live effects
- **WHEN** a sample approval is submitted
- **THEN** only the preview changes, with no actual answer, build or status update
