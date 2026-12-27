## ADDED Requirements

### Requirement: A watch can be checked now
The card SHALL let the owner check an active watch at once and SHALL say that it is checking and when it was last checked, also when nothing changed.

#### Scenario: No change
- **WHEN** he checks now and nothing changed
- **THEN** the card shows the time of that check, and the chat gets no message

#### Scenario: Pi is busy
- **WHEN** he presses it while Pi works
- **THEN** the card says that it checks when Pi is free

### Requirement: Past checks can be read
The card SHALL show the last checks with their time and what they found, when the owner unfolds them.

#### Scenario: One failed
- **WHEN** a check gave no result
- **THEN** its line says that it failed

### Requirement: Older parts keep working
The card SHALL leave out what the installed package can't do.

#### Scenario: Older card
- **WHEN** a card carries no change action
- **THEN** there is no button for it
