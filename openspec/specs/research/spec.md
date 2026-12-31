# research Specification

## Purpose

The Research tab: the one place to look something up.

## Requirements

### Requirement: Research lies on dot paper
The page of Research SHALL show the dots of the design canvas behind the list, an answer and the empty page, in the theme's own tones. Cards, buttons, the message box and the tabs SHALL stay smooth, and no other place SHALL show the dots because of it.

#### Scenario: Scrolling
- **WHEN** the owner scrolls a list or an answer
- **THEN** the dots stand still, the content passes over them and fades out behind the header and the message box, and the dots there are as strong as elsewhere

#### Scenario: Unfolded
- **WHEN** list and answer stand beside each other and the owner moves the handle
- **THEN** both show one grid, which does not move

#### Scenario: Another theme
- **WHEN** the owner changes the theme
- **THEN** the page and its dots take the new theme's tones
