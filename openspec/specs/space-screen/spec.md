# space-screen Specification

## Purpose

The full screen of a space: the page has the whole display, glass controls float over it, and the assistant can be asked for changes from there.

## Requirements

### Requirement: The page has the screen
On its own screen a space SHALL fill the whole display, with no bar above or below it. Its controls SHALL float over it, and every part of the page MUST be reachable beside them.

#### Scenario: First and last line
- **WHEN** the owner is at the top or the end of a page
- **THEN** its first or last line is not covered by a control

#### Scenario: Scrolling
- **WHEN** the owner scrolls down
- **THEN** the message box becomes one round button, and returns when he scrolls up or taps it

#### Scenario: A dark page in a light app
- **WHEN** the page is dark and the app is light
- **THEN** the controls and the status bar are readable on the page

#### Scenario: Between box and button
- **WHEN** the message box becomes the button or the button becomes the box
- **THEN** one surface changes its size on a short way between both, and a change of direction halfway continues from there

#### Scenario: Tapping the button
- **WHEN** the owner taps the small button
- **THEN** the box opens with the keyboard, ready to write

### Requirement: The agent can be asked from the page
The screen SHALL send a message to the space's own chat without leaving the page, and SHALL name the space in it. The page MUST show what the agent changed.

#### Scenario: A change is asked for
- **WHEN** the owner writes that something should be added
- **THEN** he sees that it is being worked on, then a short answer, and the page has the change

#### Scenario: The answer needs him
- **WHEN** the answer holds a card
- **THEN** the note says so and leads to the chat

### Requirement: Problems stay visible
A saved change SHALL be confirmed briefly. One that waits or was refused MUST stay visible until it is settled.

#### Scenario: Without a connection
- **WHEN** a change can't be sent
- **THEN** the label says that it waits, and stays
