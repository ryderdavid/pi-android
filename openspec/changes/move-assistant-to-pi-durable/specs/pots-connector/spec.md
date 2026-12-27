## ADDED Requirements

### Requirement: Pots as a connector
Pots SHALL work as the personal agent through the contract of `add-agent-connectors`, without code for it in the daemon or the app.

#### Scenario: Chat
- **WHEN** Pots is the active service and the owner writes to it
- **THEN** the answer appears in the agent's chat, with cards, and with a notification under the same rules as before

#### Scenario: Something Pots does not offer
- **WHEN** the owner opens the agent's page
- **THEN** there are no rows or buttons for clearing the chat or a live screen

### Requirement: Each message counts once
A message of the owner SHALL reach the assistant once, and an answer SHALL appear once, also when either side restarts.

#### Scenario: Restart between sending and storing
- **WHEN** Pots stops after a message arrived and before it was stored
- **THEN** the message is handed over after the restart and is acted on once

#### Scenario: Connection lost
- **WHEN** the connection is down while the assistant writes
- **THEN** his messages appear afterwards once and in order

### Requirement: Stop
The owner SHALL be able to stop what the assistant is doing.

#### Scenario: Stop with helpers at work
- **WHEN** the owner presses Stop while the assistant and its helpers work
- **THEN** all of them stop, and the next message is answered normally

### Requirement: Only the Mac can connect
The connection SHALL be reachable only from the Mac and SHALL need a token, which neither the phone nor a log receives.

#### Scenario: Wrong token
- **WHEN** a program connects without the right token
- **THEN** it is refused and learns nothing about the conversation
