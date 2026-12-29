## ADDED Requirements

### Requirement: Answer in place
The system SHALL let the owner answer the open checklist items of a change in its detail and deliver the answer to the chat that asked

#### Scenario: Send
- **WHEN** the owner marks items and presses the button
- **THEN** the chat receives one answer with what works, what does not with its note, and what still waits, and the owner stays in Changes

#### Scenario: A tap alone
- **WHEN** the owner only marks an item
- **THEN** nothing is sent, and the checklist in the chat shows the same mark

#### Scenario: Sent
- **WHEN** an answer was sent and the chat has not dealt with it yet
- **THEN** the items are shown as sent, are not counted under Needs you, and cannot be sent twice

#### Scenario: No longer open
- **WHEN** the checklist was answered or replaced meanwhile
- **THEN** nothing is sent and the detail shows the present state

#### Scenario: Not delivered
- **WHEN** the chat cannot be reached
- **THEN** the owner is told and his marks are kept

### Requirement: The way to the checklist
The system SHALL take the owner to the checklist itself when he opens it in its chat

#### Scenario: Far back
- **WHEN** the checklist is in a part of the chat that is not loaded yet
- **THEN** earlier messages are loaded until it is on screen

#### Scenario: Not there
- **WHEN** the chat has no such checklist
- **THEN** the owner is told
