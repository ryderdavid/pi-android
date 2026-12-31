# chat-activity Specification

## Purpose

What the chat shows while Pi is working, so a running turn never looks like a dead app.

## Requirements

### Requirement: A running turn is always visible
While a turn runs, the chat SHALL show that Pi is working whenever no thinking, tool or reply is in progress on screen. It SHALL use the folded tool card, in the place where that card appears.

#### Scenario: Just sent
- **WHEN** the owner sends a message and the turn starts
- **THEN** the card says "Working…" below the message before any output arrives

#### Scenario: First tool
- **WHEN** the first tool starts
- **THEN** the card names the tool, at the same position and height

#### Scenario: Between tools
- **WHEN** a tool has finished and the turn is still running
- **THEN** the card stays in its running look and says "Working…" with the number of steps

#### Scenario: Reply without tools
- **WHEN** the reply starts without thinking or tools
- **THEN** the card is gone and the reply takes its place

#### Scenario: Turn ends
- **WHEN** the turn ends or is stopped
- **THEN** no "Working…" is left, and it does not flash after the reply's last paragraph

### Requirement: A long wait is counted
The card SHALL show how long the wait has lasted once it reaches 10 seconds.

#### Scenario: Slow model
- **WHEN** no output has arrived for 10 seconds
- **THEN** the card shows the elapsed time and updates it every second

### Requirement: A running command can be opened
A shell command SHALL be expandable while it runs, whether or not it has printed anything. Expanded, it SHALL show the whole command, the elapsed time and the output so far.

#### Scenario: Silent command
- **WHEN** the owner opens a running command that has printed nothing
- **THEN** the card shows the whole command, its elapsed time and "No output yet"

#### Scenario: Long command
- **WHEN** the opened command is longer than 12 lines
- **THEN** the first 12 lines show, and one tap shows the rest

### Requirement: Output survives joining mid-command
When a chat is opened or resynchronised while a tool runs, the chat SHALL show the output the tool had already produced.

#### Scenario: Opened halfway
- **WHEN** a command prints, falls silent, and the owner then opens the chat
- **THEN** the card holds the earlier output, before anything new is printed

#### Scenario: New output after joining
- **WHEN** the command prints again after the chat was opened
- **THEN** the output continues without a repeated or missing part

### Requirement: Folded activity is text on the page
Folded, the working, finished and thought lines SHALL have no background or outline, and SHALL be only as wide as their content. Opened, they SHALL show their content in a card.

#### Scenario: Working
- **WHEN** a tool runs and its steps are folded
- **THEN** the beacon, words and step dots stand on the page, and the chevron directly follows the words

#### Scenario: Finished
- **WHEN** the turn ends
- **THEN** no box appears, and the line keeps its position and height

#### Scenario: Long command
- **WHEN** the running command does not fit
- **THEN** the command is shortened, and the step number and chevron stay visible

#### Scenario: Opened
- **WHEN** the owner taps the line
- **THEN** its steps show in a card

### Requirement: Beacons pulse around one centre
The dot and the circle of a pulsing beacon SHALL share one centre at every screen density.

#### Scenario: Any density
- **WHEN** a beacon is drawn at a density where its sizes are not whole pixels
- **THEN** the dot and the circle have the same centre throughout the pulse

### Requirement: Step dots belong to the working line
The step dots of a folded running line SHALL stand 7.5 dp below the line's first row, with the count of hidden steps beside them. They SHALL NOT change the height that the line has once it is finished.

#### Scenario: Several steps
- **WHEN** a run has steps and is folded
- **THEN** the dots stand 7.5 dp below the row with the beacon and the words

#### Scenario: Run ends
- **WHEN** the chips replace the dots
- **THEN** the line keeps its height, and nothing below it moves

#### Scenario: Many steps
- **WHEN** a run has more steps than dots are shown
- **THEN** the count before the dots stands clear of the words above
