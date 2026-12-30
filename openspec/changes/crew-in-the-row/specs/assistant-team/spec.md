## ADDED Requirements

### Requirement: Who is at work stands beside him
While a specialist works, needs the owner or has finished within five minutes, the assistant's chat SHALL show it beside the assistant, all of the same size and at equal distances. A tap on it SHALL open its conversation.

#### Scenario: Work is handed out
- **WHEN** the assistant hands work to two specialists
- **THEN** he and both stand centred in one row, and Team stays where it was

#### Scenario: One needs the owner
- **WHEN** a specialist asks the owner something
- **THEN** it stands first after the assistant and is marked

#### Scenario: He cannot be reached
- **WHEN** the Mac cannot be reached
- **THEN** he is large and his plate says so

### Requirement: Work that is passed on has a line
Work that the assistant passes on to a conversation that is there already SHALL have the same line in his chat as new work.

#### Scenario: Something more for the same specialist
- **WHEN** he adds something to an open conversation
- **THEN** a line under his words names it and opens it
