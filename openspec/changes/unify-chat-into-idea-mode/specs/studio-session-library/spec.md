## MODIFIED Requirements

### Requirement: All Studio projects are listed
When connected to a Mac Studio, the Sessions list SHALL include sessions from every project folder on the Mac, not only the current workspace. Starting or switching to a session in one project MUST NOT remove other projects' sessions from the list.

#### Scenario: Second project
- **WHEN** the owner has sessions in `pi-android`, starts a new session in `thought-catalog`, and opens the drawer
- **THEN** both `pi-android` and `thought-catalog` appear as groups with their sessions

#### Scenario: Scratch sessions
- **WHEN** the owner also has Scratch sessions, including conversations created as Chat before the modes were unified
- **THEN** they are listed in one group labelled Scratch, and open like any other session

#### Scenario: Count
- **WHEN** the list header shows the session count
- **THEN** it counts sessions across all listed groups, consistent with the active filters
