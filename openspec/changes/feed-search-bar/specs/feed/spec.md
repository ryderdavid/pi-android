## ADDED Requirements

### Requirement: Search at the bottom
Once the feed is running it SHALL have a search bar in the place and the design of the other pages' message box. The items SHALL pass behind it and fade as they do there. It SHALL show the items of the chosen filter in which every word occurs.

#### Scenario: Found
- **WHEN** the owner types "telescope"
- **THEN** only items with that word are shown, from the top

#### Scenario: Cleared
- **WHEN** he taps the cross, or Back while there is text
- **THEN** the field is empty and all items of the filter are there again

#### Scenario: Nothing found
- **WHEN** no item has the words
- **THEN** the page says "Nothing found"

#### Scenario: The keyboard
- **WHEN** the keyboard is open
- **THEN** the bar stands directly above it
