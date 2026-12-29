## ADDED Requirements

### Requirement: Content passes behind floating parts
On a page with controls that stay while its content scrolls, the content SHALL pass behind them and fade out, at the top and at the bottom, in the same way as in the chats. It MUST NOT end at a visible edge, and at rest its first and last lines SHALL be clear.

#### Scenario: A list below filters
- **WHEN** the owner scrolls the list of chats, the changes, his team, the feed or the artifacts
- **THEN** the rows fade out behind the controls at the top, and behind the entry field where there is one

#### Scenario: A scrim drawn by hand
- **WHEN** a screen draws its own scrim
- **THEN** the guard fails and names the shared part

#### Scenario: A spacing that has a name
- **WHEN** a screen writes a spacing as a number although the scale has a name for it
- **THEN** the guard fails and gives the name
