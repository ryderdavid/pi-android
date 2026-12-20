## ADDED Requirements

### Requirement: Scratch is pinned first and folded by default
When connected to a Mac Studio, the Sessions drawer SHALL always list **Scratch** as the first project folder (even when it contains no sessions) and SHALL NOT allow Scratch to be removed. Scratch SHALL start folded unless Scratch is the current session's workspace or the owner explicitly taps to unfold it.

#### Scenario: Active session in a coding project
- **WHEN** the active session is in `pi-android` and the owner opens the Sessions drawer
- **THEN** `Scratch` appears first and is folded, and `pi-android` appears directly below it unfolded and marked `Current`

#### Scenario: Active session in Scratch
- **WHEN** the active session is in `Scratch` and the owner opens the Sessions drawer
- **THEN** `Scratch` appears first, unfolded and marked `Current`, and other projects follow directly below it

#### Scenario: Empty Scratch folder
- **WHEN** `Scratch` has zero sessions and the owner is not filtering by search or Named
- **THEN** `Scratch` still appears first in the drawer so the owner can tap its `+` button to start a Scratch session

#### Scenario: Manual unfold while in another project
- **WHEN** the active session is in `pi-android` and the owner taps the `Scratch` header
- **THEN** `Scratch` unfolds to show its sessions, and tapping it again folds it back

### Requirement: Plain per-project new-session button on folder headers
Each available project folder header in the Sessions drawer SHALL include a plain `+` icon button (not the glowing orb) beside its count and collapse chevron. Tapping that `+` button SHALL start a new session in that project and open Chat without interrupting turns running in other projects.

#### Scenario: New session in another project
- **WHEN** the active session is in `pi-android` (idle or running a turn) and the owner taps `+` on the `VoiceBar` folder header
- **THEN** the app opens a fresh session in `VoiceBar`, navigates to Chat, and leaves any running turn in `pi-android` undisturbed

#### Scenario: New session in current idle project
- **WHEN** the active session is idle in `pi-android` and the owner taps `+` on the `pi-android` folder header
- **THEN** the app starts a new session in `pi-android` in place and navigates to Chat

#### Scenario: Unavailable folder
- **WHEN** a project folder in the drawer is marked `Unavailable`
- **THEN** its header does not offer a `+` button

### Requirement: Sort non-pinned projects by recency or alphabetically
The Sessions drawer SHALL allow sorting all projects below Scratch and the current project either by **Recency** (most recent activity first, the default) or **Alphabetically** (case-insensitive A–Z), via a toggle pill in the bottom filter strip. Changing the project sort SHALL NOT move Scratch or the current project out of the top slots.

#### Scenario: Switch to alphabetical order
- **WHEN** the owner taps the project sort pill from `Projects: Recent` to `Projects: A–Z`
- **THEN** `Scratch` remains first, the current project remains second, and all remaining projects below them reorder alphabetically A–Z

#### Scenario: Sort preference persists across drawer reopens
- **WHEN** the owner selects `Projects: A–Z`, closes the drawer, and reopens it during the same app session
- **THEN** the projects below Scratch and the current project remain sorted A–Z

### Requirement: Session cards are indented inside project folders
In the grouped Sessions list (when not showing flat search results), session cards and empty-project placeholders SHALL be indented beneath their folder header with a subtle vertical guide rail aligned to the folder icon, while keeping their right edge aligned with the header.

#### Scenario: Expanded project folder
- **WHEN** a project folder is unfolded in the Sessions drawer
- **THEN** its session cards are visually indented under the folder header with a vertical guide rail, and threaded fork connectors render cleanly inside that indent
