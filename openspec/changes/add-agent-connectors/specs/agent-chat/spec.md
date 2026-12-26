## RENAMED Requirements

- FROM: `### Requirement: Permission stays with Rakazo`
- TO: `### Requirement: Permission stays with the agent's service`

## MODIFIED Requirements

### Requirement: Permission stays with the agent's service
The system SHALL NOT teach the agent a card that looks like permission for an action, and SHALL leave approvals to the service that runs him.

#### Scenario: An action that needs permission
- **WHEN** the agent wants to send, spend, change or delete something
- **THEN** he is told to use the approval of the service that runs him, by its name, and no card replaces it
