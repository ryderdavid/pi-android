# calendar-lookup Specification

## Purpose

How the owner's calendar is read for the assistant and his specialists: which days, how much of each entry, and what the answer says it covers.

## Requirements

### Requirement: Days covered by a calendar lookup
The system SHALL return every calendar entry of the days asked for, or of the next seven days, and SHALL say which days the result covers.

#### Scenario: A full week
- **WHEN** the next seven days hold more entries than one page of the calendar service
- **THEN** the entries of the last day are in the result

#### Scenario: A later day
- **WHEN** a first and a last day are given
- **THEN** the result holds the entries of these days

#### Scenario: Too many entries
- **WHEN** a period holds more than can be returned
- **THEN** the result says that it is incomplete

### Requirement: End and place of an entry
The system SHALL give an entry its end and its place where the calendar service has them, and SHALL use the end to decide whether a time is free.

#### Scenario: In the middle of an appointment
- **WHEN** a slot begins one hour into an appointment of two hours
- **THEN** it is not free
