# change-tracking Specification

## Purpose

Let the owner find a feature across Studio projects and follow it from planning through verified closeout, independently of chats.

## Requirements

### Requirement: One line across projects
Studio SHALL offer a top-level Changes view instead of the Builds card on Sessions, with Open, Needs you, Closed, project selection and search.

#### Scenario: Open by default
- **WHEN** the owner opens Changes
- **THEN** open changes across repositories appear once at their current stage, latest stage first, including plans with no chat or prior build
- **AND** Feed remains available where offered and Tree remains reachable even on narrow screens

#### Scenario: Worktree and archive
- **WHEN** a worktree retains an old copy of an archived change and another repository uses the same name
- **THEN** the old copy does not reopen the archived change and the other repository's change remains independent

#### Scenario: Find old work
- **WHEN** the owner searches by feature, issue ID or build within a project
- **THEN** matching work remains findable even in folded groups or dated Closed history

### Requirement: Evidence for every stage
The system SHALL show Planned, In work, On main, Built, Installed and Closed as distinct milestones and identify outstanding work, unknowns and inapplicable stages.

#### Scenario: Partially released
- **WHEN** a change has code in a release but more implementation remains
- **THEN** it stays In work with progress, outstanding work and the earlier release visible

#### Scenario: Not yet signed
- **WHEN** implementation has landed and is ready, queued or building
- **THEN** that status is visible and Built remains incomplete until a verified artifact contains the change

#### Scenario: Partial installation
- **WHEN** a signed build exists and only one of two required targets is verified
- **THEN** the detail names the remaining target and does not claim complete installation

#### Scenario: Release history survives
- **WHEN** another version replaces a build or a rollout is reversed
- **THEN** previous release evidence stays accessible and is distinguished from the current target state

#### Scenario: Missing integration
- **WHEN** a project has no release records
- **THEN** unproven release steps are unknown and only explicitly unnecessary steps are skipped

#### Scenario: Installed but open
- **WHEN** installation is verified but sign-off, an issue, archiving or a required push remains
- **THEN** the change stays open with the specific outstanding steps until all applicable checks pass

### Requirement: Needs you narrows the line
The system SHALL count distinct open changes awaiting an explicit owner response and filter the same line in place without repeating any change in an attention section.

#### Scenario: Several requests
- **WHEN** one installed change has two waiting checks and one planned change awaits approval
- **THEN** Needs you counts two and shows each at its own stop with the reason, respecting project and search filters

#### Scenario: Not a request
- **WHEN** work is merely ready to build, has an unread update or is blocked without an owner decision
- **THEN** it does not contribute to the count

#### Scenario: New and seen
- **WHEN** a new request arrives
- **THEN** Changes gains a dot independent of Feed until a fresh Changes view is seen, and seeing it does not settle the request

#### Scenario: Answer or withdrawal
- **WHEN** the last outstanding request for a change is resolved or withdrawn
- **THEN** the change leaves the filter without being marked closed and zero matches show an empty state with a route back to Open

### Requirement: One detail from any stop
A tap SHALL open the same change detail with dated milestones, remaining actions, change document, associated Beads issues and all known linked chats.

#### Scenario: Follow an old conversation
- **WHEN** the owner opens an archived planning chat from a closed change with more than eight chats
- **THEN** the chat opens in its own workspace and returning restores the selection, filters and scroll position

#### Scenario: No available chat
- **WHEN** a linked folder is unavailable
- **THEN** detail explains the gap and offers a new contextual draft where possible without sending it

#### Scenario: Report a problem
- **WHEN** the owner reports a problem on one current sign-off item
- **THEN** the originating checklist receives that response only, other checks still wait, and the change remains open

#### Scenario: Offline or partial data
- **WHEN** a required source becomes unreadable
- **THEN** the owner sees the gap, other repositories remain usable and stale actions cannot be submitted

### Requirement: Slow projects cannot block Changes

The Mac SHALL return displayable rows before the slowest repository finishes and keep the last usable result available while refreshing.

#### Scenario: First visit with slow worktrees
- **WHEN** an unrelated project is still reading worktrees and plans are available
- **THEN** the installed app receives rows with loading false and missing evidence is marked incomplete

#### Scenario: Refresh in progress
- **WHEN** the next scan is slow or one project fails
- **THEN** existing rows stay readable, failures are identified, and concurrent reads do not start duplicate scans

### Requirement: Sign-off follows verified availability
Changes SHALL expose and accept outstanding release checks only with verified delivery, at the Installed stop, independently of ordinary questions and build controls.
#### Scenario: Only planned, on main, signed or partially installed
- **WHEN** a checklist exists but any required installation is unverified
- **THEN** it neither prompts nor counts in Needs you or the dot, an answer is rejected, and unrelated earlier actions remain available
#### Scenario: Direct delivery
- **WHEN** the assistant is running the relevant package version or a matching direct activation receipt exists
- **THEN** the change can offer sign-off at Installed without a phone build
#### Scenario: Mixed release
- **WHEN** only the Mac part changes
- **THEN** the verified phone part is preserved and the new Mac part must be verified before sign-off
#### Scenario: Rollback
- **WHEN** a target moves back before the change
- **THEN** waiting checks stop being actionable without marking them answered

### Requirement: Even spacing in change details
The cards in a change's details SHALL be separated by the same gap.

#### Scenario: Document and issues cards
- **WHEN** the owner opens a change's details
- **THEN** the gap between "Change document" and "Beads issues" equals the gap between the other cards

### Requirement: Answer in place
The system SHALL let the owner answer the open checklist items of a change in its detail and deliver the answer to the chat that asked

#### Scenario: Send
- **WHEN** the owner marks items and presses the button
- **THEN** the chat receives one answer with what works, what does not with its note, and what still waits, and the owner stays in Changes

#### Scenario: A tap alone
- **WHEN** the owner only marks an item
- **THEN** nothing is sent, and the checklist in the chat shows the same mark

#### Scenario: Sent
- **WHEN** an answer was sent and the chat has not dealt with it yet
- **THEN** the items are shown as sent, are not counted under Needs you, and cannot be sent twice

#### Scenario: No longer open
- **WHEN** the checklist was answered or replaced meanwhile
- **THEN** nothing is sent and the detail shows the present state

#### Scenario: Not delivered
- **WHEN** the chat cannot be reached
- **THEN** the owner is told and his marks are kept

### Requirement: The way to the checklist
The system SHALL take the owner to the checklist itself when he opens it in its chat

#### Scenario: Far back
- **WHEN** the checklist is in a part of the chat that is not loaded yet
- **THEN** earlier messages are loaded until it is on screen

#### Scenario: Not there
- **WHEN** the chat has no such checklist
- **THEN** the owner is told

### Requirement: What was closed today is on the line
The line of changes SHALL begin with a stop for what was closed today, if anything was, and a tap on it SHALL show what is closed.

#### Scenario: Two closed today
- **WHEN** two changes were closed today
- **THEN** the first stop says "Closed" and "2 today"
