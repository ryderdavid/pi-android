## ADDED Requirements

### Requirement: Folded activity is text on the page
Folded, the working, finished and thought lines SHALL have no background or outline, and SHALL be only as wide as their content. Opened, they SHALL show their content in a card.

#### Scenario: Working
- **WHEN** a tool runs and its steps are folded
- **THEN** the beacon, words and step dots stand on the page, and the chevron directly follows the words

#### Scenario: Finished
- **WHEN** the turn ends
- **THEN** no box appears, and the line keeps its position and height

#### Scenario: Long command
- **WHEN** the running command does not fit
- **THEN** the command is shortened, and the step number and chevron stay visible

#### Scenario: Opened
- **WHEN** the owner taps the line
- **THEN** its steps show in a card

### Requirement: Beacons pulse around one centre
The dot and the circle of a pulsing beacon SHALL share one centre at every screen density.

#### Scenario: Any density
- **WHEN** a beacon is drawn at a density where its sizes are not whole pixels
- **THEN** the dot and the circle have the same centre throughout the pulse
