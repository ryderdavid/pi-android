## ADDED Requirements

### Requirement: Message boxes do not glow
A message box SHALL NOT cast light or shadow below its lower edge, and SHALL show focus with a rim in the accent colour.

#### Scenario: Keyboard open
- **WHEN** the owner writes in any message box
- **THEN** the space between the box and the keyboard has the page's own colour

#### Scenario: Working
- **WHEN** a turn is running
- **THEN** the rim breathes and nothing glows around the box
