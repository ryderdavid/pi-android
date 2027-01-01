## ADDED Requirements

### Requirement: Send has one name
The Send button of the start bar SHALL have the same accessibility name as Send in an open chat.

#### Scenario: Another app looks for Send
- **WHEN** an accessibility service looks for "Send" while the start bar has text
- **THEN** it finds the button that begins the chat
