## ADDED Requirements

### Requirement: One menu
Every small menu SHALL be drawn by the shared menu, with icons from the app's icon set, rows of at least 48 dp that grow with the text, and shape and sizes from theme tokens.

#### Scenario: A current choice
- **WHEN** a menu offers choices of which one is current
- **THEN** that row has the accent colour, a tint and a check, is announced as selected, and is in view when the menu opens

#### Scenario: More rows than fit
- **WHEN** a menu has more rows than fit
- **THEN** it scrolls and fades at each edge where it goes on

#### Scenario: Deleting
- **WHEN** a menu has an action that deletes something
- **THEN** that row has the error colour

### Requirement: A menu stands clear of its anchor
A menu SHALL stay inside the screen and SHALL NOT cover the control it belongs to while either side has room for it.

#### Scenario: Choosing a project
- **WHEN** the owner taps the project in the start bar
- **THEN** the menu stands above the whole bar
