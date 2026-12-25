# agent-chat Specification

## Purpose

TBD - created by archiving change share-composer-parts. Update Purpose after archive.

## Requirements

### Requirement: Steps in the owner's words
The system SHALL show what the agent wrote about a step and SHALL NOT show the names of internal tools in the conversation.

#### Scenario: Tools without a note
- **WHEN** the agent used tools and wrote nothing about them
- **THEN** only his answer is shown

### Requirement: Rich replies
The system SHALL keep the agent taught to answer with native cards, without a setting, and SHALL draw them in his chat as the main chat does.

#### Scenario: Instructions without the cards
- **WHEN** the daemon connects and the agent's instructions lack the current section
- **THEN** the section is added once and the owner's own text is unchanged

#### Scenario: Edited at the same time
- **WHEN** the instructions change while the section is being written
- **THEN** nothing is overwritten and it is tried again later

#### Scenario: A reply with a card
- **WHEN** a reply contains a block or a surface
- **THEN** the card is drawn at full width between his words, and previews and notifications contain no source

### Requirement: Answering a card
The system SHALL send the owner's answer to a card to the agent exactly once and show it as a receipt.

#### Scenario: Tapped
- **WHEN** the owner answers a surface
- **THEN** the agent receives the action, the surface shows that it is answered, and a receipt with readable words is in the conversation, also after the app restarts

### Requirement: Permission stays with Rakazo
The system SHALL NOT teach the agent a card that looks like permission for an action.

#### Scenario: An action that needs permission
- **WHEN** the agent wants to send, spend, change or delete something
- **THEN** he is told to use Rakazo's approval, and no card replaces it

### Requirement: Small header in line
While the keyboard is open, the agent's chat SHALL show him and his name in one pill that is level with the Sessions button, with his feet on the pill's lower edge and his head above its upper edge.

#### Scenario: Writing to him
- **WHEN** the owner opens the keyboard in the agent's chat
- **THEN** the pill and the Sessions button have the same centre line, and he stands in the pill

### Requirement: Agent alone on the Sessions dock
The system SHALL show a configured agent as the only content of a dock at the bottom of the Sessions list, with his head above its edge, and SHALL open his chat from anywhere on it. There SHALL be no dock when no agent is configured.

#### Scenario: Nothing new
- **WHEN** the owner opens Sessions
- **THEN** the dock shows his name, up to two lines of his latest message and its time

#### Scenario: Working
- **WHEN** he is working
- **THEN** the dock says what he is doing

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the dock shows the status and what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the dock says what is wrong

#### Scenario: Searching
- **WHEN** the owner searches
- **THEN** the dock gives its space to the results

### Requirement: Conversation behind the message box
The agent's conversation SHALL pass behind the message box at full strength up to its edge, and its newest message SHALL rest above the box, with the keyboard open or closed and however tall the box is.

#### Scenario: Scrolling
- **WHEN** the owner scrolls up in the conversation
- **THEN** text is visible right up to the box's rounded corners

#### Scenario: Newest message
- **WHEN** the conversation is at its end and the box grows or the keyboard opens
- **THEN** the whole newest message stays visible above the box
