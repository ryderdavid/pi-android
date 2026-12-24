## MODIFIED Requirements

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
