## ADDED Requirements

### Requirement: A continued change can be handed over as a goal
The client SHALL let the owner choose in the continue preview whether the note is written as a goal, SHALL start with that choice off, and the note SHALL tell the agent to use the repository's own Beads board and create it when it is missing.

#### Scenario: Goal chosen
- **WHEN** the owner turns the goal on and opens the new session
- **THEN** the composer holds the unsent note starting with `/goal`

#### Scenario: Goal not chosen
- **WHEN** the owner leaves the goal off
- **THEN** the unsent note starts with the change it continues
