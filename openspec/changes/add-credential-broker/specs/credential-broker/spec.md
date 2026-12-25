## ADDED Requirements

### Requirement: Keys stay on the Mac
The broker SHALL make requests to a service itself and SHALL NOT give a key to an agent, the phone or a log.

#### Scenario: Reading mail
- **WHEN** a permitted agent searches mail
- **THEN** it receives the messages, and no answer, error or log line contains the key

#### Scenario: Service repeats the key
- **WHEN** a service's answer or error contains the key
- **THEN** the key is removed before the agent receives it

#### Scenario: Redirect
- **WHEN** a service answers with a redirect
- **THEN** the request fails and the key is not sent to the new address

### Requirement: 1Password is the only store of keys
The broker SHALL read a key from 1Password when it is needed and SHALL NOT store it.

#### Scenario: Key replaced
- **WHEN** the owner replaces a key in 1Password
- **THEN** the next request uses the new key without any other change

#### Scenario: Item not listed
- **WHEN** an agent asks for a service or item that is not in the broker's settings
- **THEN** it is refused, although the item is in the vault

#### Scenario: 1Password unavailable
- **WHEN** 1Password Connect does not answer
- **THEN** the agent is told that the service is not available, and nothing is sent

### Requirement: Rules for each agent
The broker SHALL identify each agent and allow only the operations listed for that agent and service.

#### Scenario: Unknown agent
- **WHEN** a caller has no valid agent token
- **THEN** it is refused and learns nothing about services

#### Scenario: Operation not listed
- **WHEN** a service offers an operation that the settings do not list
- **THEN** no agent is offered it and a call is refused

#### Scenario: Other agent's permission
- **WHEN** one agent has permission to read mail and another agent asks to read mail
- **THEN** the second agent does not use the first one's permission

### Requirement: Kinds of permission
The broker SHALL allow standing and 15-minute permissions only for reading, and SHALL ask for every operation that sends, changes, deletes or signs in.

#### Scenario: Standing permission
- **WHEN** an agent has a standing permission to read and the phone is off
- **THEN** its reads succeed until the permission is revoked

#### Scenario: Window ends
- **WHEN** 15 minutes have passed since a window was approved
- **THEN** the next read asks again

#### Scenario: Changed after approval
- **WHEN** an email was approved and the agent then sends different text or another recipient
- **THEN** the approval does not apply and a new request is made

#### Scenario: Used once
- **WHEN** an approved send has been made
- **THEN** the same call again needs a new approval

#### Scenario: Standing permission to send
- **WHEN** anyone tries to store a standing or 15-minute permission for sending
- **THEN** the broker refuses it

### Requirement: Limited reading
The broker SHALL limit each agent to 120 reads an hour for each service.

#### Scenario: Limit reached
- **WHEN** an agent exceeds the limit
- **THEN** further reads are refused until the hour has passed, and the refusal says so

### Requirement: Reachable only from the Mac and its virtual machines
The broker SHALL listen only on the Mac's loopback address.

#### Scenario: From another device
- **WHEN** another device on the home network or tailnet tries to connect
- **THEN** there is no connection

#### Scenario: From an agent's sandbox
- **WHEN** a program in a Rakazo agent's sandbox tries to connect
- **THEN** there is no connection

### Requirement: Adding a service
The owner SHALL be able to add a service with a 1Password item and an entry in the broker's settings, without a new version of the broker, app or Rakazo.

#### Scenario: New HTTPS service
- **WHEN** a valid entry for an HTTPS service is added and loaded
- **THEN** the named agent can use its operations under the same rules

#### Scenario: Mistake in the settings
- **WHEN** the changed settings are invalid
- **THEN** the check names the mistake and the running broker keeps its previous settings

### Requirement: Record of use
The broker SHALL record time, agent, service, operation, decision and result for 90 days, without arguments or content.

#### Scenario: Looking back
- **WHEN** the owner lists recent use on the Mac
- **THEN** each use is shown and no subject, address, text or key appears
