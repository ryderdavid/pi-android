## ADDED Requirements

### Requirement: Shared computer access
Each specialist SHALL be able to use the shared browser and desktop through existing guarded tools without acquiring wallet, login, sending or scheduling tools.

#### Scenario: Shared screen
- **WHEN** one agent has claimed the screen in a turn
- **THEN** another agent cannot operate it until the turn ends or the first process exits

#### Scenario: Owner takeover
- **WHEN** the owner takes control
- **THEN** the existing computer tools see the same control lease in every specialist session
