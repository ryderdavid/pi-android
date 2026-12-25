## ADDED Requirements

### Requirement: Work is tracked on the repository's own board
The system SHALL track a prepared change on the Beads board of its repository, SHALL create that board when the repository has none, and SHALL NOT use the personal board instead.

#### Scenario: Repository with a board
- **WHEN** the owner sets up a brief in a repository that has a Beads board
- **THEN** its epic and tasks are created on that board

#### Scenario: Repository without a board
- **WHEN** the owner sets up a brief in a repository without a Beads board
- **THEN** the preview says that a board will be created, and confirming creates it with the epic and tasks

#### Scenario: Git is left alone
- **WHEN** a board is created in a repository with staged and unstaged changes
- **THEN** its commits, staged files and Git settings are the same as before

#### Scenario: Board cannot be created
- **WHEN** creating the board fails
- **THEN** the setup fails, no partial board remains and no issue is put on another board

### Requirement: The owner chooses whether the first message is a goal
The system SHALL let the owner choose, before creating, whether the first message is written as a goal, SHALL start with that choice off, and SHALL NOT send the message.

#### Scenario: Goal chosen
- **WHEN** the owner turns the goal on and creates the change
- **THEN** the composer holds an unsent message that starts with `/goal` and names a checkable end

#### Scenario: Goal not chosen
- **WHEN** the owner leaves the goal off
- **THEN** the composer holds the ordinary unsent message

### Requirement: Earlier projects keep their board
The system SHALL read the progress of a prepared project from the board it was recorded on.

#### Scenario: A board is added later
- **WHEN** a project was prepared on the personal board and its repository later gets its own board
- **THEN** the project's issues are still shown
