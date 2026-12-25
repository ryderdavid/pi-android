## REMOVED Requirements

### Requirement: Agent alone on the Sessions dock
**Reason**: The dock is a pill that becomes the message box.
**Migration**: See "Agent pill in Sessions" and "The pill becomes the message box".

## ADDED Requirements

### Requirement: Agent pill in Sessions
The system SHALL show a configured agent in a floating pill at the bottom of the Sessions list, with the width, corners, height and place of the message box in his chat and with his head above its edge, and SHALL open his chat from anywhere on it. There SHALL be no pill when no agent is configured or while searching.

#### Scenario: Nothing new
- **WHEN** the owner opens Sessions
- **THEN** the pill shows his name, his latest message in one line and its time

#### Scenario: Working
- **WHEN** he is working
- **THEN** the pill says what he is doing

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the pill shows the status and what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the pill says what is wrong

#### Scenario: Last session
- **WHEN** the owner scrolls to the end of the list
- **THEN** the last row is fully visible above the pill

### Requirement: The pill becomes the message box
While the Sessions drawer moves over the agent's chat, the pill SHALL stay in place and turn into the message box as the drawer leaves, and back as it arrives, following a finger as well as a tap. The character SHALL NOT travel across the screen.

#### Scenario: Tap
- **WHEN** the owner taps the pill
- **THEN** the drawer slides away while the pill stays and becomes the message box

#### Scenario: Swipe back
- **WHEN** the owner pulls the drawer in part way over his chat and lets it go back
- **THEN** the message box begins to turn into the pill and returns, with any draft unchanged
