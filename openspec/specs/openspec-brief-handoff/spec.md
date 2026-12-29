# openspec-brief-handoff Specification

## Purpose

Turns one build brief the owner approved in a conversation into a prepared OpenSpec change on the Mac, without losing, replacing or inventing any part of the plan.

## Requirements

### Requirement: Canonical repository selection
The system SHALL resolve the repository a brief names only against the projects the Mac offers.

#### Scenario: Absolute path of a known repository
- **WHEN** a brief contains the absolute path of a known repository, or its path under a former code folder
- **THEN** the matching authorized repository is identified without discarding the approved planning content

#### Scenario: Unknown repository
- **WHEN** a brief names a path or folder that is not one of the Mac's projects
- **THEN** nothing is preselected from it, that path is never used as a destination, and choosing another repository is shown as a correction the owner must accept

### Requirement: Explicit change-name correction
The system SHALL preserve the original change name, disclose any replacement, and apply one name rule on the phone and the Mac that OpenSpec also accepts.

#### Scenario: Name too long
- **WHEN** a proposed change name exceeds 48 characters
- **THEN** the owner sees the original and a suggested valid name cut at a word boundary, and must accept the correction before setup

#### Scenario: Name OpenSpec would reject
- **WHEN** a change name ends in a hyphen or contains two hyphens in a row
- **THEN** it is refused before anything is created

#### Scenario: Correction not accepted
- **WHEN** a setup confirmation does not carry the owner's acceptance of the correction
- **THEN** the Mac refuses it and creates nothing

### Requirement: Selected brief identity
The system SHALL bind each setup request to the exact assistant brief the owner selected.

#### Scenario: Later unrelated reply or brief
- **WHEN** another reply, or a brief for a different change, appears after the selected card
- **THEN** the selected brief is still the one previewed

#### Scenario: Newer version of the same plan
- **WHEN** a later assistant reply contains another brief with the same change name or title
- **THEN** the older card is reported as superseded and nothing can be created from it

#### Scenario: Card no longer in the conversation
- **WHEN** the selected card is not in an assistant reply of the current conversation
- **THEN** the selection is reported as stale and no other card is used in its place

#### Scenario: Conversation moves on after the preview
- **WHEN** the conversation or the repository changes between preview and confirmation
- **THEN** the confirmation is refused and a new preview is required

### Requirement: Actionable planning diagnostics
The system SHALL name each missing or invalid field of a brief and say how to correct it.

#### Scenario: Incomplete or malformed brief
- **WHEN** a brief has malformed data, duplicate requirements, missing scenarios or missing tasks
- **THEN** the preview lists every affected field, is marked blocked, and offers nothing to confirm

#### Scenario: Asking for the missing information
- **WHEN** the owner chooses to have a blocked brief completed
- **THEN** a message naming the affected fields is placed in the composer and is not sent

### Requirement: Substantive proposal generation
The system SHALL produce a proposal describing motivation, approved scope, capabilities, exclusions and impact.

#### Scenario: Adequately specified brief
- **WHEN** an adequately specified brief is prepared
- **THEN** proposal.md contains the agreed change and no quoted conversation excerpts

#### Scenario: No exclusions stated
- **WHEN** the brief names no exclusions
- **THEN** proposal.md says that none were stated instead of inventing any

### Requirement: Substantive design generation
The system SHALL preserve implementation decisions, constraints, trade-offs and verification considerations.

#### Scenario: Design information present
- **WHEN** the approved brief provides sufficient design information
- **THEN** design.md records those decisions without unrelated scope or invented repository details

### Requirement: Testable capability deltas
The system SHALL generate capability-specific delta specifications with observable acceptance scenarios.

#### Scenario: Several capabilities
- **WHEN** approved requirements name different capabilities
- **THEN** each capability gets its own specification containing only its requirements, with testable WHEN and THEN scenarios

#### Scenario: No capability named
- **WHEN** a requirement names no capability
- **THEN** it is written under a capability with the change's name

### Requirement: Actionable implementation tasks
The system SHALL produce ordered unchecked implementation and verification tasks.

#### Scenario: Complete change
- **WHEN** a complete change is prepared
- **THEN** tasks.md lists the approved tasks in order plus the check of every scenario, all unchecked, without importing unrelated discussion

### Requirement: Transparent preview
The system SHALL show planning completeness and the actual proposed artifacts before approval.

#### Scenario: Inspecting before creating
- **WHEN** the owner opens the handoff preview
- **THEN** the owner can read each proposed file, the outstanding blockers and any identifier corrections, and nothing has been created

### Requirement: Explicit setup authorization
The system SHALL prepare only the reviewed destination and approved planning content.

#### Scenario: Confirming a fresh preview
- **WHEN** the owner confirms a fresh preview
- **THEN** the isolated checkout and tracking records are created without starting implementation or automatically sending a prompt

#### Scenario: Repeated or expired confirmation
- **WHEN** a confirmation is repeated or arrives after the preview expired
- **THEN** it is refused and creates nothing

### Requirement: Strict readiness verification
The system SHALL require successful strict validation and machine-readable OpenSpec apply readiness before reporting a change as ready for implementation.

#### Scenario: Validation or apply blocked
- **WHEN** strict validation fails or apply is blocked
- **THEN** the change stays visibly blocked with the reported problems and is not presented as ready

#### Scenario: Unusable OpenSpec output
- **WHEN** the OpenSpec command is missing or returns no usable output
- **THEN** the change is reported as blocked because it could not be checked, never as ready

### Requirement: Preserved review authority
The system SHALL retain the independent Beads review gate and explicit implementation authorization.

#### Scenario: Ready is not started
- **WHEN** all generated planning artifacts pass validation
- **THEN** readiness is reported, the review task still blocks the implementation task, and setup approval is not treated as permission to implement

### Requirement: Work is tracked on the repository's own board
The system SHALL track a prepared change on the Beads board of its repository, SHALL create that board when the repository has none, and SHALL NOT use the personal board instead.

#### Scenario: Repository with a board
- **WHEN** the owner sets up a brief in a repository that has a Beads board
- **THEN** its epic and tasks are created on that board

#### Scenario: Repository without a board
- **WHEN** the owner sets up a brief in a repository without a Beads board
- **THEN** the preview says that a board will be created, and confirming creates it with the epic and tasks

#### Scenario: Git is left alone
- **WHEN** a board is created in a repository with staged and unstaged changes
- **THEN** its commits, staged files and Git settings are the same as before

#### Scenario: Board cannot be created
- **WHEN** creating the board fails
- **THEN** the setup fails, no partial board remains and no issue is put on another board

### Requirement: The owner chooses whether the first message is a goal
The system SHALL let the owner choose, before creating, whether the first message is written as a goal, SHALL start with that choice off, and SHALL NOT send the message.

#### Scenario: Goal chosen
- **WHEN** the owner turns the goal on and creates the change
- **THEN** the composer holds an unsent message that starts with `/goal` and names a checkable end

#### Scenario: Goal not chosen
- **WHEN** the owner leaves the goal off
- **THEN** the composer holds the ordinary unsent message

### Requirement: Earlier projects keep their board
The system SHALL read the progress of a prepared project from the board it was recorded on.

#### Scenario: A board is added later
- **WHEN** a project was prepared on the personal board and its repository later gets its own board
- **THEN** the project's issues are still shown

### Requirement: The chosen repository is in sight
When the list of repositories is long, the setup SHALL show the chosen repository above the search and the list, and SHALL say so when none is chosen.

#### Scenario: Chosen by the brief
- **WHEN** the setup opens with a repository that is far down the list
- **THEN** it is shown as chosen above the list without scrolling the list

#### Scenario: Another one is chosen
- **WHEN** the owner taps another repository
- **THEN** it takes the place above the list, and the list keeps its order and position
