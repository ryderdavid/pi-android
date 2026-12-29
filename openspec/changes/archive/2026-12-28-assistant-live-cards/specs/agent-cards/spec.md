## ADDED Requirements

### Requirement: Cards that load and save in the assistant's chat
Cards on the assistant's own screen SHALL load and save their data on the Mac without a turn of the assistant.

#### Scenario: Open a space
- **WHEN** the owner opens a space in the assistant's chat
- **THEN** its page opens with the present data, and what he ticks is saved on the Mac without a message

#### Scenario: Pictures
- **WHEN** a card shows a picture that his own picture search found
- **THEN** it loads by itself, and a picture whose address came from a mail waits for a tap

#### Scenario: Refused
- **WHEN** a package refuses a change
- **THEN** the card says why, and the change is not sent again

#### Scenario: The Mac is away
- **WHEN** the assistant's process cannot be reached
- **THEN** the change is kept on the phone and saved when it is back

#### Scenario: Older Mac
- **WHEN** the daemon does not know such calls
- **THEN** the card says that the Mac needs an update
