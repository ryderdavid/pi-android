## ADDED Requirements

### Requirement: The checklist says what closes
While not everything on a release checklist is marked as working, it SHALL say above its button how many tasks close and what stays open.

#### Scenario: One fails
- **WHEN** three of four items work and one does not
- **THEN** it says "Closes 3 tasks. The spec stays open until everything works."

#### Scenario: All work
- **WHEN** everything is marked as working
- **THEN** it says what else happens then, in the words of the sender
