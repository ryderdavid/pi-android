## ADDED Requirements

### Requirement: Builds are made from main
The system SHALL build and roll out only the latest `main`.

#### Scenario: Something on main is missing
- **WHEN** a signed build or a rollout starts from a commit that lacks part of the latest `main`
- **THEN** it stops before building and says how many commits are missing

#### Scenario: Work that is not on main
- **WHEN** a build starts from a commit that `main` does not have, or a chat lists such work as ready
- **THEN** it is refused and told to land it first

#### Scenario: Main goes on
- **WHEN** work waits in line and more lands on `main`
- **THEN** the waiting build needs no merge and is shown without a warning

#### Scenario: The branch goes on
- **WHEN** a chat commits more on its branch after its work landed and joined
- **THEN** nobody behind it is held up

#### Scenario: Going back
- **WHEN** an earlier release is rolled out with `--older`
- **THEN** it is not refused
