# build-line Specification

## Purpose

What is being built, what waits, and what is not on `main` yet: visible on the phone, with every build made from the latest `main`.

## Requirements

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
