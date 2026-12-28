## ADDED Requirements

### Requirement: Slow projects cannot block Changes

The Mac SHALL return displayable rows before the slowest repository finishes and keep the last usable result available while refreshing.

#### Scenario: First visit with slow worktrees
- **WHEN** an unrelated project is still reading worktrees and plans are available
- **THEN** the installed app receives rows with loading false and missing evidence is marked incomplete

#### Scenario: Refresh in progress
- **WHEN** the next scan is slow or one project fails
- **THEN** existing rows stay readable, failures are identified, and concurrent reads do not start duplicate scans
