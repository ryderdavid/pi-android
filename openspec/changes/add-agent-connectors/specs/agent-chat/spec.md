## ADDED Requirements

### Requirement: Always allow, except payments
An approval SHALL offer the service's own standing answer when there is one, in words that say what it covers, and SHALL NOT offer or accept one for a payment or when it is not known whether it is a payment.

#### Scenario: Ordinary tool
- **WHEN** the service offers to always allow a tool and the owner chooses it
- **THEN** this action runs, the service keeps the rule, and the card says what is now always allowed

#### Scenario: Payment
- **WHEN** an approval is for a payment, or the service cannot tell
- **THEN** the card has only approve and refuse, and the daemon refuses any wider answer

#### Scenario: Taking it back
- **WHEN** the owner has chosen a standing answer
- **THEN** the card says where in the service the rule can be removed

#### Scenario: Older app or daemon
- **WHEN** either side does not know standing answers
- **THEN** the card has only approve and refuse, as today

## RENAMED Requirements

- FROM: `### Requirement: Permission stays with Rakazo`
- TO: `### Requirement: Permission stays with the agent's service`

## MODIFIED Requirements

### Requirement: Permission stays with the agent's service
The system SHALL NOT teach the agent a card that looks like permission for an action, and SHALL leave approvals to the service that runs him.

#### Scenario: An action that needs permission
- **WHEN** the agent wants to send, spend, change or delete something
- **THEN** he is told to use the approval of the service that runs him, by its name, and no card replaces it
