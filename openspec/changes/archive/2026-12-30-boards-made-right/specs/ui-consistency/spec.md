## ADDED Requirements

### Requirement: Which cards are split
A group of settings SHALL be split into cards 2 dp apart. A list of sessions, builds or changes SHALL be one card with thin lines.

#### Scenario: A new settings page
- **WHEN** a page gets a group of settings
- **THEN** it uses `PiCardGroup`
