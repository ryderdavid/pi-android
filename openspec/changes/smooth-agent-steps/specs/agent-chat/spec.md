## ADDED Requirements

### Requirement: The plate moves from step to step
The words on the assistant's plate SHALL change with a short transition, and the width of the plate SHALL follow them. While he works the plate SHALL have no outline of its own.

#### Scenario: The next step
- **WHEN** he goes from "Reading the calendar" to "Searching the web"
- **THEN** the old words leave while the new ones come in, and the plate's width moves with them

#### Scenario: He begins to work
- **WHEN** the plate changes from his name to a step
- **THEN** the words are in the accent colour, and the edge of the plate looks as it did before

#### Scenario: Animations are off
- **WHEN** Android's animations are switched off
- **THEN** the words change at once
