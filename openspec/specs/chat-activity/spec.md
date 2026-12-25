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
