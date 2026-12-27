## MODIFIED Requirements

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
- **THEN** the app says so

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
- **WHEN** the phone is not heard for longer than control lasts without a sign from it
- **THEN** control ends without the owner doing anything

#### Scenario: Refused
- **WHEN** control cannot be taken or has ended elsewhere
- **THEN** the screen says so and goes on showing the picture
