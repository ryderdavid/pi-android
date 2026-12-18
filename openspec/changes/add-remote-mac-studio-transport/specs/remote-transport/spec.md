## ADDED Requirements

### Requirement: Authenticated Studio connection
The system SHALL require authorization before accessing files or creating processes and expose its remote endpoint only through the tailnet.
#### Scenario: Cold start
- **WHEN** a paired client selects a configured workspace
- **THEN** health, session creation and WSS attach succeed and a real SDK turn streams into the existing transcript
#### Scenario: Invalid credentials
- **WHEN** HTTP or a WebSocket upgrade lacks a valid bearer
- **THEN** the daemon returns 401 before reading a workspace or spawning a process

### Requirement: Continuity
The system SHALL keep remote sessions alive across mobile disconnects and recover without duplicating commands or transcript rows.
#### Scenario: Network handoff
- **WHEN** the client reconnects after envelope 1420 during a turn
- **THEN** buffered frames starting with 1421 arrive once in order before live frames
#### Scenario: Eviction
- **WHEN** the next needed envelope is no longer buffered
- **THEN** the client obtains a fresh transcript and resumes after its snapshot cursor

### Requirement: Target parity
The client SHALL preserve local Ubuntu and native Termux, provide explicit target selection, and retain the remote workspace, terminal, diffs, virtual TUI and queue controls.
#### Scenario: Offline
- **WHEN** the remote host is unreachable and the user confirms a switch
- **THEN** the local runtime opens with independent state and no command is rerouted silently
#### Scenario: Active turn
- **WHEN** the user steers and queues a follow-up while connected
- **THEN** the host receives each command once and reports resulting changes against the selected Mac workspace
