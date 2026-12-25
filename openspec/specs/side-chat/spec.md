# side-chat Specification

## Purpose

A read-only side conversation of each chat, opened with `/btw`: what it knows, how the owner learns that it has answered, what may be brought back to the main chat, and how ideas are pinned to the project's board for later.

## Requirements

### Requirement: Side chat beside the main chat
The app SHALL offer one side chat for each chat through a `/btw` pill in the message box, which opens the existing side chat or starts one. Questions and answers in it MUST NOT enter the main conversation or interrupt a running turn.
#### Scenario: Asking while Pi works
- **WHEN** the owner asks something in the side chat during a turn
- **THEN** it is answered there, the turn continues, and the main conversation has no new message
#### Scenario: Reopening
- **WHEN** the owner closes the side chat, restarts the app or the chat moves to a new daemon, and taps the pill
- **THEN** the earlier questions and answers are there
#### Scenario: Older Mac service
- **WHEN** the connected host has no side chat
- **THEN** the pill is not shown

### Requirement: Knows the conversation, changes nothing
The side chat SHALL be given the main conversation up to the moment of each question, and SHALL be able to read the project's files. It MUST NOT be able to edit files or run commands.
#### Scenario: Something new in the main chat
- **WHEN** the main chat has moved on since the last side question
- **THEN** the next answer takes the new part into account
#### Scenario: Asked to edit
- **WHEN** the owner asks the side chat to change a file
- **THEN** it has no tool that could

### Requirement: The pill lights up
The pill SHALL be lit while an answer has arrived that has not been on screen, and SHALL also be visible on the folded message box then. State MUST NOT be shown by colour alone.
#### Scenario: Answer while closed
- **WHEN** an answer finishes with the side chat closed
- **THEN** the pill is lit, and opening the side chat puts it out
#### Scenario: Answer while open
- **WHEN** an answer finishes with the side chat open
- **THEN** the pill is not lit

### Requirement: Bringing an answer back
The owner SHALL be able to send a summary of the side chat, or all of it, to the main chat, and SHALL see and be able to edit the exact text first.
#### Scenario: Pi is working
- **WHEN** the owner adds the text during a turn
- **THEN** it is queued until the current work is finished, and the app says so before it is sent
#### Scenario: Backing out
- **WHEN** the owner goes back without adding it
- **THEN** nothing is sent

### Requirement: Pinning an idea
The owner SHALL be able to pin an idea from the side chat to the project's Beads board. The issue SHALL be labelled `pinned` and deferred, so that it is not offered as ready work.
#### Scenario: Pin for later
- **WHEN** the owner taps Pin for later, or asks for it in words
- **THEN** a card shows the title and note that were saved and the board they are on, with Edit and Undo
#### Scenario: Undo
- **WHEN** the owner taps Undo
- **THEN** the issue is removed from the board
#### Scenario: No board
- **WHEN** the chat is in Scratch or its project has no board
- **THEN** nothing is written until the owner has picked one of the projects that have a board
#### Scenario: Board fails
- **WHEN** the board cannot be written
- **THEN** the card says that the idea was not saved, and no half-made issue is left

### Requirement: Finding pinned ideas
The side chat SHALL list the pinned ideas of the project's board, and SHALL let the owner start one.
#### Scenario: Starting one
- **WHEN** the owner taps Start
- **THEN** a message that names the issue is placed in the main message box and nothing is sent
