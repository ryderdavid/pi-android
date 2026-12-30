## ADDED Requirements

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
