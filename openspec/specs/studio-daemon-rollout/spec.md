# studio-daemon-rollout Specification

## Purpose
Upgrade the Mac Studio daemon with one command, move every open session onto the new release as soon as it is idle, and retire old daemons, without interrupting any work in progress.

## Requirements

### Requirement: One-command rollout
A rollout script SHALL build a release from a commit, start it next to the running daemon on a new port with a link to the previous daemon, check its health, move the tailnet listener to it, and point the login agent at it. It MUST stop without changing the listener if the new daemon fails its checks.

#### Scenario: Successful rollout
- **WHEN** the owner runs the rollout for a commit
- **THEN** the new daemon serves new sessions through the existing tailnet address, and existing sessions keep working throughout

#### Scenario: Failed health check
- **WHEN** the new daemon fails to start or answer its checks
- **THEN** the listener and login agent are unchanged and the script reports the failure

### Requirement: Move idle sessions to the new release
After a rollout, every session on an earlier daemon SHALL be moved to the new daemon when it is idle: no turn running or queued, no open terminal, and no frames for a quiet period. A session MUST NOT be moved while busy; it SHALL move the next time it is idle. A move SHALL keep the session ID and conversation file.

#### Scenario: Idle session
- **WHEN** a session on the previous daemon is idle at rollout
- **THEN** it is moved within a minute, its process on the previous daemon ends, and the same session ID now runs on the new daemon with the same conversation

#### Scenario: Busy session
- **WHEN** a session is replying at rollout
- **THEN** the reply finishes on the previous daemon, and the session moves after it becomes idle

#### Scenario: Open terminal
- **WHEN** a session has an open terminal
- **THEN** it is not moved until the terminal is closed

#### Scenario: Prompt during the move
- **WHEN** the owner sends a prompt while the session is being moved
- **THEN** the prompt is delivered to the session on the new daemon after the move, exactly once

#### Scenario: Move fails
- **WHEN** the new daemon cannot start the session's process
- **THEN** the session stays on the previous daemon, still usable, and the move is retried later

### Requirement: Clients follow a moved session
A client attached to a session that moves SHALL reconnect to the same session ID on the new daemon and show the conversation unchanged, without an error or a lost draft. After the move it SHALL show new activity as it happens, whatever the event numbering of the new process. A position in the event stream of one process MUST NOT be used to resume the stream of another.

#### Scenario: Phone attached during the move
- **WHEN** the owner is viewing a session when it moves
- **THEN** the phone briefly reconnects, then shows the same conversation, and the composer text is kept

#### Scenario: Message after the move
- **WHEN** the owner sends a message in a session that has moved, without restarting the app
- **THEN** the working indicator and the reply appear as they happen

#### Scenario: Phone offline during the move
- **WHEN** the phone reconnects after the move with a position from the old process that is also a valid number in the new one
- **THEN** it reads the session's current state again instead of resuming from that position

### Requirement: Old daemons retire
A daemon that holds no sessions and has no earlier daemon left to relay to SHALL exit, and its temporary job SHALL be removed so it does not restart. Retirement MUST NOT happen while any session or relay depends on it.

#### Scenario: Chain collapses
- **WHEN** all sessions have moved off the previous daemons
- **THEN** only the new daemon remains listening, and reconnects no longer pass through relays

#### Scenario: Pre-handover daemons
- **WHEN** earlier daemons do not support handover
- **THEN** they keep relaying as before, the rollout lists them with their live session counts, and they are retired only with the owner's approval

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

### Requirement: A rollout cleans up
A rollout SHALL stop the earlier daemons that have become empty, without another command.

#### Scenario: Idle chats
- **WHEN** the chats of the previous daemon have moved after a rollout
- **THEN** that daemon and all empty ones before it stop

#### Scenario: A chat is working
- **WHEN** a chat on the previous daemon is still working after 90 seconds
- **THEN** that daemon stays, and the script says so
