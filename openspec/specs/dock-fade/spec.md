# dock-fade Specification

## Purpose

How a conversation or a list ends behind a message box, the same everywhere.

## Requirements

### Requirement: Content ends softly behind a message box
What scrolls behind a message box SHALL fade gradually, without an edge, and with the same steps everywhere. Nothing SHALL show below the box. With something above the box, the fade SHALL begin above that.

#### Scenario: Images attached in the Sessions bar
- **WHEN** the list passes behind two images
- **THEN** it fades from above them down to the box, and no solid band cuts a row
