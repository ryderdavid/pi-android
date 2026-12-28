## ADDED Requirements

### Requirement: A rollout cleans up
A rollout SHALL stop the earlier daemons that have become empty, without another command.

#### Scenario: Idle chats
- **WHEN** the chats of the previous daemon have moved after a rollout
- **THEN** that daemon and all empty ones before it stop

#### Scenario: A chat is working
- **WHEN** a chat on the previous daemon is still working after 90 seconds
- **THEN** that daemon stays, and the script says so
