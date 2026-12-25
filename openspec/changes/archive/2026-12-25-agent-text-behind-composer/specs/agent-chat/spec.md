## ADDED Requirements

### Requirement: Conversation behind the message box
The agent's conversation SHALL pass behind the message box at full strength up to its edge, and its newest message SHALL rest above the box, with the keyboard open or closed and however tall the box is.

#### Scenario: Scrolling
- **WHEN** the owner scrolls up in the conversation
- **THEN** text is visible right up to the box's rounded corners

#### Scenario: Newest message
- **WHEN** the conversation is at its end and the box grows or the keyboard opens
- **THEN** the whole newest message stays visible above the box
