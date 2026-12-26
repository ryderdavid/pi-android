## ADDED Requirements

### Requirement: The check stays where the model is
The daemon SHALL have the agent's actions checked by a model of the same cloud provider while he uses a cloud model, and by this Mac's model otherwise, and SHALL leave a checker alone that it did not choose.

#### Scenario: Cloud
- **WHEN** the agent uses a cloud model for one reply or until switched back
- **THEN** a model of that provider checks his actions from the first one on

#### Scenario: Back on the Mac
- **WHEN** he is back on this Mac's model
- **THEN** this Mac's model checks again, also after a failed attempt or a restart

#### Scenario: Chosen in Rakazo
- **WHEN** somebody chose another checker in Rakazo
- **THEN** it stays
