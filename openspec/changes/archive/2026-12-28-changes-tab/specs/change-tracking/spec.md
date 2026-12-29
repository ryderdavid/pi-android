## Purpose

Let the owner find a feature across Studio projects and follow it from planning through verified closeout, independently of chats.

## ADDED Requirements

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
