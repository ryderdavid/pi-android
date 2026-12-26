## ADDED Requirements

### Requirement: A rollout keeps the agent
A rollout SHALL NOT switch to a daemon that cannot run the agent that is set up.

#### Scenario: Connector missing
- **WHEN** an agent is set up and no working copy of its connector is in place
- **THEN** the rollout stops before anything changes and says which package to install

#### Scenario: No agent
- **WHEN** no agent is set up
- **THEN** the rollout does not ask for a connector
