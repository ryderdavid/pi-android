## ADDED Requirements

### Requirement: See him drive in the chat
While the agent uses his browser or desktop, his chat SHALL show his live screen without being asked.

#### Scenario: He starts
- **WHEN** the agent opens a page in his browser while his chat is on screen
- **THEN** his live screen appears above the message box and follows what he does

#### Scenario: He asks about what is there
- **WHEN** he stops with a question
- **THEN** the live screen stays for the owner to look at

#### Scenario: Full screen
- **WHEN** the owner taps it
- **THEN** the full screen opens, where he can take control, and the tap does nothing on the agent's screen

#### Scenario: Closed
- **WHEN** the owner closes it
- **THEN** it does not return until the agent has stopped using his screen and starts again

#### Scenario: Not driving
- **WHEN** the agent works without his screen, or has finished some minutes ago
- **THEN** nothing is shown and his computer is not kept awake

#### Scenario: Screenshots
- **WHEN** the owner asks to see what the agent is doing
- **THEN** the agent knows that his screen is already visible and says so
