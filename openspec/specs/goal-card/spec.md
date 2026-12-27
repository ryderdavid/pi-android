# goal-card Specification

## Purpose

How a goal is shown, set, changed and stopped on the phone, so that the owner sees at a glance where it stands and whether it needs him.

## Requirements

### Requirement: The goal above the message box
While a chat has a goal, the app SHALL show it on one line above the message box with its running time and the result of the last check. State MUST NOT be shown by colour alone.
#### Scenario: Pi is working
- **WHEN** a goal is set and one check found it unmet
- **THEN** the line shows the goal, the time since it was set, and that it was checked once and is not met yet
#### Scenario: The goal needs the owner
- **WHEN** the goal pauses, also after the chat was reloaded
- **THEN** the line says that it is paused and needs the owner
#### Scenario: Reconnecting
- **WHEN** the phone connects to a chat whose goal is paused or being checked
- **THEN** the line shows it without waiting for a new message
#### Scenario: Set far back
- **WHEN** a chat is opened whose goal was set before the loaded part of the conversation
- **THEN** the line and the sheet show the goal all the same
#### Scenario: Older Mac service
- **WHEN** the host cannot say what the goal is and the loaded part does not either
- **THEN** the extension's own line is shown

### Requirement: The whole goal
Tapping the line SHALL open a sheet with the full goal, the reason of the last check, checks, cost and time with their limits, and Edit and Stop. It MUST NOT show terminal keys.
#### Scenario: Stopping
- **WHEN** the owner taps Stop goal while Pi works
- **THEN** the goal is cleared, the current turn goes on, and Pi is not sent back afterwards
#### Scenario: Editing
- **WHEN** the owner changes the text and saves
- **THEN** the new text is the goal with the chosen limits, and the form has said that the counts start again

### Requirement: Goal messages are cards
The app SHALL show the goal's messages as cards with the result as title and the check's reason as text, without the instructions meant for Pi.
#### Scenario: Not met
- **WHEN** a check finds the goal unmet
- **THEN** a card says so with the reason, and does not repeat the goal
#### Scenario: Paused
- **WHEN** the goal is paused and Pi is idle
- **THEN** the newest card offers Carry on and Stop goal, earlier ones do not, and tapping Carry on twice sends one message
#### Scenario: Met
- **WHEN** a check finds the goal met
- **THEN** a card gives the evidence, the time and the number of checks, and can show the goal

### Requirement: Setting a goal
`/goal` without text SHALL open a form for the goal with a cost and a time limit, or the sheet when a goal is set. `/goal` with text MUST work as before.
#### Scenario: New goal with a limit
- **WHEN** the owner writes a goal, picks $10 and 4 h and starts it
- **THEN** the goal starts with those limits
