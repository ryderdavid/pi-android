## ADDED Requirements

### Requirement: Directions out of sight are announced
When not all directions fit, the viewer SHALL mark each side on which there are more, and SHALL show the current direction when the board opens.

#### Scenario: More to the right
- **WHEN** the last visible name ends exactly at the edge and another direction follows
- **THEN** an arrow on that side shows that there is more, and tapping it brings it into sight

#### Scenario: The current direction is the last
- **WHEN** a board opens with a direction that would lie beyond the edge
- **THEN** the pill is scrolled so that its whole name is visible and marked as selected

#### Scenario: Everything fits
- **WHEN** all directions fit
- **THEN** there is no arrow and no fade

### Requirement: Controls of the shared glass
The controls that float over the board SHALL use the app's shared glass and SHALL NOT define a surface of their own.

#### Scenario: A screen moves underneath
- **WHEN** a screen of the board is moved under a control
- **THEN** it shows through softly and the words on the control stay readable
