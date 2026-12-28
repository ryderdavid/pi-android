# card-editing Specification

## Purpose

What the owner can change or report on a card itself.

## Requirements

### Requirement: A routine is edited on its card
The card of a routine SHALL let the owner change its instruction, schedule and end in place, without a message in the chat.

#### Scenario: Save
- **WHEN** he saves
- **THEN** the card shows the new state, and the chat has no new message

#### Scenario: Pressed twice
- **WHEN** Save is pressed again while it is saving
- **THEN** it is saved once

#### Scenario: Refused
- **WHEN** the schedule cannot be used
- **THEN** the card says why and keeps what he wrote

#### Scenario: No end
- **WHEN** a routine that looks at a source first has no end
- **THEN** it can be saved without one

### Requirement: A broken card can be reported
Every card in the assistant's chat SHALL offer "Something's wrong", which sends its type, id, data and error with the owner's words.

#### Scenario: Report
- **WHEN** he describes what is wrong
- **THEN** the assistant gets one message with his words and the card's details
