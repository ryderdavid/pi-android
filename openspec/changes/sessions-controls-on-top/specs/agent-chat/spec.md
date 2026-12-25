## REMOVED Requirements

### Requirement: Agent beside the search field
**Reason**: The owner wants his whole row back.
**Migration**: See "Agent alone on the Sessions dock".

## ADDED Requirements

### Requirement: Agent alone on the Sessions dock
The system SHALL show a configured agent as the only content of a dock at the bottom of the Sessions list, with his head above its edge, and SHALL open his chat from anywhere on it. There SHALL be no dock when no agent is configured.

#### Scenario: Nothing new
- **WHEN** the owner opens Sessions
- **THEN** the dock shows his name, up to two lines of his latest message and its time

#### Scenario: Working
- **WHEN** he is working
- **THEN** the dock says what he is doing

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the dock shows the status and what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the dock says what is wrong

#### Scenario: Searching
- **WHEN** the owner searches
- **THEN** the dock gives its space to the results
