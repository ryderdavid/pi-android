## Purpose

Add the owner's Rakazo assistant to Pi Studio as one ongoing chat at the top of Sessions, with its own minimal screen, live replies, unprompted messages, approvals and an animated character whose page opens when tapped. The Mac daemon holds the Rakazo sign-in and relays everything to the phone.

## ADDED Requirements

### Requirement: Agent in Sessions
The system SHALL show a configured agent above all other entries in Sessions and leave Sessions unchanged when none is configured or the daemon is older

#### Scenario: Agent in Sessions
- **WHEN** the phone is paired with a Mac that has an agent configured
- **THEN** its name, character and latest message appear at the top and open the agent chat

### Requirement: One ongoing conversation
The system SHALL show the agent's Rakazo conversation with older messages loaded on demand

#### Scenario: One ongoing conversation
- **WHEN** the owner opens the agent chat and scrolls up
- **THEN** earlier messages load in order without moving the visible text

### Requirement: Send and follow a reply
The system SHALL deliver each message exactly once, show the reply as it arrives and mark a message as not sent while the Mac is unreachable

#### Scenario: Send and follow a reply
- **WHEN** the owner sends a message and the connection drops and returns
- **THEN** the message appears once in Rakazo and the complete reply is shown

### Requirement: Stop work
The system SHALL let the owner stop the agent's current work

#### Scenario: Stop work
- **WHEN** the owner taps Stop while the agent is working
- **THEN** Rakazo stops the run and the chat shows that it stopped, also after the daemon restarts

### Requirement: Answer a question
The system SHALL show the agent's choices as buttons and send the chosen answer

#### Scenario: Answer a question
- **WHEN** the owner taps a choice
- **THEN** Rakazo records that answer and the buttons can no longer be tapped

### Requirement: Approve one exact action
The system SHALL show what an action will do and apply the owner's approval or refusal only to that action, and SHALL NOT offer or accept an answer that also covers later actions

#### Scenario: Approve one exact action
- **WHEN** the owner approves an action that has expired, changed or been answered elsewhere
- **THEN** nothing runs and the card shows its current state

### Requirement: Unsupported content
The system SHALL show a readable label and a link to Rakazo for content the app cannot draw, including requests for passwords, codes and other secrets

#### Scenario: Unsupported content
- **WHEN** a message contains an unsupported block
- **THEN** the rest of the message is shown and the block opens in Rakazo

### Requirement: Minimal agent screen
The system SHALL show the character, name plate, conversation and message box without the model picker, context meter or tool controls

#### Scenario: Minimal agent screen
- **WHEN** the owner opens the agent chat
- **THEN** only the agent controls from the approved board are visible

### Requirement: Character shows status
The system SHALL match the character's pose and name plate to the agent's state and use one still pose per state when Android animations are off

#### Scenario: Character shows status
- **WHEN** the agent messages first, works, needs approval, finishes a long task, fails or becomes unreachable
- **THEN** the matching pose is shown and the plate states work or connection problems in words

### Requirement: Private artwork
The system SHALL load the character artwork from the Mac and use a neutral icon until it is available

#### Scenario: Private artwork
- **WHEN** the artwork is missing or not downloaded
- **THEN** the chat works with the neutral icon and the published app contains no character artwork
