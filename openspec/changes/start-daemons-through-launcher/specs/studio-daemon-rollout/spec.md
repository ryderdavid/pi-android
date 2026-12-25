## ADDED Requirements

### Requirement: Daemons start through Studio Launcher
A rollout SHALL start the new daemon through Studio Launcher when it is installed, so that macOS attributes the file access of the daemon and its chats to the launcher. When it is not installed the rollout SHALL start the daemon directly and say so. Status, handover and retirement MUST work for daemons started either way, in the same chain.

#### Scenario: Launcher installed
- **WHEN** the owner runs a rollout and Studio Launcher is installed
- **THEN** the new daemon runs as a child of the launcher, passes its checks, and idle sessions move onto it

#### Scenario: Launcher missing
- **WHEN** the owner runs a rollout and Studio Launcher is not installed
- **THEN** the daemon starts directly and the rollout says that the launcher was not found

#### Scenario: Next rollout after a launched daemon
- **WHEN** the running daemon was started through the launcher and another rollout runs
- **THEN** the new daemon is linked to the daemon process and not to the launcher, and the old one retires once it is empty

#### Scenario: Launcher refuses the command
- **WHEN** the launcher does not accept the daemon's command
- **THEN** the health check fails, and the listener and configuration are unchanged
