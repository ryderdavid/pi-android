## ADDED Requirements

### Requirement: Goldens hold sRGB
Pictures of goldens SHALL hold sRGB numbers, and each golden SHALL say so.

#### Scenario: A colour of the theme
- **WHEN** the page's ground is read from a golden in Ryder's light theme
- **THEN** it is `#fdf6e3`, as in the theme

#### Scenario: Converted once
- **WHEN** the conversion is run again
- **THEN** no picture changes

### Requirement: The same look is current
A golden that was taken again from a new build and looks the same SHALL be marked current without new pictures.

#### Scenario: A shared file changed without a visible difference
- **WHEN** `check` finds a stale golden to look the same
- **THEN** `stale` no longer names it, and its pictures are untouched

#### Scenario: A different look
- **WHEN** `check` finds a difference
- **THEN** the golden is not marked

### Requirement: A fresh picture of one screen
The tool SHALL take one named screen from the current code on the reference phone, without changing its golden.

#### Scenario: Before a mock
- **WHEN** `fresh feed/stream` is run
- **THEN** there are a light and a dark picture in sRGB, each with the places of its parts for `design_board compare`, and git shows no change

#### Scenario: More than one
- **WHEN** an area, `stale`, `all` or two names are given
- **THEN** it refuses and takes nothing

### Requirement: Goldens are recorded one by one
`record` SHALL take only named screens. A golden SHALL only be recorded for a look that the owner approved.

#### Scenario: A batch
- **WHEN** `record stale`, `record all` or `record feed` is run
- **THEN** it refuses
