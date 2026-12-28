## REMOVED Requirements

### Requirement: The card stays
**Reason**: The owner wants the Sessions page free of the Builds card.
**Migration**: The Changes tab remains accessible even when idle; last builds and active controls move there.

## MODIFIED Requirements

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

## ADDED Requirements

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
