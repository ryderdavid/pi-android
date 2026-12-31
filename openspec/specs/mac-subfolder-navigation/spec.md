# mac-subfolder-navigation Specification

## Purpose
Let the owner browse within the Mac Code directory and reopen a conversation in the exact folder chosen.

## Requirements

### Requirement: Explicit Mac folder navigation
The Mac start picker SHALL share the Device Folder navigator and only select the current directory when Use Folder is pressed.
#### Scenario: Descend and return
- **WHEN** a person opens multiple children and uses Back or a breadcrumb
- **THEN** the browser returns to the requested ancestor without changing the draft
#### Scenario: Create a child
- **WHEN** a valid unused name is confirmed with Create & Open
- **THEN** the browser enters the new child without changing the destination or sending

### Requirement: Exact and confined projects
The service SHALL keep nested selections distinct and confined to the current Code root.
#### Scenario: Reopen after a restart
- **WHEN** a selected subfolder has a chat and the service restarts
- **THEN** the workspace list and chat resolve to the exact directory and not its parent
#### Scenario: Stale or unsafe folder
- **WHEN** the Code root changes, a component escapes, or a create collides
- **THEN** the operation fails without overwriting a folder or retargeting the chat

### Requirement: An even path
The path above the list SHALL have the same space on both sides of every arrow, and every folder in it SHALL be at least 48 dp high to tap.

#### Scenario: A short name
- **WHEN** the path goes through "app"
- **THEN** the space beside "app" is the same as beside a long name
