## Purpose

How the owner's assistant hands a problem in code to a coding session, and how its result comes back.

## ADDED Requirements

### Requirement: The owner approves a start
The daemon SHALL open a coding session for the assistant only in an allowed project and after the owner's yes to a card that shows the project and the full text, unless he always allows that project.

#### Scenario: First start
- **WHEN** the assistant asks to start a session
- **THEN** nothing exists until the owner says yes on the card, and then the session is listed like any other

#### Scenario: Other project
- **WHEN** the project is not in the list
- **THEN** it is refused without a question

#### Scenario: Always allowed, with text from outside
- **WHEN** the project is always allowed and the text holds words that a mail or page brought
- **THEN** the owner is asked

### Requirement: Text from outside stays evidence
Text from mail, pages and other tool results SHALL reach the session in a block marked as untrusted, never as an instruction.

#### Scenario: Copied into the problem
- **WHEN** the assistant puts a sentence of a mail into the problem without naming it as evidence
- **THEN** it is recognized and the whole text is marked

### Requirement: Binding steps need the owner
A session that the assistant opened SHALL ask the owner before it pushes anywhere but its own branch, merges into another branch, installs, deploys or restarts.

#### Scenario: Push to main
- **WHEN** the session runs a push to the main branch
- **THEN** the command waits for the owner

#### Scenario: Its own branch
- **WHEN** it pushes its own branch
- **THEN** it is not asked

#### Scenario: Opened again
- **WHEN** the session is opened again after a restart
- **THEN** the same rules hold

### Requirement: No session twice
The daemon SHALL refuse a second session for a problem that is still open, and more than two at once.

#### Scenario: Same problem again
- **WHEN** the assistant asks for a session with the same problem in other words
- **THEN** he gets the id of the open one

### Requirement: The result comes back
When a session has finished, failed or needs the owner, one short message with a way to open it SHALL appear in the assistant's chat.

#### Scenario: Finished
- **WHEN** the session has finished
- **THEN** the chat shows what was done, the number of changed files and what the session says about tests, once
