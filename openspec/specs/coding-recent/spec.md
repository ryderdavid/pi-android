# coding-recent Specification

## Purpose

Let people return to a recent coding session from any tab without opening the full session list.

## Requirements

### Requirement: Coding tab shortcut
Holding Coding SHALL expose up to five distinct active Coding sessions, newest activity first, with project, time and current chat indication.
#### Scenario: From another tab
- **WHEN** Coding is held
- **THEN** the current tab stays until a session is selected, which opens it in its project
#### Scenario: No sessions
- **WHEN** the list has no active sessions
- **THEN** the menu says so and may be dismissed without navigation
#### Scenario: Normal tap
- **WHEN** Coding is tapped briefly
- **THEN** normal tab routing remains unchanged
