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

### Requirement: Agent beside the search field
The system SHALL show a configured agent as a round button left of the Sessions search field that opens his chat, and SHALL show what he says in a bubble above it only when he needs the owner, failed, has an unread message or cannot be reached. Sessions SHALL have neither when no agent is configured.

#### Scenario: Nothing new
- **WHEN** his latest message has been read
- **THEN** only the button is shown

#### Scenario: Needs the owner
- **WHEN** he asks something or fails
- **THEN** the button is ringed and the bubble shows the status and up to two lines of what he said

#### Scenario: Out of reach
- **WHEN** the Mac or Rakazo cannot be reached for more than a moment
- **THEN** he loses his colour and the bubble says what is wrong

#### Scenario: Searching
- **WHEN** the owner searches or the keyboard is open
- **THEN** the bubble gives its space to the results and the button stays
