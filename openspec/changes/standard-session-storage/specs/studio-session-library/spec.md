## MODIFIED Requirements

### Requirement: The Mac owns the archive and pin record
For Mac Studio chats, the system SHALL store archived chats, archived projects, pinned chats and the auto-archive policy on the Mac, and the phone SHALL display that record. Archiving and pinning SHALL NOT move or edit chat files. Moving a chat to standard storage SHALL NOT change its archive or pin state.

#### Scenario: Reinstalled app
- **WHEN** the owner reinstalls the app and connects to the Mac
- **THEN** the same chats and projects are archived and pinned as before

#### Scenario: Several writers
- **WHEN** two processes change the record at the same time
- **THEN** both changes are kept

#### Scenario: Damaged record
- **WHEN** the record cannot be read
- **THEN** it is left in place and the problem is reported, and no change overwrites it

#### Scenario: Chat moved to standard storage
- **WHEN** an archived or pinned chat is moved to its standard folder
- **THEN** it is still archived or pinned
