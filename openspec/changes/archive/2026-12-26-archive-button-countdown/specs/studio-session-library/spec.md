## MODIFIED Requirements

### Requirement: Archive the open chat by asking
The agent SHALL be able to archive only its own current chat, and only after the owner approves a card.

#### Scenario: Approved
- **WHEN** the owner approves and the reply ends
- **THEN** the phone leaves the chat, shows Undo with a ten-second countdown, and the chat is then archived

#### Scenario: Declined or no app attached
- **WHEN** the owner declines, or no app is attached to ask
- **THEN** nothing is archived

#### Scenario: Phone disconnects during the countdown
- **WHEN** the phone loses its connection after the reply ends
- **THEN** the chat is still archived

### Requirement: Archive the open chat from its menu
The chat menu SHALL offer Archive for a saved chat that is not replying, with the same leave and Undo.

#### Scenario: Undo
- **WHEN** the owner taps Undo before the ten-second countdown ends
- **THEN** the chat is not archived and stays in the Sessions drawer

#### Scenario: Leaving fails
- **WHEN** a new chat cannot be opened
- **THEN** the owner stays in the chat, is told why, and the chat is not archived

#### Scenario: Countdown
- **WHEN** the drawer shows Undo for an archive
- **THEN** the bar shows the seconds left, and it closes when the archive takes effect
