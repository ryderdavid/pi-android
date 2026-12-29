# design-board-viewer Specification

## Purpose

Defines how Pi Studio shows a design board from the Mac and returns the owner's feedback.

## Requirements

### Requirement: Board card
A `board` block SHALL draw a native card with the board's title, fidelity label and screens, and SHALL open the board full screen.

#### Scenario: Card in an answer
- **WHEN** an answer contains a `board` block for a rendered board
- **THEN** the card shows its screens without changing height as images arrive

#### Scenario: Board unavailable
- **WHEN** the Mac is disconnected or the board has no render
- **THEN** the card says so and offers Retry

### Requirement: Move around the board
The viewer SHALL show every screen of a direction at true relative size, and SHALL support pan, pinch, zoom to one screen and fit all.

#### Scenario: Zoom to a screen
- **WHEN** the owner taps a screen
- **THEN** it fills the view and its text is sharp

### Requirement: Directions and revisions
The owner SHALL be able to switch direction and revision without losing unsent feedback.

#### Scenario: Older revision
- **WHEN** the owner opens an earlier revision
- **THEN** its own images are shown and it is marked as not the latest

### Requirement: Comments on elements
The owner SHALL be able to attach a comment to an element or a whole screen, and edit or delete it before sending.

#### Scenario: Change text
- **WHEN** the owner selects an element with text and chooses Change text
- **THEN** the current text can be edited, and the old and new text are added to the feedback

#### Scenario: Comment on a button
- **WHEN** the owner taps a button in comment mode
- **THEN** the button is outlined and the comment is tied to its id

### Requirement: Live screen
The owner SHALL be able to open one screen as a working page and change its exposed values. The page SHALL have no network access.

#### Scenario: Adjust spacing
- **WHEN** the owner moves a slider on a live screen
- **THEN** the page changes at once and the new value is added to the feedback

### Requirement: Send feedback
Feedback SHALL be sent only when the owner taps Send, as one message naming the board, revision, screen and element of each item.

#### Scenario: Send
- **WHEN** the owner sends three comments and one adjusted value
- **THEN** Pi receives one message with all four and the pending list empties

#### Scenario: Offline
- **WHEN** no session can take a message
- **THEN** Send is disabled and the feedback is kept

### Requirement: Folding keeps the place
Folding or unfolding SHALL keep the board, position, mode and unsent feedback.

#### Scenario: Unfold while commenting
- **WHEN** the owner unfolds with a comment half written
- **THEN** the text and the selected element remain

### Requirement: Directions out of sight are announced
When not all directions fit, the viewer SHALL mark each side on which there are more, and SHALL show the current direction when the board opens.

#### Scenario: More to the right
- **WHEN** the last visible name ends exactly at the edge and another direction follows
- **THEN** an arrow on that side shows that there is more, and tapping it brings it into sight

#### Scenario: The current direction is the last
- **WHEN** a board opens with a direction that would lie beyond the edge
- **THEN** the pill is scrolled so that its whole name is visible and marked as selected

#### Scenario: Everything fits
- **WHEN** all directions fit
- **THEN** there is no arrow and no fade

### Requirement: Controls of the shared glass
The controls that float over the board SHALL use the app's shared glass and SHALL NOT define a surface of their own.

#### Scenario: A screen moves underneath
- **WHEN** a screen of the board is moved under a control
- **THEN** it shows through softly and the words on the control stay readable
