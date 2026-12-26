## ADDED Requirements

### Requirement: Connectors come in Pi packages
The system SHALL find agent services in installed Pi packages that declare them, and SHALL NOT load a connector into chats.

#### Scenario: Several installed
- **WHEN** the owner runs the setup command with more than one connector installed
- **THEN** it lists each service and its package, and he chooses one

#### Scenario: None installed
- **WHEN** no installed package declares an agent service
- **THEN** the command says how to install one, and Sessions looks as it does without an agent

#### Scenario: Newer contract
- **WHEN** a connector needs a contract version the daemon does not know
- **THEN** it is listed as not usable with this version and cannot be chosen

### Requirement: Setup through the connector
The setup command SHALL ask the connector's own questions, SHALL say which package will run with the owner's access, and SHALL keep the previous agent until the new one has connected.

#### Scenario: Hidden answer
- **WHEN** the connector asks for a password
- **THEN** it is not shown while typed and is not written to a file or log

#### Scenario: Setup fails or is cancelled
- **WHEN** the connection does not work or the owner stops
- **THEN** the agent that was active stays active and unchanged

### Requirement: One connector runs on its own
The daemon SHALL run exactly the active connector, from a fixed copy, in its own process.

#### Scenario: Crash
- **WHEN** the connector ends unexpectedly or stops answering
- **THEN** the other chats are not affected, it is started again, and missed messages appear once and in order

#### Scenario: Package edited
- **WHEN** the package's files change after setup
- **THEN** the running agent is not affected until the owner updates the copy

#### Scenario: Update goes wrong
- **WHEN** an updated copy does not pass its check
- **THEN** the previous copy keeps running

### Requirement: The daemon keeps the limits
The daemon SHALL send the phone only known fields, SHALL pass on only approve or refuse for one waiting action, and SHALL NOT give the phone or a log the connector's secret.

#### Scenario: Unknown field
- **WHEN** a connector sends a field that the contract does not have
- **THEN** it does not reach the phone

#### Scenario: Card no longer waiting
- **WHEN** the owner answers a card that was answered, expired or changed
- **THEN** the connector is not asked to approve it and the card shows its current state

#### Scenario: Output that breaks the contract
- **WHEN** a connector sends something unreadable or far too large
- **THEN** the daemon keeps the conversation as it was, stops the connector and tries again later

### Requirement: Each message is delivered once
The system SHALL NOT let one message of the owner run twice, and SHALL say so when delivery is uncertain.

#### Scenario: Restart while sending
- **WHEN** the connector or daemon restarts while a message is being sent
- **THEN** the message reaches the service at most once, and is marked as uncertain if nobody can tell

### Requirement: Only what the service can do
The app SHALL name the active service and SHALL leave out rows and buttons for what its connector does not offer.

#### Scenario: Connector with only a chat
- **WHEN** a connector offers none of the optional parts
- **THEN** chat, questions and approvals work, and the page shows no rows that could only say "Unavailable"

#### Scenario: Older daemon
- **WHEN** the Mac does not say which service it uses
- **THEN** the app behaves as it does for Rakazo today

### Requirement: Switch without mixing
The system SHALL keep each service's setup and conversation when another becomes active, and SHALL keep drafts and unsent messages with the agent they were written for.

#### Scenario: Unsent message
- **WHEN** a message is unsent and the owner switches to another agent
- **THEN** it is not sent to that agent, and it is still there after switching back

#### Scenario: Switch back
- **WHEN** the owner returns to a service he set up before
- **THEN** he need not enter its settings again

### Requirement: Rakazo as a connector
The Rakazo agent SHALL work through its connector as it did inside the daemon.

#### Scenario: Moving over
- **WHEN** the owner's daemon is updated with the Rakazo connector in place
- **THEN** the same agent, conversation, unread state and character appear without a new sign-in

#### Scenario: Back to the older daemon
- **WHEN** the daemon from before this change runs again
- **THEN** it shows the Rakazo agent without a new sign-in
