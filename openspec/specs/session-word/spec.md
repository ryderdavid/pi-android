# session-word Specification

## Purpose

TBD - created by archiving change word-before-name. Update Purpose after archive.

## Requirements

### Requirement: The word of a name stands out
Lists of sessions and the header of a chat SHALL draw a word in capitals at the start of a name bold and the rest of it in normal weight. Other names SHALL look as before.

#### Scenario: Name with a word
- **WHEN** a session is called "KANBAN Month view fixes"
- **THEN** KANBAN is bold and the rest is not

#### Scenario: Name without one
- **WHEN** a session is called "Fix the login bug"
- **THEN** it looks as before
