## ADDED Requirements

### Requirement: Found work
The system SHALL list work that is in no build without its chat having said so

#### Scenario: On main
- **WHEN** main has commits of an effort that no build has
- **THEN** it is listed once as ready, under its plan's title

#### Scenario: Only the release left
- **WHEN** a branch's plan has only release steps open and nothing is uncommitted
- **THEN** it is listed as ready and says that it still has to be merged

#### Scenario: Nobody to tell
- **WHEN** no chat is known for work on main
- **THEN** it is listed without a tick, as going out with the next build

#### Scenario: Nothing for a build
- **WHEN** commits touch only plans, notes, boards or tests
- **THEN** nothing is listed for them

#### Scenario: Found work is sent
- **WHEN** the owner ticks found work and sends it
- **THEN** it joins the line and its chat is told, as with work that was announced
