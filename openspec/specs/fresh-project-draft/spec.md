# fresh-project-draft Specification

## Purpose

Start an independent conversation immediately with an optional, changeable project.

## Requirements

### Requirement: New chat has an independent destination
The app SHALL show a blank focused conversation immediately in the current project and SHALL NOT deliver a queued prompt to an existing conversation.
#### Scenario: Open while an engine is attaching or working
- **WHEN** the owner starts a new chat and sends before it is ready
- **THEN** only a new conversation receives that prompt once, or the unsent input is returned on failure

### Requirement: Project selection belongs to the draft
The welcome row SHALL clear to no project independently from choosing a project, preserving draft input.
#### Scenario: Clear the inherited project
- **WHEN** the owner taps the row's clear action
- **THEN** a fresh Scratch chat opens with the same draft and no picker
#### Scenario: Change or add a folder
- **WHEN** the owner taps the folder
- **THEN** the sheet lists known projects with the current selection checked, followed by Add folder to choose another available Mac folder
- **AND** picking starts empty in that folder without resuming its last chat, while dismissal preserves the original choice

### Requirement: Notes do not end the empty chat
The project row SHALL stay in a new chat until the conversation starts. A note from Pi or an extension SHALL NOT count as conversation, and SHALL stay visible beside the project row.

#### Scenario: An extension reports something when the session opens
- **WHEN** a new chat's session is ready and an extension writes a note into it
- **THEN** the note is shown and the project row is still there to be tapped

#### Scenario: Keyboard open
- **WHEN** the keyboard leaves too little room for the greeting
- **THEN** the project row is whole, and the notes scroll in the space above it

#### Scenario: First message
- **WHEN** the owner sends the first message
- **THEN** the project row is gone and the notes stand above the message
