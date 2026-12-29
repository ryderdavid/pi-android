## ADDED Requirements

### Requirement: A signed-off chat archives itself
When a release is recorded as signed off, the Mac SHALL archive its chat without another question after the agent's reply and everything queued has ended, with the same countdown and Undo as any other archive. It MUST NOT do so while something in the chat still needs it.

#### Scenario: Everything is finished
- **WHEN** the owner confirms the last item, and the issues are closed, the change is archived and the commits are pushed
- **THEN** the agent says what was done, the phone leaves the chat with a ten-second Undo, and the chat is archived

#### Scenario: A step fails
- **WHEN** the release could not be recorded as signed off
- **THEN** the chat stays open

#### Scenario: Something is left
- **WHEN** the agent names other unfinished work in the chat, or its reply asks something, offers a next step, failed or was stopped
- **THEN** the chat stays open

#### Scenario: The owner writes again
- **WHEN** the owner sends a message after the release was signed off and before the chat is archived
- **THEN** the chat stays open

#### Scenario: A routine runs here
- **WHEN** an active routine belongs to the chat
- **THEN** the chat stays open, and the agent says why
