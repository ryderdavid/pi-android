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

### Requirement: A scheduled look takes one line
The app SHALL draw the start of a scheduled look as one line that unfolds to its instruction.

#### Scenario: Unfolded
- **WHEN** the owner taps the line
- **THEN** he sees what was asked
