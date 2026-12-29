## ADDED Requirements

### Requirement: The list goes by what is happening
Unless the owner chose By project, the list SHALL show in this order the chats that need him, pinned ones, those at work, and the others by their last change. Each row SHALL name its project and say what is going on where that is known. Chats untouched for a week SHALL be behind one line at the end.

#### Scenario: One project
- **WHEN** the owner taps a project above the list
- **THEN** only its chats are shown, older ones too, and a new chat starts there

### Requirement: A new chat starts from the list
The list SHALL have an entry field at the bottom that names the project a new chat starts in and lets the owner choose another. Sending SHALL open one new chat with that message. Beside an open chat a round button SHALL stand in its place.

#### Scenario: Say it
- **WHEN** the owner writes into the field and sends
- **THEN** a new chat in that project is open with his message, and no other chat got it
