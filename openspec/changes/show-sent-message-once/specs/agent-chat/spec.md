## ADDED Requirements

### Requirement: A sent message is shown once
The system SHALL show each message the owner sends in the assistant's chat once at every moment, from sending it until it is part of the conversation.

#### Scenario: Shown before the send is answered
- **WHEN** the conversation from the Mac contains the message before the Mac has answered the send request
- **THEN** the phone's own copy is not drawn beside it

#### Scenario: Turned down afterwards
- **WHEN** the Mac turns down a message that it had already shown
- **THEN** the message is shown once, as not sent
