## ADDED Requirements

### Requirement: Connect to Hermes
The connector SHALL show a Hermes profile's ongoing chat without storing a password or key.

#### Scenario: Chosen in setup
- **WHEN** the owner chooses Hermes and a profile
- **THEN** the pill and the chat show that profile's ongoing chat

#### Scenario: Hermes not ready
- **WHEN** Hermes is not running or lacks something the connector needs
- **THEN** setup says what is missing and the agent that was active stays active

### Requirement: Say what Hermes asks about
Before connecting, setup SHALL show the profile's approval mode and the connected servers whose write tools run without asking, and SHALL NOT change them.

#### Scenario: Mail can be sent without asking
- **WHEN** a connected server is not marked as untrusted
- **THEN** setup names it, says that its tools can act without an approval, and asks whether to continue

#### Scenario: Hermes would not ask
- **WHEN** the agent wants to send, spend or delete with a tool that Hermes runs without an approval
- **THEN** his instructions tell him to ask the owner in words first and to wait for the answer

### Requirement: Conversation with Hermes
The connector SHALL deliver the agent's messages once and in order, including those nobody asked for.

#### Scenario: Connection lost
- **WHEN** Hermes restarts or the connection drops
- **THEN** the connection returns by itself, missed messages appear once, and no message of the owner runs twice

#### Scenario: Scheduled message
- **WHEN** scheduled work is delivered into the chat while it is not on screen
- **THEN** one notification appears with the agent's words, and the text that triggered him is not shown as the owner's message

#### Scenario: Interrupted work
- **WHEN** Hermes stops in the middle of a turn and starts again
- **THEN** the chat says that the work was interrupted, nothing is repeated by itself, and the owner's next message is answered

### Requirement: Approve one exact action in Hermes
The connector SHALL answer only the prompt that was shown, and only with once or deny.

#### Scenario: Wider answer
- **WHEN** Hermes also offers to allow it for the session or always
- **THEN** the app does not show those answers and the connector does not send them, because Hermes does not say whether the action is a payment

#### Scenario: Password or secret
- **WHEN** Hermes asks for a password or secret
- **THEN** the chat says so and that it is answered in Hermes, and has no field for it

### Requirement: Cards with Hermes
The connector SHALL keep the card instructions in a marked section of the profile's own instructions and SHALL leave the owner's text unchanged.

#### Scenario: Ongoing chat
- **WHEN** the section is added or renewed
- **THEN** the ongoing chat uses it from its next turn and keeps its history

#### Scenario: Removed
- **WHEN** the owner removes the Hermes agent from Pi Studio
- **THEN** the section is taken out and the rest of the file is as before
