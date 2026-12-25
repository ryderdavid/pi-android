## ADDED Requirements

### Requirement: Claimed beads name their chat
The project list SHALL show every bead in progress, under its change or in a card of its own, with the chat that claimed it and a button that opens that chat.
#### Scenario: Claimed bead of a change
- **WHEN** a chat claimed a bead of an open change
- **THEN** the bead is listed under that change with the chat's name, and says when that chat is working now or waiting for the owner
#### Scenario: Chat not known
- **WHEN** a bead is in progress and no chat is known to have claimed it
- **THEN** the list says so and offers a new chat with a draft that names the bead, and nothing is sent

### Requirement: All work from any chat
While a change is active the live cards SHALL offer the project list below it, and a way back.
#### Scenario: Open and return
- **WHEN** the owner taps the row for all work, then Back
- **THEN** the project list replaces the cards, and the cards return as they were

### Requirement: Another chat on the same spec
The card of the active change SHALL name the other unarchived chat whose latest work is that change, when there is one, and open it on a tap.
#### Scenario: Two chats
- **WHEN** two open chats last worked on the same change
- **THEN** each one's card names the other
#### Scenario: Moved on
- **WHEN** the other chat has since worked on a different change
- **THEN** it is not named, and is not said to be working on this one now
