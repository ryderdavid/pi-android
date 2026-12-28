## ADDED Requirements

### Requirement: Buttons to places
Buttons in the assistant's cards SHALL be able to lead to a place, given as session ID and kind, without sending or approving anything.

#### Scenario: Checklist
- **WHEN** such a button names a checklist
- **THEN** its chat opens there

#### Scenario: Unknown
- **WHEN** ID or kind match nothing
- **THEN** the app says that the place is gone
