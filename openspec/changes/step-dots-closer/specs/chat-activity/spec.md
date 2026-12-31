## ADDED Requirements

### Requirement: Step dots belong to the working line
The step dots of a folded running line SHALL stand 7.5 dp below the line's first row, with the count of hidden steps beside them. They SHALL NOT change the height that the line has once it is finished.

#### Scenario: Several steps
- **WHEN** a run has steps and is folded
- **THEN** the dots stand 7.5 dp below the row with the beacon and the words

#### Scenario: Run ends
- **WHEN** the chips replace the dots
- **THEN** the line keeps its height, and nothing below it moves

#### Scenario: Many steps
- **WHEN** a run has more steps than dots are shown
- **THEN** the count before the dots stands clear of the words above
