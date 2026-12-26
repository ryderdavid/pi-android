# agent-cards Specification

## Purpose

TBD - created by archiving change agent-everyday-cards. Update Purpose after archive.

## Requirements

### Requirement: Places on a map
The system SHALL show places from the agent as a numbered list with a map, and SHALL open a larger map on a tap.

#### Scenario: In the chat
- **WHEN** a Places card arrives
- **THEN** the pins have the numbers of the list, overlapping pins share a marker, and the map source is credited

#### Scenario: Opened
- **WHEN** the owner taps the map
- **THEN** a live map opens, choosing a pin shows that place, and a route opens in Google Maps

#### Scenario: No connection
- **WHEN** the map cannot be loaded
- **THEN** the list stays usable and the card offers to try again

#### Scenario: Unknown position
- **WHEN** a place has no coordinates
- **THEN** it is listed without a pin

### Requirement: Following something until it is done
The system SHALL provide cards for what others owe the owner, watches, deadlines and proof, and SHALL show what is unknown as plainly as what is known.

#### Scenario: Deadline
- **WHEN** a Deadline card is shown on a later day
- **THEN** the days left are counted from the phone's date, and letting it pass is as easy to choose as acting

#### Scenario: Several answers
- **WHEN** the owner answers one row of a Waiting card
- **THEN** that row shows the answer, also after a restart, and the others can still be answered

### Requirement: Days
The system SHALL provide cards for a day out, a trip and a family week.

#### Scenario: Early closing
- **WHEN** a stop closes before the planned visit ends
- **THEN** the card says so

#### Scenario: During a trip
- **WHEN** the trip is under way
- **THEN** the card opens on today

### Requirement: Money
The system SHALL add up a purchase on the phone and SHALL NOT let a card buy, send or accept anything.

#### Scenario: Optional extra
- **WHEN** the owner turns on an extra
- **THEN** the total changes at once and the agent receives the choice

### Requirement: Taught only to the agent
The system SHALL teach these cards to the agent and leave the instructions of coding chats unchanged.

#### Scenario: Little room
- **WHEN** the owner's own instructions leave little room
- **THEN** the general cards are left out first and the owner's text is never shortened

### Requirement: The agent asks yes or no with a card
The agent SHALL be taught to end a final reply that asks a yes or no question with a choice block of Yes and No, and SHALL be told that the answer is not permission for anything Rakazo must approve.

#### Scenario: A question
- **WHEN** the agent needs a yes or no answer to continue
- **THEN** its reply ends with the card, and the tap arrives as the owner's message

#### Scenario: Something to approve
- **WHEN** the next step sends, spends, books, changes or deletes something
- **THEN** the agent calls the tool and Rakazo asks the owner, without a card in its place
