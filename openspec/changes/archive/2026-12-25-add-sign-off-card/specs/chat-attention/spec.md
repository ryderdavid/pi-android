## ADDED Requirements

### Requirement: A chat can wait for something the owner has to do
A Pi package SHALL be able to keep its chat among those that need the owner until it releases it, with a short text and a number of open items. Opening the chat, marking all as read or starting a new turn MUST NOT clear it.

#### Scenario: Opened but not done
- **WHEN** the owner opens a chat with a sign-off of four items and leaves without answering
- **THEN** the chat still needs the owner, and its row says that four are left to check

#### Scenario: Another question in between
- **WHEN** the owner asks something else in that chat and gets a reply
- **THEN** the chat still needs the owner for the sign-off

#### Scenario: Settled
- **WHEN** the last item is settled or the sign-off is dropped
- **THEN** the chat no longer needs the owner, on every device

#### Scenario: Archived
- **WHEN** the owner archives the chat
- **THEN** it no longer needs the owner

#### Scenario: Fewer items left
- **WHEN** the number of open items changes
- **THEN** the row shows the new number, and the phone does not notify again

#### Scenario: Daemon rollout
- **WHEN** the chat moves to a new daemon, or an older daemon still writes the record
- **THEN** no chat's reminder is lost
