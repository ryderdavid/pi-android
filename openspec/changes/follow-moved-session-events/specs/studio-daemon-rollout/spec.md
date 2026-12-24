## MODIFIED Requirements

### Requirement: Clients follow a moved session
A client attached to a session that moves SHALL reconnect to the same session ID on the new daemon and show the conversation unchanged, without an error or a lost draft. After the move it SHALL show new activity as it happens, whatever the event numbering of the new process. A position in the event stream of one process MUST NOT be used to resume the stream of another.

#### Scenario: Phone attached during the move
- **WHEN** the owner is viewing a session when it moves
- **THEN** the phone briefly reconnects, then shows the same conversation, and the composer text is kept

#### Scenario: Message after the move
- **WHEN** the owner sends a message in a session that has moved, without restarting the app
- **THEN** the working indicator and the reply appear as they happen

#### Scenario: Phone offline during the move
- **WHEN** the phone reconnects after the move with a position from the old process that is also a valid number in the new one
- **THEN** it reads the session's current state again instead of resuming from that position
