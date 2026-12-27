## MODIFIED Requirements

### Requirement: Returning to a working session shows it working
When the app attaches to a session whose turn is running, it SHALL show the turn as running, including the step that has no result yet, and SHALL offer to stop it. It SHALL NOT show that step as completed or failed.

#### Scenario: App restarted during a long command
- **WHEN** a command is running on the Mac and the app is reopened
- **THEN** the command's card shows it running and the composer offers stop

#### Scenario: The command ends after the return
- **WHEN** the command then finishes
- **THEN** its card shows the real result and the turn goes on

#### Scenario: Turn ended while away
- **WHEN** the turn ended before the app came back
- **THEN** the conversation is shown as idle

#### Scenario: Step lost to an earlier crash
- **WHEN** the history holds a step that never got a result and a later prompt
- **THEN** that step is shown as ended without a result, even while a new turn runs

#### Scenario: The command ends while the chat is loading
- **WHEN** a step ends after the Mac has answered and before its rows are shown
- **THEN** its card shows the result, not "running"
