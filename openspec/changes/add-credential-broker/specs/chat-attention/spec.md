## ADDED Requirements

### Requirement: Approvals and inbox notices reach the owner
The phone SHALL notify for each open approval and each inbox notice, also while another part of the app is on screen, and SHALL list them with what needs attention.

#### Scenario: Approval waits
- **WHEN** an agent needs approval while the app is in the background
- **THEN** a notification appears, and tapping it opens the request

#### Scenario: Answered elsewhere
- **WHEN** a request was answered on another device or has expired
- **THEN** its notification and entry disappear

#### Scenario: Lock screen
- **WHEN** the phone hides sensitive content on the lock screen
- **THEN** the notification does not name the agent, the service or any content

#### Scenario: Notice read
- **WHEN** the owner opens or dismisses an inbox notice
- **THEN** it disappears on every device

#### Scenario: Older version on one side
- **WHEN** the app, the daemon or the broker is older or missing
- **THEN** chats and their notifications work as before
