## ADDED Requirements

### Requirement: The Mac owns the archive and pin record
For Mac Studio chats, the system SHALL store archived chats, archived projects, pinned chats and the auto-archive policy on the Mac, and the phone SHALL display that record. Chat files SHALL NOT be moved or edited.

#### Scenario: Reinstalled app
- **WHEN** the owner reinstalls the app and connects to the Mac
- **THEN** the same chats and projects are archived and pinned as before

#### Scenario: Several writers
- **WHEN** two processes change the record at the same time
- **THEN** both changes are kept

#### Scenario: Damaged record
- **WHEN** the record cannot be read
- **THEN** it is left in place and the problem is reported, and no change overwrites it

### Requirement: Offline archive and pin changes
The phone SHALL show the last known record while the Mac is unreachable and SHALL apply changes made offline once it reconnects.

#### Scenario: Archive while offline
- **WHEN** the owner archives a chat with no connection and later reconnects
- **THEN** the chat is hidden at once and the Mac records it after reconnecting, exactly once

### Requirement: Existing phone records move to the Mac
The phone SHALL copy its existing archives, pins and policy to the Mac once, and SHALL keep its own copy until the Mac confirms.

#### Scenario: Connection lost during the copy
- **WHEN** the connection drops before the Mac confirms
- **THEN** the copy is retried later and no entry is lost or duplicated

### Requirement: Archive the open chat by asking
The agent SHALL be able to archive only its own current chat, and only after the owner approves a card.

#### Scenario: Approved
- **WHEN** the owner approves and the reply ends
- **THEN** the phone leaves the chat, shows Undo for five seconds, and the chat is then archived

#### Scenario: Declined or no app attached
- **WHEN** the owner declines, or no app is attached to ask
- **THEN** nothing is archived

#### Scenario: Phone disconnects during the countdown
- **WHEN** the phone loses its connection after the reply ends
- **THEN** the chat is still archived

### Requirement: Archive the open chat from its menu
The chat menu SHALL offer Archive for a saved chat that is not replying, with the same leave and Undo.

#### Scenario: Undo
- **WHEN** the owner taps Undo within five seconds
- **THEN** the chat is not archived and stays in the Sessions drawer

#### Scenario: Leaving fails
- **WHEN** a new chat cannot be opened
- **THEN** the owner stays in the chat, is told why, and the chat is not archived

### Requirement: Archiving a chat wins over its pin
A chat the owner archives SHALL leave the drawer even when it is pinned. Pins SHALL still keep a chat visible when its project is archived or it is old enough to auto-archive.

#### Scenario: Archive a pinned chat
- **WHEN** the owner archives a pinned chat
- **THEN** it leaves the Pinned section and appears under Archived

#### Scenario: Pin an archived chat
- **WHEN** the owner pins an archived chat
- **THEN** it is no longer archived and appears in the Pinned section
