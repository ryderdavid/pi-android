# chat-cards Specification

## Purpose

Lets Pi find another of the owner's chats and show it as a card that opens it, with a way back to the place he came from.

## Requirements

### Requirement: Pi can find a chat by words
The system SHALL offer Pi a read-only tool that finds the owner's coding chats by words in their names and in what the owner and Pi wrote there.

#### Scenario: He describes a chat
- **WHEN** Pi looks for words that stand in a chat
- **THEN** the tool returns that chat with its id, name, project, time and the passage that fits, the best match first
- **AND** it returns the text of the card that opens it

#### Scenario: The chat that asks
- **WHEN** the words stand only in the chat that Pi is in
- **THEN** that chat is not among the results

#### Scenario: Nothing fits
- **WHEN** no chat holds any of the words
- **THEN** the tool says so and returns no card

#### Scenario: Private conversations
- **WHEN** the words stand in the assistant's own chat or in a conversation of one of his specialists
- **THEN** it is neither returned nor drawn on a card

### Requirement: A card shows chats as Sessions does
The system SHALL draw the chats of a card as the rows they have in Sessions, with what the Mac says of them now.

#### Scenario: One chat
- **WHEN** a message holds a card with one chat
- **THEN** it shows the chat's name, age, project, state and last line, and an arrow

#### Scenario: Its state changes
- **WHEN** the chat begins to work, asks the owner something or has a new reply while the card is on screen
- **THEN** the card shows that without a tap

#### Scenario: Several chats
- **WHEN** a card names several chats
- **THEN** they are rows of one group, and each opens its own chat

#### Scenario: The chat is gone
- **WHEN** a chat of the card no longer exists
- **THEN** its row says that it isn't there any more and opens nothing

#### Scenario: The chat is archived
- **WHEN** a chat of the card is archived
- **THEN** the row says so, and it can be opened

#### Scenario: No connection
- **WHEN** the Mac cannot be reached
- **THEN** the card keeps what it showed last

### Requirement: A card opens its chat and Back returns
The system SHALL open the chat that is tapped, and Back SHALL lead to the place of the card.

#### Scenario: From a coding chat
- **WHEN** the owner opens a chat from a card and goes Back
- **THEN** the chat with the card shows again, at the place where he left it

#### Scenario: From the assistant's chat
- **WHEN** the card is in the assistant's chat
- **THEN** the chat opens in Coding, and Back leads to the assistant's chat where it stood

#### Scenario: From chat to chat
- **WHEN** he opens a second chat from a card in the first one that was opened
- **THEN** Back leads through them in reverse order

#### Scenario: He went elsewhere
- **WHEN** he has opened another chat from Sessions meanwhile
- **THEN** Back no longer leads to the chat with the card
