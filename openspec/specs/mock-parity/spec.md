# mock-parity Specification

## Purpose
A mock that the owner has signed off is the visual spec of a change: how the app is held against it before a build.

## Requirements

### Requirement: A signed-off mock is the visual spec
A change that builds a signed-off board SHALL name the board, its revision, direction and screens in `parity.json`, and SHALL NOT be reported as done, landed or offered for a build before the check has passed on the final code.

#### Scenario: A part is somewhere else
- **WHEN** a named part of the mock is more than 1.5 dp away in the app or has another size
- **THEN** the check fails and says which part, by how much and in which direction

#### Scenario: A part is missing
- **WHEN** the app has no part for a named part of the mock, and the owner has not agreed to that
- **THEN** the check fails

### Requirement: The same conditions
The app SHALL be measured at the size, in the theme and with the words of the mock.

#### Scenario: Another width
- **WHEN** the app's picture was taken at another width than that of the mock
- **THEN** the check refuses to compare

### Requirement: Seen side by side
The check SHALL write a picture of mock and app beside each other for each screen, and the owner SHALL be shown these before he is asked to build.

#### Scenario: Asking for the build
- **WHEN** a change with a mock is ready
- **THEN** the message that asks for the build shows mock and app side by side and names every remaining difference

### Requirement: Mocks can be used
A mock of a screen SHALL scroll, react to taps and typing, and show fades, shading and movement with the values of the app's shared parts. What it does not show SHALL NOT be built without asking the owner.

#### Scenario: A fixed header over a list
- **WHEN** a mock has parts that stay while a list scrolls
- **THEN** the owner can scroll the list under them and sees the fade that the app will have

### Requirement: The existing interface is extended
Unless the owner asks for a different interface, a mock and its build SHALL keep the existing screen and its shared parts and change only what he asked for.

#### Scenario: A new row in an existing chat
- **WHEN** something is added to a screen
- **THEN** the board names what is new, and the rest is that of the app
