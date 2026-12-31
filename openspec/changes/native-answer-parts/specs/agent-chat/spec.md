## ADDED Requirements

### Requirement: Local visual answers
The chat SHALL support composable presentation with bounded local calculations and no implicit external effects.

#### Scenario: Input changes
- **WHEN** a reader changes a duration or period
- **THEN** the associated value or figure updates without a request

#### Scenario: Image trust
- **WHEN** an offline rendering includes a remote picture
- **THEN** use local sample imagery without granting network access

#### Scenario: Existing messages
- **WHEN** an earlier surface is restored
- **THEN** keep its controls and action policy intact
