## ADDED Requirements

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
