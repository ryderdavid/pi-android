# assistant-team Specification

## Purpose

TBD - created by archiving change assistant-team. Update Purpose after archive.

## Requirements

### Requirement: Tabs of the assistant's part
The system SHALL offer the assistant's chat, his team and the feed as tabs, and SHALL keep the draft and the place in the chat when changing between them.

#### Scenario: Typing
- **WHEN** the keyboard is open
- **THEN** the message box stands directly above it and the tabs take no room

#### Scenario: A Mac without a team
- **WHEN** the Mac has no roster or is older than this
- **THEN** there is no Team tab

### Requirement: Changing somebody by saying it
The system SHALL turn the owner's sentence into a change of the instructions, show what would be removed and added, and save it only after he agrees.

#### Scenario: Agreed
- **WHEN** the owner agrees
- **THEN** the next work of that specialist follows the new words, and undo brings the old ones back

#### Scenario: Changed meanwhile
- **WHEN** the words were changed elsewhere since they were read
- **THEN** nothing is overwritten and the present words are shown

### Requirement: Settings of the team
The system SHALL let the owner switch a specialist off, choose its model, set how many work at once, and switch the suggestions of the decision model off.

#### Scenario: Switched off
- **WHEN** a specialist is switched off
- **THEN** the assistant gives it no new work, and its earlier conversations stay readable

#### Scenario: Suggestions off
- **WHEN** the suggestions are switched off
- **THEN** no message is sent to the decision model any more

### Requirement: Somebody new
The system SHALL create a specialist from a character, a name and what should come to it, with instructions that the owner has read first.

#### Scenario: Added
- **WHEN** the owner adds it
- **THEN** the assistant can hand work to it, within the same limits as the others

### Requirement: The owner's changes stay
The system SHALL keep what the owner changed when the crew is installed again.

#### Scenario: A release after a change
- **WHEN** the installer runs after the owner changed one specialist and removed another
- **THEN** the changed one keeps his words, the removed one stays away, and the others are updated
