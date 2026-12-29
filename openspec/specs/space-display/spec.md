# space-display Specification

## Purpose

Where a space, a small app that the assistant made, is used: live in its card in the chat, and the same running page on a full screen.

## Requirements

### Requirement: A space is used in the chat
A space shown in a chat SHALL run in its card, without opening anything. The card MUST have a limited height, and a drag or fling that the page cannot use MUST move the chat.

#### Scenario: Ticking and adding
- **WHEN** the owner ticks an item or adds one in the card
- **THEN** the page shows it at once and it is saved on the Mac

#### Scenario: Scrolling past a long page
- **WHEN** the owner drags on a page that has reached its end
- **THEN** the chat moves on in the same gesture

#### Scenario: Typing
- **WHEN** a text field in the card has the keyboard
- **THEN** the field is visible above the keyboard

### Requirement: A space has a screen of its own
The card SHALL offer to open the space on a full screen. No sheet SHALL be used for a space. Back MUST return to the same place in the chat.

#### Scenario: There and back
- **WHEN** the owner types half a word in the card, expands it, and goes back
- **THEN** the half word is there in both, and the chat has not moved

#### Scenario: The chat goes on underneath
- **WHEN** an answer arrives while the full screen is open
- **THEN** the full screen stays open

### Requirement: All views of a space agree
Every view of a space SHALL show the same data. A change that waits for the connection MUST survive a restart of the app and MUST count once.

#### Scenario: Changed in one, seen in the other
- **WHEN** an item is ticked on the full screen
- **THEN** it is ticked in the card after going back

#### Scenario: Restarted while offline
- **WHEN** an item is ticked without a connection and the app is restarted
- **THEN** the change is saved once the space is shown with a connection

#### Scenario: Changed by the agent
- **WHEN** the agent changes the space and shows it again
- **THEN** every card of it shows the new data

### Requirement: Only visible spaces run
A page SHALL run only while its card is on screen, and at most once for each space. The same space MAY be shown several times.

#### Scenario: The same space twice
- **WHEN** two cards of one space are visible
- **THEN** one has the page, and the other keeps its size and offers to take it
