# session-opening Specification

## Purpose

Moving between conversations feels immediate, whatever their length.

## Requirements

### Requirement: The tapped conversation is shown at once
Tapping a session SHALL show its chat with its title without waiting for the computer. The previous conversation's messages MUST NOT remain on screen.

#### Scenario: Seen recently
- **WHEN** the owner taps a conversation that was on screen recently
- **THEN** its last known messages are shown at once and are replaced by the current ones when they arrive

#### Scenario: Not seen yet
- **WHEN** the phone has no messages for it
- **THEN** a loading mark is shown, not the new-chat greeting

#### Scenario: It cannot be opened
- **WHEN** opening fails
- **THEN** an error is shown, the previous conversation returns and unsent text is back in the composer

### Requirement: Opening cost does not grow with the conversation
Attaching to a session SHALL NOT transfer its messages with its state, and the first page of messages SHALL be bounded. Older messages SHALL follow without moving the reading position.

#### Scenario: A long conversation
- **WHEN** the owner opens a conversation with hundreds of entries
- **THEN** the newest messages are shown first and earlier ones are added above them

### Requirement: The last tap wins
The app SHALL end on the conversation asked for last.

#### Scenario: Two taps in a row
- **WHEN** the owner taps a second conversation, or starts a new chat, while the first is opening
- **THEN** the second one ends up on screen and input is never delivered to the first

### Requirement: The session list stays available
Moving between sessions on the same computer SHALL NOT empty the session list.

#### Scenario: Drawer reopened right after a switch
- **WHEN** the owner opens the drawer while a conversation is still opening
- **THEN** the sessions are listed and can be tapped

### Requirement: The list of projects recovers
The app SHALL keep the last list of projects of the computer and ask again after a failure while Sessions is open.

#### Scenario: The first request fails
- **WHEN** the request fails when Sessions opens and the computer answers later
- **THEN** sessions of other projects open without leaving the page

#### Scenario: Opened again without a connection
- **WHEN** the list was read before and the next request fails
- **THEN** the known list is used
