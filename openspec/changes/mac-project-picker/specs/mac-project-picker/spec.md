## ADDED Requirements

### Requirement: Test with the installed Pi
The integration test SHALL verify a reported Pi version without fixing the release.

#### Scenario: Upgrade Pi
- **WHEN** the service reports a different installed version
- **THEN** the test continues to exercise workspace operations

### Requirement: Choose a Mac project before sending
Studio SHALL offer New project from the start bar and preserve drafts until send.

#### Scenario: Choose an unused folder
- **WHEN** the owner selects a listed direct project folder without chats
- **THEN** it becomes the target without opening a session

#### Scenario: Create a folder
- **WHEN** the owner confirms a valid unused single folder name
- **THEN** Studio creates it under the displayed Mac Code directory and selects it

#### Scenario: Protect existing data
- **WHEN** the name collides, attempts traversal or the root changed
- **THEN** creation fails without overwriting or changing the draft target
