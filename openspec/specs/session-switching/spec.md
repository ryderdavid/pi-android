# session-switching Specification

## Purpose

Defines what may carry over when the owner moves from one conversation to another.

## Requirements

### Requirement: A conversation is not changed by one that was left
The result or failure of a request made in a conversation the owner has left SHALL NOT change the conversation on screen or be reported over it.

#### Scenario: Late new chat
- **WHEN** the owner asks for a new chat, opens another conversation, and the answer to the new chat arrives afterwards
- **THEN** the conversation on screen keeps its messages and its session

#### Scenario: Connection closed meanwhile
- **WHEN** the connection of the conversation that was left closes with a request waiting
- **THEN** no error about it is shown

#### Scenario: Coming back
- **WHEN** the owner returns to a conversation whose connection was kept
- **THEN** requests made in it work and report as usual

### Requirement: A new chat that fails says so plainly
If a new chat cannot open because the connection was lost, the app SHALL say that and SHALL NOT show an internal command name.

#### Scenario: Connection lost
- **WHEN** the connection drops while a new chat is opening and the owner has not moved elsewhere
- **THEN** the previous chat returns with a plain message

### Requirement: A new chat in Scratch is empty
Starting a new chat in Scratch SHALL open an empty session, whatever Scratch held before.

#### Scenario: Scratch has history
- **WHEN** the owner starts a new chat in Scratch from another project
- **THEN** the chat has none of the earlier Scratch messages, and they are not added to

### Requirement: Closing a connection is safe
Closing a connection with a request waiting SHALL NOT end the app.

#### Scenario: Process ends while the app closes it
- **WHEN** the connection ends by itself at the moment the app closes it
- **THEN** the waiting request fails once and the app keeps running

### Requirement: A Mac session uses its own folder
In a Mac session, the unsaved chat SHALL be listed under that session's project, and a fork SHALL be created in that project.

#### Scenario: Unsaved chat
- **WHEN** the owner starts a chat in a Mac project and opens the Sessions drawer before sending anything
- **THEN** the chat is listed under that project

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

### Requirement: A chat reloaded by an extension is redrawn
When an extension reloads the chat on screen or moves it to another branch, the app SHALL show the messages of the reloaded chat without the owner reopening it, and SHALL keep the text in the composer.

#### Scenario: Taking over a chat
- **WHEN** a chat was continued in desktop Pi and the owner syncs it on the phone
- **THEN** the messages added in desktop Pi appear in order, once each, and the composer text is unchanged

#### Scenario: Older Mac or app
- **WHEN** only one of the Mac and the app has this change
- **THEN** both work as before

### Requirement: A message handled by an extension is not shown as sent
When an extension handles or refuses a message so that Pi does not add it to the chat, the app SHALL remove it from the messages and SHALL keep the extension's notice.

#### Scenario: Refused message
- **WHEN** the owner sends a message that `pi-turn-lock` refuses
- **THEN** the notice is shown, the text is in the composer, and no sent message is shown
