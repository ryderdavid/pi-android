# chat-attention Specification

## Purpose

Defines which chats need the owner, how the app shows them, and when the phone notifies.

## Requirements

### Requirement: The Mac knows which chats need the owner
The daemon SHALL record for each chat it runs whether it asked something, failed, or has an unread reply, and SHALL send changes to connected clients.

#### Scenario: Stopped on a question
- **WHEN** a turn stops to ask the owner something
- **THEN** the chat needs the owner until the question is answered or withdrawn

#### Scenario: Asked while the owner was elsewhere
- **WHEN** a chat asks something while the phone shows another chat or is not connected, and the owner later opens it
- **THEN** the question is shown and can be answered

#### Scenario: Leaving without answering
- **WHEN** the owner leaves a chat with an open question
- **THEN** the question is not answered for them and the chat still needs them

#### Scenario: Ends with a question
- **WHEN** a turn ends with a question or a card that takes an answer
- **THEN** the chat needs the owner

#### Scenario: Work continues by itself
- **WHEN** another turn starts right after one ends
- **THEN** nothing is recorded for the first

#### Scenario: Stopped by the owner
- **WHEN** the owner stops a turn
- **THEN** nothing is recorded

#### Scenario: Opened or answered
- **WHEN** the owner opens the chat, or a new turn starts in it
- **THEN** its unread reply, failure or ended question is cleared on every device

### Requirement: Chats that need attention stand out
The Sessions drawer SHALL list chats that need the owner, failed or have a new reply in a section on top, most urgent first, and SHALL mark their rows in every list. A pinned chat SHALL instead show its status and text in the Pinned card. The chat's Sessions button SHALL show their number.

#### Scenario: Folded project
- **WHEN** a chat in a folded project asks something
- **THEN** it is visible at the top of the drawer without unfolding the project

#### Scenario: Pinned chat
- **WHEN** a pinned chat asks something
- **THEN** its row in the Pinned card shows the status and the question, and the header shows the status while the card is folded

#### Scenario: Nothing waiting
- **WHEN** no chat needs attention
- **THEN** the section and the number are absent

### Requirement: Notifications
The phone SHALL notify when a chat that is not on screen needs the owner or fails, and when one finishes while the app is in the background.

#### Scenario: Open from a notification
- **WHEN** the owner taps the notification
- **THEN** that chat opens in its own project and the notification is gone

#### Scenario: On screen
- **WHEN** the chat is on screen
- **THEN** no notification is raised and its reply counts as read

#### Scenario: Lock screen
- **WHEN** the phone hides sensitive content on the lock screen
- **THEN** the notification shows no chat text

#### Scenario: Older daemon
- **WHEN** the Mac runs a daemon without this record
- **THEN** the app works as before, without the section or notifications

### Requirement: A chat can wait for something the owner has to do
A Pi package SHALL be able to keep its chat among those that need the owner until it releases it, with a short text and a number of open items. Opening the chat, marking all as read or starting a new turn MUST NOT clear it.

#### Scenario: Opened but not done
- **WHEN** the owner opens a chat with a sign-off of four items and leaves without answering
- **THEN** the chat still needs the owner, and its row says that four are left to check

#### Scenario: Another question in between
- **WHEN** the owner asks something else in that chat and gets a reply
- **THEN** the chat still needs the owner for the sign-off

#### Scenario: Settled
- **WHEN** the last item is settled or the sign-off is dropped
- **THEN** the chat no longer needs the owner, on every device

#### Scenario: Archived
- **WHEN** the owner archives the chat
- **THEN** it no longer needs the owner

#### Scenario: Fewer items left
- **WHEN** the number of open items changes
- **THEN** the row shows the new number, and the phone does not notify again

#### Scenario: Daemon rollout
- **WHEN** the chat moves to a new daemon, or an older daemon still writes the record
- **THEN** no chat's reminder is lost

### Requirement: The attention section folds into its header
The owner SHALL be able to fold the drawer's attention section by its header, as with Pinned. While folded only the header SHALL remain, with the number of chats and the title and status of the most recent one.

#### Scenario: Folded
- **WHEN** seven chats need attention and the owner folds the section
- **THEN** one header row remains, with the number seven and the most recent chat's title and status

#### Scenario: Something new while folded
- **WHEN** another chat needs attention while the section is folded
- **THEN** the header names that chat, and the section stays folded

#### Scenario: Unfold
- **WHEN** the owner taps the folded header
- **THEN** the full rows are shown again

### Requirement: Sessions of the assistant notify as themselves
A session that the assistant opened SHALL notify only when it waits for the owner or has stopped for good, and SHALL stand once in the list by activity, apart from Pinned.

#### Scenario: Waits
- **WHEN** it asks for approval while it is not on screen
- **THEN** one notification names it, and a tap opens it in Coding

#### Scenario: Finished
- **WHEN** it finishes with nothing open
- **THEN** nothing notifies, and Coding shows it as done
