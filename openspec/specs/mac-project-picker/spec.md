# mac-project-picker Specification

## Purpose
Start a chat in an existing or newly created Mac project without losing the draft or pinning the installed Pi release.

## Requirements

### Requirement: Test with the installed Pi
The integration test SHALL verify a reported Pi version without fixing the release.

#### Scenario: Upgrade Pi
- **WHEN** the service reports a different installed version
- **THEN** the test continues to exercise workspace operations

### Requirement: Choose a Mac project before sending
Studio SHALL offer New project from the start bar and preserve drafts until send.

#### Scenario: Choose an unused folder
- **WHEN** the owner confirms Use Folder in a project folder without chats
- **THEN** it becomes the target without opening a session

#### Scenario: Create a folder
- **WHEN** the owner confirms a valid unused single folder name
- **THEN** Studio opens the new child inside the displayed Mac directory and waits for Use Folder before changing the draft target

#### Scenario: Protect existing data
- **WHEN** the name collides, attempts traversal or the root changed
- **THEN** creation fails without overwriting or changing the draft target
