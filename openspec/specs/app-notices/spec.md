# app-notices Specification

## Purpose

Give every in-app notice one look that stands clear of the content under it.

## Requirements

### Requirement: One notice surface
Every in-app notice SHALL be drawn by one shared component using existing theme tokens. An ordinary notice SHALL use the chat header pills' fill, sheen and shadow, with the theme accent on its icon, edge and action. Warning and error notices SHALL keep their semantic fills.

#### Scenario: Archive a chat
- **WHEN** the owner archives a chat and the Undo notice appears over the session cards
- **THEN** the notice has the header pills' fill rather than the cards' fill, and Undo is in the accent colour

#### Scenario: App-wide notice
- **WHEN** an ordinary app-wide notice appears at the top of the screen
- **THEN** it has the same surface, shape, icon and action style as the archive notice
