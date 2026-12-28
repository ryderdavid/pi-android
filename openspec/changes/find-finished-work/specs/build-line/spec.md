## ADDED Requirements

### Requirement: Found work
The system SHALL list work that is in no build without its chat having said so

#### Scenario: On main
- **WHEN** main has commits of an effort that no build has
- **THEN** it is listed once as ready, under its plan's title

#### Scenario: Only the release left
- **WHEN** a branch's plan has only release steps open and nothing is uncommitted
- **THEN** it is listed as ready and says that it still has to be merged

#### Scenario: Nothing for a build
- **WHEN** commits touch only plans, notes, boards or tests
- **THEN** nothing is listed for them

#### Scenario: Found work is sent
- **WHEN** the owner ticks found work and sends it
- **THEN** it joins the line and its chat is told, as with work that was announced

### Requirement: Unfinished work
The system SHALL list branches with other steps open as still being worked on, without a tick

#### Scenario: Steps left
- **WHEN** a branch's plan has other steps open
- **THEN** the entry says how many are left, and tapping it opens its chat

### Requirement: Nothing to build
The system SHALL keep the card when there is nothing to build, and say what went out last and when

#### Scenario: Nothing to build
- **WHEN** nothing is building, waiting, ready or being worked on
- **THEN** the card says so in one line with the last build
