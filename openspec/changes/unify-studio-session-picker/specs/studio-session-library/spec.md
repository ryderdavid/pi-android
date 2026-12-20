## MODIFIED Requirements

### Requirement: All Studio projects are listed
When connected to a Mac Studio, the Sessions list SHALL include sessions from every project folder on the Mac as well as Scratch sessions (including legacy `knowledge` sessions), regardless of whether the currently attached workspace is Scratch or a project. Starting or switching to a session in one workspace MUST NOT remove other projects' or Scratch's sessions from the list.

#### Scenario: Second project
- **WHEN** the owner has sessions in `pi-android`, starts a new session in `thought-catalog`, and opens the drawer
- **THEN** both `pi-android` and `thought-catalog` appear as groups with their sessions

#### Scenario: Opened from Scratch
- **WHEN** the current workspace is Scratch and the owner opens the Sessions drawer with All projects active
- **THEN** Scratch appears first as the Current group, followed by every project group on the Mac (such as `pi-android`) and any legacy `knowledge` sessions

#### Scenario: Opened from a project
- **WHEN** the current workspace is `pi-android` and the owner opens the Sessions drawer with All projects active
- **THEN** `pi-android` appears first as the Current group, and Scratch sessions (plus any legacy `knowledge` sessions) appear alongside the other project groups

#### Scenario: Count
- **WHEN** the list header shows the session count
- **THEN** it counts sessions across all listed groups, consistent with the active filters

### Requirement: Open a session in its own workspace
Opening a session SHALL attach the phone to a Mac process running that conversation, in that conversation's own workspace. A session MUST NOT be opened inside an engine running in a different workspace. Sessions stored in `knowledge-sessions` (including legacy `knowledge` sessions whose recorded cwd predates a configured Scratch folder) SHALL open in the Scratch workspace, and opening a Scratch session file directly SHALL preserve Scratch's folder trust so its `.pi/settings.json` persona applies without prompting.

#### Scenario: Open from another project
- **WHEN** the current workspace is `pi-android` and the owner taps a `thought-catalog` session
- **THEN** the app switches to the `thought-catalog` workspace, opens that session, shows its transcript, and the header shows `thought-catalog`

#### Scenario: Open a project session from Scratch
- **WHEN** the current workspace is Scratch and the owner taps a `pi-android` session
- **THEN** the app switches to the `pi-android` workspace, opens that session, shows its transcript, and the header shows `pi-android`

#### Scenario: Open a Scratch session from a project
- **WHEN** the current workspace is `pi-android` and the owner taps a Scratch session (or a legacy `knowledge` session stored in `knowledge-sessions`)
- **THEN** the app switches to the Scratch workspace, opens that session with Scratch folder trust enabled, shows its transcript, and the header shows `Scratch`

#### Scenario: Same project
- **WHEN** the owner taps another session in the current project
- **THEN** it opens with the existing in-place switch, without reconnecting

#### Scenario: Switch fails
- **WHEN** the workspace switch or the session open fails
- **THEN** the owner sees an error, stays in a working session, and the list remains intact

## ADDED Requirements

### Requirement: Session library actions work across project and Scratch folders
When connected to a Mac Studio, listing search, preview (`session.read`), rename (`session.rename`), and delete (`session.delete`) SHALL work on any listed session across both `sessions` and `knowledge-sessions`, regardless of whether the attached host is Scratch or a project, while rejecting paths outside those configured session directories.

#### Scenario: Rename or delete a project session while in Scratch
- **WHEN** the current workspace is Scratch and the owner renames or deletes a non-active `pi-android` session from the Sessions drawer
- **THEN** the operation succeeds, updates the session list, and refuses any path outside the configured session directories

#### Scenario: Search across Scratch and projects
- **WHEN** the current workspace is Scratch (or a project) and the owner enters a search query in the Sessions drawer
- **THEN** matching sessions from both Scratch and project folders are returned, and each result displays its daemon workspace name when available
