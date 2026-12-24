## ADDED Requirements

### Requirement: Agent needs the owner
The system SHALL add unprompted messages, questions, approvals and failures from the agent to the existing attention list and notifications

#### Scenario: Agent needs the owner
- **WHEN** the agent sends one while its chat is not on screen
- **THEN** one notification appears, Sessions marks the agent and tapping the notification opens its chat

### Requirement: Agent chat read state
The system SHALL clear the agent's unread state in Pi Studio and Rakazo when its chat is read

#### Scenario: Agent chat read state
- **WHEN** the owner opens the agent chat
- **THEN** its notification and unread marks clear while pending approvals remain

#### Scenario: Older app
- **WHEN** an app from before the agent chat follows the same daemon
- **THEN** its attention list, section and notifications work as before
