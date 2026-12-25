## REMOVED Requirements

### Requirement: Agent on the Sessions dock
**Reason**: The owner chose the agent beside the search field.
**Migration**: See "Agent beside the search field".

## ADDED Requirements

### Requirement: Agent beside the search field
The system SHALL show a configured agent as a round button left of the Sessions search field that opens his chat, and SHALL show what he says in a bubble above it only when he needs the owner, failed, has an unread message or cannot be reached. Sessions SHALL have neither when no agent is configured.

#### Scenario: Nothing new
- **WHEN** his latest message has been read
- **THEN** only the button is shown

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the button is ringed and the bubble shows the status and up to two lines of what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the bubble says what is wrong

#### Scenario: Searching
- **WHEN** the owner searches or the keyboard is open
- **THEN** the bubble gives its space to the results and the button stays
