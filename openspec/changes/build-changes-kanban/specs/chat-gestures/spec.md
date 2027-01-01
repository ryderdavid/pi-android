## ADDED Requirements

### Requirement: Changes keeps its sideways swipes
While Changes is shown in the Sessions drawer, the drawer SHALL leave every swipe to the board. Back and the tabs SHALL still leave the page.

#### Scenario: Next stage on the cover
- **WHEN** the owner swipes left over a stage, also slightly downward
- **THEN** the next stage comes into place and the drawer does not move

#### Scenario: Last stage
- **WHEN** the owner swipes left on the last stage
- **THEN** the page stays

#### Scenario: The list of sessions
- **WHEN** Sessions is shown instead of Changes
- **THEN** a swipe to the left pushes the drawer out as before
