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
