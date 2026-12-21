## ADDED Requirements

### Requirement: View code folder
The system SHALL show the computer's current code folder in Studio settings

#### Scenario: View code folder
- **WHEN** the owner opens Studio settings while connected
- **THEN** the current folder path is shown

### Requirement: Change code folder
The system SHALL change the code folder only after confirmation

#### Scenario: Change code folder
- **WHEN** the owner enters a valid folder and confirms
- **THEN** the project list reflects the new folder without a restart

### Requirement: Reject unsafe folder
The system SHALL reject a missing or overly broad folder

#### Scenario: Reject unsafe folder
- **WHEN** the owner enters a missing folder, a drive root or the home folder
- **THEN** the setting stays unchanged and the app explains why

### Requirement: Open older sessions
The system SHALL match sessions recorded under a previous code folder

#### Scenario: Open older sessions
- **WHEN** the owner opens a session saved under an earlier path
- **THEN** it opens in the matching project under the current root without rewriting the stored header

#### Scenario: No matching workspace
- **WHEN** the saved folder shares only a basename or prefix with a valid project
- **THEN** it cannot be opened as that project

### Requirement: Safe live updates
The daemon SHALL persist confirmed changes and previous paths together and protect ongoing work.

#### Scenario: Cancel or stale confirmation
- **WHEN** the user cancels or the displayed root has changed since loading
- **THEN** the root remains unchanged

#### Scenario: Active work
- **WHEN** a local turn, terminal or handover is active
- **THEN** saving is refused without stopping sessions and the owner can retry later

#### Scenario: Restart after multiple moves
- **WHEN** the daemon restarts after two confirmed moves
- **THEN** the last folder is active and both earlier paths match their corresponding projects

#### Scenario: Symlink escape
- **WHEN** a folder resolves outside the allowed locations or configured Scratch escapes the proposed root
- **THEN** saving fails without changing the live or persisted setting
