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

### Requirement: Unfinished work
The system SHALL list unmerged or uncommitted work in Changes, with one detail entry per identified change, unless already represented in the build line.

#### Scenario: Commits or changed files
- **WHEN** a worktree has unmerged commits or uncommitted files
- **THEN** its change shows what remains and a tap opens detail with its chats

#### Scenario: Landed
- **WHEN** all commits have landed including verified copies and no local edits remain
- **THEN** they no longer count as unmerged work

#### Scenario: No chat
- **WHEN** neither a change nor a chat is known
- **THEN** the branch or commit identifies the work and detail offers no broken chat link

### Requirement: Build controls follow the changes
Changes SHALL retain build history, queue order, warnings, repair requests and same-project build selection without relaxing latest-main or install permissions.

#### Scenario: Build two together
- **WHEN** the owner selects two eligible changes on main from one project and taps Build
- **THEN** one request joins the queue with both changes, explains that all of latest main is included and does not authorize installation or rollout

#### Scenario: Unavailable or failed
- **WHEN** the lead chat cannot receive the message or a build fails
- **THEN** the owner sees the reason and eligible changes are available again without duplicate queue entries

#### Scenario: Nothing in line
- **WHEN** a project has no pending build
- **THEN** its last known build and age are still accessible in Changes, even without full history from an older Mac
