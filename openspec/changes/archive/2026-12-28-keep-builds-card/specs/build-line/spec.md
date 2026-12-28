## ADDED Requirements

### Requirement: The card stays
The system SHALL show the Builds card whenever the Mac knows a build of a project, also when nothing is in line.

#### Scenario: Nothing waits
- **WHEN** nothing is building, waiting or ready
- **THEN** the card is one folded line with the last build and its age, and unfolds on a tap

#### Scenario: An older Mac
- **WHEN** the Mac does not send the last build
- **THEN** the card is shown only while something is in line or ready

### Requirement: Unfinished work
The system SHALL list work in a project's worktrees that is not on `main`, unless it is ready or in line.

#### Scenario: Commits or changed files
- **WHEN** a worktree has commits that `main` lacks, or uncommitted files
- **THEN** it is listed with its chat's name and what is missing, and a tap opens the chat

#### Scenario: Landed
- **WHEN** its commits are on `main`, also as copies, and nothing is uncommitted
- **THEN** it is not listed

#### Scenario: No chat
- **WHEN** no conversation was held in that folder
- **THEN** it goes by its branch and does not respond to a tap
