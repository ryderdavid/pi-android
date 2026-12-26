## RENAMED Requirements

- FROM: `### Requirement: Permission stays with Rakazo`
- TO: `### Requirement: Permission stays with the agent's service`

## MODIFIED Requirements

### Requirement: Permission stays with the agent's service
The system SHALL NOT teach the agent a card that looks like permission for an action, and SHALL leave approvals to the service that runs him.

#### Scenario: An action that needs permission
- **WHEN** the agent wants to send, spend, change or delete something
- **THEN** he is told to use the approval of Rakazo or Hermes, whichever runs him, and no card replaces it

#### Scenario: Hermes would not ask
- **WHEN** the action is one that Hermes runs without an approval
- **THEN** the agent is told to ask the owner in words first and to wait for the answer
