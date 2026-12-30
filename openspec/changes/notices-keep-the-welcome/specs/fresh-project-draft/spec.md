# Spec Delta

## ADDED Requirements

### Requirement: Notes do not end the empty chat
The project row SHALL stay in a new chat until the conversation starts. A note from Pi or an extension SHALL NOT count as conversation, and SHALL stay visible beside the project row.

#### Scenario: An extension reports something when the session opens
- **WHEN** a new chat's session is ready and an extension writes a note into it
- **THEN** the note is shown and the project row is still there to be tapped

#### Scenario: Keyboard open
- **WHEN** the keyboard leaves too little room for the greeting
- **THEN** the project row is whole, and the notes scroll in the space above it

#### Scenario: First message
- **WHEN** the owner sends the first message
- **THEN** the project row is gone and the notes stand above the message
