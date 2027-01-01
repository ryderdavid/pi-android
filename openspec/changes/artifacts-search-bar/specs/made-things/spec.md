## ADDED Requirements

### Requirement: The gallery's search is at the bottom
Artifacts SHALL have the search bar that Feed has, in the same place, with its things passing behind it. There SHALL be no search in its header. Things whose name has every word SHALL be shown at once, and those that have them inside when the Mac has answered.

#### Scenario: By name
- **WHEN** the owner types a word of a name
- **THEN** that thing is shown without waiting for the Mac

#### Scenario: Cleared
- **WHEN** he taps the cross, or Back while there is text
- **THEN** everything of the chosen filters is there again

#### Scenario: Archived
- **WHEN** he archives a thing
- **THEN** the notice with Undo stands above the bar
