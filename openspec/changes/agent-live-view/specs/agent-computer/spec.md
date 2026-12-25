## ADDED Requirements

### Requirement: Watch his screen
Pi Studio SHALL show the agent's live screen in the app without a separate sign-in.

#### Scenario: Computer awake
- **WHEN** the owner opens "His computer"
- **THEN** the live screen appears and follows what the agent does, and touching it changes nothing

#### Scenario: Computer asleep
- **WHEN** the computer sleeps
- **THEN** it is woken and the owner sees that it is starting

#### Scenario: Connection lost
- **WHEN** the screen drops
- **THEN** it reconnects by itself, or says that it could not and offers to try again

#### Scenario: Older daemon
- **WHEN** the Mac runs a daemon that cannot show the screen
- **THEN** "His computer" opens Rakazo as before

### Requirement: Take control
The owner SHALL be able to control the screen and to hand it back.

#### Scenario: Taken
- **WHEN** the owner takes control
- **THEN** he can tap and type on the screen, and the agent's own actions there are held

#### Scenario: Buttons out of the way
- **WHEN** the owner has control on an upright phone and no keyboard is open
- **THEN** no button covers the picture

#### Scenario: Handed back
- **WHEN** the owner hands back or closes the screen
- **THEN** the agent has control again and touching the screen changes nothing

#### Scenario: Fetching a code
- **WHEN** the owner leaves the app for a few minutes while he has control
- **THEN** he still has it when he returns

#### Scenario: Phone gone
- **WHEN** the phone is not heard for longer than Rakazo's lease
- **THEN** control ends without the owner doing anything

#### Scenario: Refused
- **WHEN** control cannot be taken or has ended elsewhere
- **THEN** the screen says so and goes on showing the picture

### Requirement: Help when he asks
A request for help on his screen SHALL be shown in the chat with its reason and SHALL be answerable from the screen.

#### Scenario: Asked
- **WHEN** the agent asks the owner to take over
- **THEN** the chat shows why, with a button that opens the screen, and the request counts as needing the owner

#### Scenario: Done or skipped
- **WHEN** the owner chooses "I'm done" or "Skip"
- **THEN** control returns to the agent, he goes on knowing which it was, and the chat is shown

#### Scenario: Closed without an answer
- **WHEN** the owner closes the screen instead
- **THEN** the request stays open

#### Scenario: Already over
- **WHEN** the request ended meanwhile
- **THEN** the owner is told, and nothing else happens

### Requirement: The screen is kept apart
The screen's page SHALL have no access to the owner's sessions, files or network, and its pass SHALL NOT be written to a log.

#### Scenario: A page that misbehaves
- **WHEN** the page asks for another address, opens a window or stores something
- **THEN** it is refused
