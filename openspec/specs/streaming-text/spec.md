# streaming-text Specification

## Purpose

A reply that is being written flows in at a calm, even pace in every chat, and never falls far behind the model.

## Requirements

### Requirement: A reply flows in calmly
While a reply is written, its text SHALL appear at a steady pace, letter by letter, each letter fading in.

#### Scenario: A burst arrives
- **WHEN** many words arrive at once
- **THEN** they appear one after the other at a comfortable pace, not all at once

#### Scenario: A word at the end of a line
- **WHEN** a word does not fit on the line
- **THEN** it starts on the next line and does not jump there halfway

### Requirement: It never falls far behind
The shown text SHALL speed up gradually when it falls behind, and SHALL be at most about a second behind what has arrived.

#### Scenario: Fast model
- **WHEN** a model writes faster than the calm pace for a long time
- **THEN** the pace rises gently to the model's own

#### Scenario: The reply is finished
- **WHEN** the model has finished
- **THEN** the rest of the text appears within about a second and nothing is lost

### Requirement: Only new text is animated
Finished messages, text that was there when the chat was opened, and cards SHALL appear at once.

#### Scenario: Opened halfway
- **WHEN** the owner opens a chat in the middle of a long reply
- **THEN** what has been written is there at once and only the rest flows in

#### Scenario: Animations turned off
- **WHEN** the phone has animations turned off
- **THEN** text appears as it arrives

### Requirement: The chat follows smoothly
While the chat follows a reply, a new line SHALL glide up instead of jumping, and following SHALL work as before.

#### Scenario: Scrolling away
- **WHEN** the owner scrolls up while a reply is written
- **THEN** the chat stays where he put it

### Requirement: The same in every chat
Replies SHALL flow in the same way in the main chat, the chats with the assistant and his team, and the side chat.

#### Scenario: The assistant finishes
- **WHEN** the assistant's finished message takes the place of the one being written
- **THEN** its words go on flowing in from where they were, without a jump
