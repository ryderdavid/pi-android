## MODIFIED Requirements

### Requirement: One line across projects
Studio SHALL present one board across projects with All, Needs you, Closed, project selection and search. Each matching change SHALL have one card; title opens detail and sessions, Beads and OpenSpec are directly reachable.

#### Scenario: Open by default
- **WHEN** the owner opens Changes
- **THEN** All shows each change once in stage order, including plans without chats or builds, with Closed initially folded on wide screens
- **AND** Feed remains available where offered and Tree remains reachable even on narrow screens

#### Scenario: Worktree and archive
- **WHEN** a worktree retains an old copy of an archived change and another repository uses the same name
- **THEN** the old copy does not reopen the archived change and the other repository's change remains independent

#### Scenario: Find old work
- **WHEN** the owner searches by feature, issue ID or build within a project
- **THEN** matching work remains findable even in folded groups or dated Closed history

#### Scenario: Narrow and wide
- **WHEN** looking across projects
- **THEN** the cover snaps horizontally between independently scrolling columns; the main display shares space between expanded columns with Closed initially folded
- **AND** tapping a heading folds any but the last open stage to a named bar with count; reopening preserves position, answers and notes

#### Scenario: Search and return
- **WHEN** a single stage matches or a related record is opened
- **THEN** the result is accessible without losing the board layout, and Back restores the board

### Requirement: Evidence for every stage
The board SHALL use In progress, Landed / tests pass, Deployed and Closed in order. Underlying build, installation and review history SHALL remain available.

#### Scenario: Partially released
- **WHEN** a change has code in a release but more implementation remains
- **THEN** it stays In progress with progress, outstanding work and the earlier release visible

#### Scenario: Not yet signed
- **WHEN** implementation has landed and is ready, queued or building
- **THEN** that status is visible and the build milestone in its history remains incomplete until a verified artifact contains the change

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
- **THEN** the change stays open at Deployed with the specific outstanding steps until all applicable checks pass

#### Scenario: Incomplete work
- **WHEN** tests failed on the landed revision, or tasks, fixes or unlanded work remain
- **THEN** show In progress irrespective of an earlier deployment

#### Scenario: No test record
- **WHEN** work is on main with nothing left to do and no test result was recorded for it
- **THEN** it takes the stage that its delivery proves, and its detail says that the tests are unverified

#### Scenario: Landing in the background
- **WHEN** a landing runs as a job and ends well with its checks passed
- **THEN** the changes among its commits count as tested

#### Scenario: Only the service changed
- **WHEN** the newest code of a change is verified at every required destination while no later app build has it
- **THEN** it is Deployed and its checklist can be answered

#### Scenario: Asking for a checklist
- **WHEN** the owner taps Get checklist
- **THEN** the card says at once that its chat was asked, also while that chat wakes, and a second tap sends nothing
- **AND** the button comes back with the reason when the chat cannot be reached

#### Scenario: Only real checklists need him
- **WHEN** a deployed change has no checklist yet
- **THEN** it does not count in Needs you, and its card still offers to ask for one

#### Scenario: Partial release
- **WHEN** a revision is landed without a failed test but a required destination is missing, stale, rolled back or unknown
- **THEN** show Landed / tests pass, never offer sign-off and identify the missing evidence

#### Scenario: All destinations
- **WHEN** every required destination has verified the revision
- **THEN** show Deployed with inline explicit checklist submission, keeping unmarked checks pending and problems editable
- **AND** show Closed only on confirmed closure with all applicable records and review requirements resolved
