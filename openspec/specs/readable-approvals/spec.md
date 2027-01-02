# readable-approvals Specification

## Purpose

TBD - created by archiving change draw-readable-approvals. Update Purpose after archive.

## Requirements

### Requirement: Cards reach the phone whole or not at all
The Mac SHALL check a card before it passes it on. Title and message MUST be there in any case.

#### Scenario: Malformed or too large
- **WHEN** a card does not have the agreed form
- **THEN** the question shows its title and message

### Requirement: Single requests can be left out
The owner SHALL be able to leave out single requests of a card. Only requests on that card MUST be accepted as left out.

#### Scenario: One of three
- **WHEN** he unticks one and approves
- **THEN** the extension hears yes and which one was left out

#### Scenario: Not on the card
- **WHEN** an answer names another call, or leaves out every one
- **THEN** it is not accepted and the question stays open

### Requirement: The line tells what is known
An answered card SHALL become one line that unfolds. It MUST say that something was done only once its call ended without an error.

#### Scenario: The call fails
- **WHEN** he approved and the call ends with an error
- **THEN** the line says that it did not work
