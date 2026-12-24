## ADDED Requirements

### Requirement: Agent on the Sessions dock
The system SHALL show a configured agent as the top row of the dock at the bottom of the Sessions list, with the character's head above the dock's edge in every state, and SHALL open the agent's chat from anywhere on the row. Sessions SHALL be unchanged when no agent is configured.

#### Scenario: Nothing new
- **WHEN** the owner opens Sessions
- **THEN** the agent's name, latest message in one line and its time are directly above the filters

#### Scenario: Needs the owner
- **WHEN** the agent asks something or fails
- **THEN** the row shows the status and up to two lines of what he said

#### Scenario: Searching
- **WHEN** the owner searches or the keyboard is open
- **THEN** the row gives its space to the results and returns afterwards

#### Scenario: Last session
- **WHEN** the owner scrolls to the end of the list
- **THEN** the last row is fully visible above the dock
