## ADDED Requirements

### Requirement: Independent modes
Android SHALL preserve independent Knowledge and Projects navigation, conversations and running work.
#### Scenario: Read while a job runs
- **WHEN** the owner switches to Knowledge and back during a project turn
- **THEN** the project transcript, terminal and navigation are retained and Knowledge messages do not appear in the project
#### Scenario: New pairing
- **WHEN** a paired reader opens Knowledge
- **THEN** the configured Knowledge root is used without requiring a repository selection

### Requirement: Briefings and retrieval
Studio SHALL use authenticated control routes for validated Heartbeat cards and allowlisted read-only MCP search.
#### Scenario: Opening a briefing
- **WHEN** the reader opens an unread card
- **THEN** a new Knowledge conversation has the seed context and source references and the card remains opened after a restart
#### Scenario: Unavailable source
- **WHEN** a configured source is offline
- **THEN** the client shows it is unavailable without inventing results

### Requirement: Project visibility and promotion
The system SHALL inspect live OpenSpec and Beads data and require consent for each handoff stage.
#### Scenario: Consent
- **WHEN** a reader previews promotion
- **THEN** there is no write or execution before approval and approving preparation alone cannot launch a job
#### Scenario: Confirmed preparation
- **WHEN** the owner approves a valid handoff
- **THEN** an isolated worktree, OpenSpec seed, Beads dependencies and an independent session are created without modifying the original working files

#### Scenario: Stale preparation
- **WHEN** the owner opens a preview and its conversation or base commit changes
- **THEN** approval is rejected without creating files or tasks and a new preview is required

#### Scenario: Restored project
- **WHEN** a reader returns to a prepared worktree
- **THEN** the project inspector shows the owning board's review dependency and the current Git branch

### Requirement: Source privacy
The system SHALL separate user-initiated public web search from private retrieval and scheduled monitoring.
#### Scenario: Changing providers
- **WHEN** a reader chooses Web with a private query in another source
- **THEN** the search field is cleared and no query is submitted to Exa until the reader supplies new text and requests a search
#### Scenario: Repeated source poll
- **WHEN** the same pull request update or research result is received twice
- **THEN** the original card and its read state are preserved

#### Scenario: No matches
- **WHEN** Fastmail returns an empty mail or calendar array
- **THEN** the reader reports no matches and the watcher creates no briefing

#### Scenario: Provider configuration error
- **WHEN** mail authentication fails or the calendar service has no CalDAV configuration
- **THEN** Android distinguishes those failures, never shows raw server errors, and clears the message when the reader changes sources

### Requirement: Native ceramic continuity
The fork SHALL use existing Pi controls and theme tokens for reader, project, target and consent surfaces.
#### Scenario: Changing posture
- **WHEN** the user unfolds with a file or the project sheet open
- **THEN** the active file or sheet remains visible and the assistant conversation remains independent
#### Scenario: Reviewing a source
- **WHEN** the user views an abbreviated search result
- **THEN** the citation and original excerpt remain available and adding it to a draft does not send it

### Requirement: Hosted Fastmail access
A configured hosted connection SHALL use an owner-controlled credential on the Mac, allow only read-only searches and reject an unrecognized destination.
#### Scenario: Missing credential
- **WHEN** the hosted provider cannot authenticate
- **THEN** the source reports a failure without exposing a secret or querying the legacy provider
