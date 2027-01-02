## MODIFIED Requirements

### Requirement: Research lies on dot paper
The page of Research SHALL show the dots of the design canvas behind the list, an answer and the empty page, in the theme's own tones. The dots SHALL belong to what scrolls. Cards, buttons, the message box and the tabs SHALL stay smooth, and no other place SHALL show the dots because of it.

#### Scenario: Scrolling
- **WHEN** the owner scrolls a list or an answer, or an answer grows
- **THEN** the dots move with it and fade out with it behind the header and the message box, and there are none under the message box or behind the tabs

#### Scenario: Nothing scrolls
- **WHEN** the page is empty
- **THEN** the dots stand still and fade at the same edges

#### Scenario: Unfolded
- **WHEN** list and answer stand beside each other
- **THEN** the list is plain, and the dots are the answer's

#### Scenario: Another theme
- **WHEN** the owner changes the theme
- **THEN** the page and its dots take the new theme's tones
