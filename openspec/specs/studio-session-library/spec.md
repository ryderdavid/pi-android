# studio-session-library Specification

## Purpose
Let the owner see and reopen Mac Studio sessions from every project in one Sessions drawer, while each conversation always runs in its own project's workspace.

## Requirements

### Requirement: All Studio projects are listed
When connected to a Mac Studio, the Sessions list SHALL include sessions from every project folder on the Mac, not only the current workspace. Starting or switching to a session in one project MUST NOT remove other projects' sessions from the list.

#### Scenario: Second project
- **WHEN** the owner has sessions in `pi-android`, starts a new session in `thought-catalog`, and opens the drawer
- **THEN** both `pi-android` and `thought-catalog` appear as groups with their sessions

#### Scenario: Chat sessions
- **WHEN** the owner also has Chat (Knowledge) sessions
- **THEN** they remain listed in their own group, as they are today

#### Scenario: Count
- **WHEN** the list header shows the session count
- **THEN** it counts sessions across all listed groups, consistent with the active filters

### Requirement: Collapsible project groups
Sessions SHALL be grouped by project folder. The current project's group SHALL be first and marked Current; other groups SHALL follow in order of most recent activity. Each group SHALL be collapsible, and collapse state SHALL persist while the app process lives.

#### Scenario: Collapse and reopen
- **WHEN** the owner collapses `thought-catalog`, closes the drawer and reopens it
- **THEN** `thought-catalog` is still collapsed and the other groups are unchanged

#### Scenario: Current filter
- **WHEN** more than one project is listed and the owner selects the Current project filter
- **THEN** only the current project's group is shown, and clearing the filter restores all groups

#### Scenario: Search across projects
- **WHEN** the owner searches
- **THEN** matching sessions from every project are shown under their project groups

### Requirement: Open a session in its own workspace
Opening a session SHALL attach the phone to a Mac process running that conversation, in that conversation's own workspace. A session MUST NOT be opened inside an engine running in a different workspace.

#### Scenario: Open from another project
- **WHEN** the current workspace is `pi-android` and the owner taps a `thought-catalog` session
- **THEN** the app switches to the `thought-catalog` workspace, opens that session, shows its transcript, and the header shows `thought-catalog`

#### Scenario: Same project
- **WHEN** the owner taps another session in the current project
- **THEN** it opens with the existing in-place switch, without reconnecting

#### Scenario: Switch fails
- **WHEN** the workspace switch or the session open fails
- **THEN** the owner sees an error, stays in a working session, and the list remains intact

### Requirement: Switching never interrupts a conversation
Switching SHALL only change which conversation the phone shows. A conversation that is already live in a Mac process SHALL be reattached, not reloaded. A conversation that is not live SHALL be opened in a fresh process. A process holding one conversation MUST NOT be made to load another. Switching MUST NOT be refused because a turn is running.

#### Scenario: Switch away mid-reply
- **WHEN** Pi is replying in session A and the owner opens session B in another project
- **THEN** B opens without a refusal or busy notice, and A's turn keeps running on the Mac to completion

#### Scenario: Come back
- **WHEN** the owner later opens session A again
- **THEN** the phone reattaches to A's process and shows the finished reply, or the reply still streaming, with nothing aborted or reloaded

#### Scenario: Same project, two conversations
- **WHEN** the owner opens a different session in the project whose process is running a turn in another conversation
- **THEN** a fresh process opens the chosen session, and the running turn is unaffected

#### Scenario: Idle session in place
- **WHEN** the owner opens a session in the current project while the current process is idle
- **THEN** the current process may switch to it in place, as a fast path

### Requirement: Live session listing
The daemon SHALL report, to authenticated clients, each live session process with its workspace, its current conversation file, and whether a turn is running.

#### Scenario: Listing
- **WHEN** two processes are live, one replying and one idle
- **THEN** the listing names both, with their conversation files, and marks only the first as running

#### Scenario: Conversation changes in a process
- **WHEN** a process starts a new conversation or switches to another file
- **THEN** the listing reflects the new file

### Requirement: Unavailable project folders
A group whose folder does not correspond to an available Studio workspace SHALL remain visible, SHALL be labeled unavailable, and its sessions SHALL NOT be opened from the drawer.

#### Scenario: Removed worktree
- **WHEN** a worktree with past sessions has been deleted from the Mac
- **THEN** its group shows as unavailable, tapping a session explains why it cannot be opened, and no workspace switch is attempted

### Requirement: Local mode unchanged
On-device (non-Studio) session listing, grouping and opening SHALL behave as before.

#### Scenario: Local engine
- **WHEN** the app runs a local engine with sessions in several folders
- **THEN** the drawer lists and opens them exactly as it did before this change
