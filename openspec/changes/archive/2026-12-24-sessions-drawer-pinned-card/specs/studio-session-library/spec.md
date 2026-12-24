## ADDED Requirements

### Requirement: Pinned card
The Sessions drawer SHALL show pinned chats in one foldable, full-width rounded card with its header inside, without a guide rail, an indent or a folder tile. The card SHALL be absent when no listed chat is pinned and while searching.

#### Scenario: Fold
- **WHEN** the owner taps the Pinned header
- **THEN** the chats fold away and the header remains as a rounded card with their number

### Requirement: Separators match the highlight
In every session list card, the separators and the active row's highlight SHALL both span the full width of the card.

#### Scenario: Active row between others
- **WHEN** the open chat is in the middle of a card
- **THEN** its highlight and the separators above and below it end at the same edges

### Requirement: A pinned chat is listed once
While a chat is shown in the Pinned card, the drawer SHALL NOT list it in Recent, under its project or under Needs attention.

#### Scenario: Pin and unpin
- **WHEN** the owner pins a chat, and later unpins it
- **THEN** it moves from the list to the Pinned card, and then back to its place in the list

#### Scenario: First pin
- **WHEN** the owner pins the first chat while the list is at its top
- **THEN** the new card is in view

#### Scenario: Every chat of a project is pinned
- **WHEN** all chats of a project that is neither current nor Scratch are pinned
- **THEN** its folder is not shown until one is unpinned

#### Scenario: Pinned folded
- **WHEN** the Pinned card is folded
- **THEN** its chats do not reappear in the lists below

#### Scenario: Search
- **WHEN** the owner searches
- **THEN** pinned chats that match are in the results
