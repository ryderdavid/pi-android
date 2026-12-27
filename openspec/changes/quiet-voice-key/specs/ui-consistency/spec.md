## ADDED Requirements

### Requirement: Round buttons beside a message box
A round button beside a message box that can be pressed but is not the next step SHALL rest on the same flat disc as Send with nothing to send, and SHALL take the accent colour only while it is active.

#### Scenario: Mic at rest
- **WHEN** the assistant's message box is empty and voice is off
- **THEN** the mic stands on the flat disc in the muted text colour

#### Scenario: Listening
- **WHEN** the assistant listens
- **THEN** the button has the accent colour and shows a square, which sends what was said
- **AND** the strip above it ends in a cross, which drops it

### Requirement: Send and Stop can be found by name
Send and Stop in every message box SHALL be exposed to accessibility services as buttons with their name as content description, and as disabled when they cannot be pressed.

#### Scenario: Another app looks for Send
- **WHEN** there is text in any message box and an accessibility service looks for a button named "Send"
- **THEN** it finds exactly one, enabled and with a click action

#### Scenario: Message box shown as a picture
- **WHEN** Sessions shows the message box as a picture
- **THEN** it offers no button named "Send"
