## ADDED Requirements

### Requirement: Choose the service
The setup command SHALL let the owner choose Rakazo or Hermes for the personal agent, with Rakazo as the default, and SHALL keep exactly one active.

#### Scenario: Existing Rakazo setup
- **WHEN** the daemon is updated and nobody runs the setup command
- **THEN** the Rakazo agent works as before

#### Scenario: Hermes chosen
- **WHEN** the owner chooses Hermes and a profile
- **THEN** the pill and the chat show that profile's ongoing chat, and Pi Studio stores no Hermes password or key

#### Scenario: Setup fails
- **WHEN** Hermes is not running or lacks something the daemon needs
- **THEN** the command says what is missing and the service that was active stays active

#### Scenario: Older daemon after a rollback
- **WHEN** a daemon from before this change starts with the new settings present
- **THEN** it starts, and shows the Rakazo agent if one is set up

### Requirement: Say what Hermes asks about
Before connecting to Hermes, the setup command SHALL show the profile's approval mode and the connected servers whose write tools run without asking, and SHALL NOT change them.

#### Scenario: Mail can be sent without asking
- **WHEN** a connected server is not marked as untrusted
- **THEN** the command names it, says that its tools can act without an approval, and asks whether to continue

### Requirement: Conversation with Hermes
The system SHALL show the Hermes agent's messages once and in order, including those nobody asked for, and SHALL deliver each of the owner's messages exactly once.

#### Scenario: Connection lost
- **WHEN** the daemon, Hermes or the network restarts
- **THEN** the connection returns by itself, missed messages appear once, and no message of the owner runs twice

#### Scenario: Scheduled message
- **WHEN** scheduled work is delivered into the chat while it is not on screen
- **THEN** one notification appears with the agent's words, and the text that triggered him is not shown as the owner's message

#### Scenario: Interrupted work
- **WHEN** Hermes stops in the middle of a turn and starts again
- **THEN** the chat says that the work was interrupted, nothing is repeated by itself, and the owner's next message is answered

### Requirement: Approve one exact action in Hermes
The system SHALL offer only approve once and refuse for a Hermes approval, and SHALL apply the answer only to the prompt that was shown.

#### Scenario: No longer waiting
- **WHEN** the owner approves something that was answered, expired or replaced
- **THEN** nothing runs because of it and the card shows its current state

#### Scenario: Wider answer
- **WHEN** Hermes also offers to allow it for the session or always
- **THEN** the app does not show those answers and the daemon refuses them

#### Scenario: Password or secret
- **WHEN** Hermes asks for a password or secret
- **THEN** the chat says so and that it is answered in Hermes, and has no field for it

### Requirement: Switch without mixing
The system SHALL keep both setups and conversations when the service changes, and SHALL keep drafts and unsent messages with the agent they were written for.

#### Scenario: Unsent message
- **WHEN** a message for one agent is unsent and the owner switches to the other
- **THEN** it is not sent to the other, and it is still there after switching back

#### Scenario: Switch back
- **WHEN** the owner switches back to a service that was set up before
- **THEN** its conversation and settings are as he left them, without entering them again

### Requirement: Only what the service offers
The app SHALL name the active service in its texts and SHALL leave out actions and rows that the service does not have.

#### Scenario: Agent's page with Hermes
- **WHEN** the owner opens the page of a Hermes agent
- **THEN** it shows approvals, check-ins, notes, approval mode and hours, and no computer, files, open work, clear or "Open" button

#### Scenario: Hermes out of reach
- **WHEN** Hermes cannot be reached for more than a moment
- **THEN** the pill and the chat say that Hermes, not Rakazo, cannot be reached

#### Scenario: Older daemon
- **WHEN** the Mac does not say which service it uses
- **THEN** the app behaves as it does for Rakazo today

### Requirement: Cards with Hermes
The system SHALL teach the Hermes agent the same cards in a marked section of the profile's own instructions, and SHALL leave the owner's text unchanged.

#### Scenario: Ongoing chat
- **WHEN** the section is added or renewed
- **THEN** the ongoing chat uses it from its next turn and keeps its history

#### Scenario: Removed
- **WHEN** the owner removes the Hermes agent from Pi Studio
- **THEN** the section is taken out and the rest of the file is as before
