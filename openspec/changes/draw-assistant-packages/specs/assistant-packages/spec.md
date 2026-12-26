## ADDED Requirements

### Requirement: The final text is shown
When a finished assistant message differs from what was streamed, the app SHALL show the final text without reopening the chat.

#### Scenario: A space in a reply
- **WHEN** a reply with a space ends
- **THEN** its card is shown and the tag is not

#### Scenario: Nothing changed
- **WHEN** the final text equals the streamed text
- **THEN** the chat does not move or redraw

### Requirement: A space saves each tap
The app SHALL open a space with its present data and SHALL save each change without a model turn. It MUST NOT show a change as saved before the Mac confirmed it.

#### Scenario: Opened from an old card
- **WHEN** the owner opens a card from last week
- **THEN** he sees today's data

#### Scenario: Connection lost
- **WHEN** the owner ticks two items without a connection
- **THEN** the sheet says that two changes wait, and they are saved once when it is back

### Requirement: The owner's own app sends
A text, email or invitation that nothing here can send SHALL open filled in in the owner's own app. The app MUST NOT claim that it was sent, and MUST NOT open an address the model wrote.

#### Scenario: A text
- **WHEN** the owner presses the button of a text
- **THEN** his messages app opens with the person and the text, and nothing is sent by itself

#### Scenario: No app for it
- **WHEN** no app can open an invitation
- **THEN** the card says so and offers to copy it

### Requirement: A watch is one card
The app SHALL draw a scheduled check as one card with what is watched, its present value, its history and the next look, and SHALL update it in place.

#### Scenario: No change
- **WHEN** a check finds the same as before
- **THEN** the card is up to date and nothing is added to the chat

### Requirement: Pictures never move the chat
A picture in a card SHALL have its size before it is loaded, and a missing one SHALL leave the card usable.

#### Scenario: Slow connection
- **WHEN** a picture arrives late
- **THEN** the chat does not move
