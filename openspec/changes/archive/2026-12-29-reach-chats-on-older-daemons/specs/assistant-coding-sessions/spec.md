## ADDED Requirements

### Requirement: A reply arrives wherever the session is
A reply of the assistant to a coding session SHALL reach it also while an older daemon has it. It MUST NOT be lost, and the assistant SHALL be told truthfully whether it arrived or waits.

#### Scenario: Idle on an older daemon
- **WHEN** the session is idle there and the newer daemon is full
- **THEN** the newer daemon ends its longest idle chat, takes the session over and delivers the reply

#### Scenario: Working on an older daemon
- **WHEN** the session works there
- **THEN** the reply is kept, also over a restart, and delivered when the session can be taken over

#### Scenario: Nothing can be ended
- **WHEN** every chat of the newer daemon is in use
- **THEN** none is ended, and the session stays where it is until there is room
